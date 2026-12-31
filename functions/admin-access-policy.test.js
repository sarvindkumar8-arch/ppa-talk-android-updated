"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const {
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
} = require("./admin-access-policy");

test("only supported roles can be assigned", () => {
  for (const role of ADMIN_ROLES) assert.equal(canChangeAdminRole({ admin: true, adminRole: "finance" }, role), true);
  for (const role of ["owner", "", null, undefined]) assert.equal(canChangeAdminRole({ admin: true, adminRole: "finance" }, role), false);
});

test("an active Super Admin cannot be demoted through ordinary access management", () => {
  assert.equal(canChangeAdminRole({ admin: true, adminRole: "super_admin" }, "super_admin"), true);
  for (const role of ["finance", "kyc", "moderation"]) assert.equal(canChangeAdminRole({ admin: true, adminRole: "super_admin" }, role), false);
});

test("only active non-Super-Admin administrators can be suspended", () => {
  for (const role of ["finance", "kyc", "moderation"]) assert.equal(canSuspendAdmin({ admin: true, adminRole: role }), true);
  assert.equal(canSuspendAdmin({ admin: true, adminRole: "super_admin" }), false);
  assert.equal(canSuspendAdmin({ admin: false, adminRole: "finance" }), false);
  assert.equal(canSuspendAdmin({ admin: true, adminRole: "unknown" }), false);
  assert.equal(canSuspendAdmin(null), false);
});

test("reactivation requires a suspended record with a supported prior role", () => {
  for (const role of ADMIN_ROLES) assert.equal(canReactivateAdmin({ status: "suspended", role }), true);
  assert.equal(canReactivateAdmin({ status: "active", role: "finance" }), false);
  assert.equal(canReactivateAdmin({ status: "suspended", role: "unknown" }), false);
  assert.equal(canReactivateAdmin(null), false);
});

test("an administrator cannot manage their own access", () => {
  assert.equal(canManageAdminTarget("admin-1", "admin-2"), true);
  assert.equal(canManageAdminTarget("admin-1", "admin-1"), false);
  assert.equal(canManageAdminTarget("", "admin-2"), false);
  assert.equal(canManageAdminTarget("admin-1", ""), false);
});

test("invitation activation requires verified matching email, enabled account and pending valid invitation", () => {
  const valid = {
    tokenEmailVerified: true, tokenEmail: "Admin@Example.com",
    userEmailVerified: true, userDisabled: false,
    invitationStatus: "pending_setup", invitationEmail: "admin@example.com",
    invitationExpiresAtMs: 2000, nowMs: 1000, invitationRole: "moderation"
  };
  assert.equal(canActivateInvitation(valid), true);
  for (const patch of [
    { tokenEmailVerified: false }, { userEmailVerified: false }, { userDisabled: true },
    { invitationStatus: "active" }, { invitationStatus: "suspended" },
    { invitationEmail: "someone-else@example.com" }, { invitationRole: "owner" },
    { invitationExpiresAtMs: 1000 }, { invitationExpiresAtMs: null },
    { tokenEmail: "" }
  ]) assert.equal(canActivateInvitation({ ...valid, ...patch }), false);
  assert.equal(canActivateInvitation(null), false);
});

test("activation claims allow pending invitations and only expired activation leases", () => {
  assert.equal(canClaimInvitationActivation("pending_setup", null, 1000), true);
  assert.equal(canClaimInvitationActivation("activating", 999, 1000), true);
  assert.equal(canClaimInvitationActivation("activating", 1000, 1000), true);
  assert.equal(canClaimInvitationActivation("activating", 1001, 1000), false);
  assert.equal(canClaimInvitationActivation("active", 1, 1000), false);
  assert.equal(canClaimInvitationActivation("suspended", 1, 1000), false);
  assert.equal(canClaimInvitationActivation("activating", null, 1000), false);
});

test("directory status reports expired pending invitations without changing other states", () => {
  assert.equal(getAdminInvitationStatus({ status: "pending_setup", invitationExpiresAtMs: 999 }, 1000), "expired");
  assert.equal(getAdminInvitationStatus({ status: "pending_setup", invitationExpiresAtMs: 1001 }, 1000), "pending_setup");
  assert.equal(getAdminInvitationStatus({ status: "active", invitationExpiresAtMs: 1 }, 1000), "active");
  assert.equal(getAdminInvitationStatus({ status: "pending_setup" }, 1000), "pending_setup");
  assert.equal(getAdminInvitationStatus(null, 1000), "unknown");
});

