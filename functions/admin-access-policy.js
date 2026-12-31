"use strict";

const ADMIN_ROLES = Object.freeze(["super_admin", "finance", "kyc", "moderation"]);

function canChangeAdminRole(currentClaims, requestedRole) {
  if (!ADMIN_ROLES.includes(requestedRole)) return false;
  const claims = currentClaims && typeof currentClaims === "object" ? currentClaims : {};
  if (claims.admin === true && claims.adminRole === "super_admin" && requestedRole !== "super_admin") return false;
  return true;
}

function canSuspendAdmin(targetClaims) {
  const claims = targetClaims && typeof targetClaims === "object" ? targetClaims : {};
  return claims.admin === true && ADMIN_ROLES.includes(claims.adminRole) && claims.adminRole !== "super_admin";
}

function canReactivateAdmin(directoryRecord) {
  const record = directoryRecord && typeof directoryRecord === "object" ? directoryRecord : {};
  return record.status === "suspended" && ADMIN_ROLES.includes(record.role);
}

function canManageAdminTarget(actorUid, targetUid) {
  return typeof actorUid === "string" && actorUid.length > 0 &&
    typeof targetUid === "string" && targetUid.length > 0 && actorUid !== targetUid;
}

function canClaimInvitationActivation(status, leaseUntilMs, nowMs = Date.now()) {
  if (status === "pending_setup") return true;
  return status === "activating" && Number.isFinite(leaseUntilMs) && leaseUntilMs <= nowMs;
}

function getAdminInvitationStatus(record, nowMs = Date.now()) {
  const value = record && typeof record === "object" ? record : {};
  if (value.status === "pending_setup" && Number.isFinite(value.invitationExpiresAtMs) &&
      value.invitationExpiresAtMs <= nowMs) return "expired";
  return typeof value.status === "string" && value.status ? value.status : "unknown";
}

function canRecoverInvitationRollback(record) {
  const value = record && typeof record === "object" ? record : {};
  return value.status === "rollback_pending" &&
    typeof value.activationId === "string" && value.activationId.length > 0 &&
    value.rollbackCustomClaims !== null && typeof value.rollbackCustomClaims === "object" &&
    !Array.isArray(value.rollbackCustomClaims);
}

function hasActiveAdminDirectoryAccess(claims, record) {
  const token = claims && typeof claims === "object" ? claims : {};
  const directory = record && typeof record === "object" ? record : {};
  return token.admin === true && ADMIN_ROLES.includes(token.adminRole) &&
    directory.status === "active" && directory.role === token.adminRole;
}

function ownsInvitationActivation(record, activationId, status = "activating") {
  const value = record && typeof record === "object" ? record : {};
  return typeof activationId === "string" && activationId.length > 0 &&
    value.status === status && value.activationId === activationId;
}

function shouldRevokeAdminSessions(operation) {
  return ["set_role", "suspend", "reactivate"].includes(operation);
}

function canViewCreatorKyc(claims) {
  return !!claims && claims.admin === true && ["kyc", "super_admin"].includes(claims.adminRole);
}

function canManageCreatorPayouts(claims) {
  return !!claims && claims.admin === true && ["finance", "super_admin"].includes(claims.adminRole);
}

function canViewAdminPayments(claims) {
  return !!claims && claims.admin === true && ["finance", "super_admin"].includes(claims.adminRole);
}

function canActivateInvitation(input) {
  const value = input && typeof input === "object" ? input : {};
  const tokenEmail = typeof value.tokenEmail === "string" ? value.tokenEmail.trim().toLowerCase() : "";
  const invitationEmail = typeof value.invitationEmail === "string" ? value.invitationEmail.trim().toLowerCase() : "";
  return value.tokenEmailVerified === true &&
    value.userEmailVerified === true &&
    value.userDisabled === false &&
    value.invitationStatus === "pending_setup" &&
    Number.isFinite(value.invitationExpiresAtMs) &&
    value.invitationExpiresAtMs > (Number.isFinite(value.nowMs) ? value.nowMs : Date.now()) &&
    tokenEmail.length > 0 &&
    tokenEmail === invitationEmail &&
    ADMIN_ROLES.includes(value.invitationRole);
}

module.exports = {
  ADMIN_ROLES,
  canChangeAdminRole,
  canSuspendAdmin,
  canReactivateAdmin,
  canManageAdminTarget,
  canActivateInvitation,
  canClaimInvitationActivation,
  getAdminInvitationStatus,
  canViewCreatorKyc,
  canManageCreatorPayouts,
  canViewAdminPayments,
  shouldRevokeAdminSessions,
  ownsInvitationActivation,
  hasActiveAdminDirectoryAccess,
  canRecoverInvitationRollback
};
