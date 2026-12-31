"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const {
  ADMIN_ROLES,
  canChangeAdminRole,
  canSuspendAdmin,
  canReactivateAdmin,
  canManageAdminTarget
} = require("./admin-access-policy");

test("only supported roles can be assigned", () => {
  for (const role of ADMIN_ROLES) {
    assert.equal(canChangeAdminRole({ admin: true, adminRole: "finance" }, role), true);
  }
  for (const role of ["owner", "", null, undefined]) {
    assert.equal(canChangeAdminRole({ admin: true, adminRole: "finance" }, role), false);
  }
});

test("an active Super Admin cannot be demoted through ordinary access management", () => {
  assert.equal(canChangeAdminRole({ admin: true, adminRole: "super_admin" }, "super_admin"), true);
  for (const role of ["finance", "kyc", "moderation"]) {
    assert.equal(canChangeAdminRole({ admin: true, adminRole: "super_admin" }, role), false);
  }
});

test("only active non-Super-Admin administrators can be suspended", () => {
  for (const role of ["finance", "kyc", "moderation"]) {
    assert.equal(canSuspendAdmin({ admin: true, adminRole: role }), true);
  }
  assert.equal(canSuspendAdmin({ admin: true, adminRole: "super_admin" }), false);
  assert.equal(canSuspendAdmin({ admin: false, adminRole: "finance" }), false);
  assert.equal(canSuspendAdmin({ admin: true, adminRole: "unknown" }), false);
  assert.equal(canSuspendAdmin(null), false);
});

test("reactivation requires a suspended record with a supported prior role", () => {
  for (const role of ADMIN_ROLES) {
    assert.equal(canReactivateAdmin({ status: "suspended", role }), true);
  }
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
