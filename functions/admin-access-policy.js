"use strict";

const ADMIN_ROLES = Object.freeze(["super_admin", "finance", "kyc", "moderation"]);

function canChangeAdminRole(currentClaims, requestedRole) {
  if (!ADMIN_ROLES.includes(requestedRole)) return false;
  const claims = currentClaims && typeof currentClaims === "object" ? currentClaims : {};
  // Super Admin access is the recovery root and cannot be demoted here.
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

module.exports = {
  ADMIN_ROLES,
  canChangeAdminRole,
  canSuspendAdmin,
  canReactivateAdmin,
  canManageAdminTarget
};