test("creator KYC access is limited to KYC and Super Admin roles", () => {
  assert.equal(canViewCreatorKyc({ admin: true, adminRole: "kyc" }), true);
  assert.equal(canViewCreatorKyc({ admin: true, adminRole: "super_admin" }), true);
  for (const role of ["finance", "moderation", "unknown"]) assert.equal(canViewCreatorKyc({ admin: true, adminRole: role }), false);
  assert.equal(canViewCreatorKyc({ admin: false, adminRole: "kyc" }), false);
  assert.equal(canViewCreatorKyc(null), false);
});

test("creator payout and payment access is limited to Finance and Super Admin", () => {
  for (const role of ["finance", "super_admin"]) {
    const claims = { admin: true, adminRole: role };
    assert.equal(canManageCreatorPayouts(claims), true);
    assert.equal(canViewAdminPayments(claims), true);
  }
  for (const role of ["kyc", "moderation", "unknown"]) {
    const claims = { admin: true, adminRole: role };
    assert.equal(canManageCreatorPayouts(claims), false);
    assert.equal(canViewAdminPayments(claims), false);
  }
  assert.equal(canManageCreatorPayouts({ admin: false, adminRole: "finance" }), false);
  assert.equal(canViewAdminPayments(null), false);
});

test("admin role, suspension and reactivation changes revoke existing sessions", () => {
  for (const operation of ["set_role", "suspend", "reactivate"]) assert.equal(shouldRevokeAdminSessions(operation), true);
  for (const operation of ["read", "invite", "unknown", null]) assert.equal(shouldRevokeAdminSessions(operation), false);
});

test("invitation rollback is restricted to the activation attempt that still owns the directory state", () => {
  const own = { status: "activating", activationId: "activation-a" };
  assert.equal(ownsInvitationActivation(own, "activation-a"), true);
  assert.equal(ownsInvitationActivation(own, "activation-b"), false);
  assert.equal(ownsInvitationActivation({ status: "active", activationId: "activation-a" }, "activation-a"), false);
  assert.equal(ownsInvitationActivation({ status: "activating", activationId: "activation-a" }, "activation-a", "rollback_pending"), false);
  assert.equal(ownsInvitationActivation(null, "activation-a"), false);
});

test("live admin authorization requires active directory status and an exact token role match", () => {
  for (const role of ADMIN_ROLES) {
    assert.equal(hasActiveAdminDirectoryAccess({ admin: true, adminRole: role }, { status: "active", role }), true);
    assert.equal(hasActiveAdminDirectoryAccess({ admin: true, adminRole: role }, { status: "suspended", role }), false);
    assert.equal(hasActiveAdminDirectoryAccess({ admin: true, adminRole: role }, { status: "pending_setup", role }), false);
    assert.equal(hasActiveAdminDirectoryAccess({ admin: true, adminRole: role }, { status: "active", role: "finance" }), role === "finance");
  }
  assert.equal(hasActiveAdminDirectoryAccess({ admin: false, adminRole: "finance" }, { status: "active", role: "finance" }), false);
  assert.equal(hasActiveAdminDirectoryAccess({ admin: true, adminRole: "unknown" }, { status: "active", role: "unknown" }), false);
  assert.equal(hasActiveAdminDirectoryAccess({ admin: true, adminRole: "finance" }, null), false);
});

test("only rollback-pending invitations with a saved claims snapshot can be recovered", () => {
  assert.equal(canRecoverInvitationRollback({
    status: "rollback_pending", activationId: "activation-a", rollbackCustomClaims: {}
  }), true);
  assert.equal(canRecoverInvitationRollback({
    status: "rollback_pending", activationId: "activation-a", rollbackCustomClaims: { admin: false }
  }), true);
  assert.equal(canRecoverInvitationRollback({
    status: "rollback_pending", activationId: "activation-a"
  }), false);
  assert.equal(canRecoverInvitationRollback({
    status: "activating", activationId: "activation-a", rollbackCustomClaims: {}
  }), false);
  assert.equal(canRecoverInvitationRollback({
    status: "rollback_pending", activationId: "", rollbackCustomClaims: {}
  }), false);
  assert.equal(canRecoverInvitationRollback(null), false);
});
