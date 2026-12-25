"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const { canChangeAdminRole } = require("./admin-access-policy");

test("ordinary administrators can be assigned any supported role", () => {
  for (const role of ["super_admin", "finance", "kyc", "moderation"]) {
    assert.equal(canChangeAdminRole({ admin: true, adminRole: "finance" }, role), true);
  }
});

test("an active Super Admin cannot be demoted through ordinary access management", () => {
  assert.equal(canChangeAdminRole({ admin: true, adminRole: "super_admin" }, "super_admin"), true);
  for (const role of ["finance", "kyc", "moderation"]) {
    assert.equal(canChangeAdminRole({ admin: true, adminRole: "super_admin" }, role), false);
  }
});

test("unsupported roles and inactive claims are handled safely", () => {
  assert.equal(canChangeAdminRole({ admin: true, adminRole: "finance" }, "owner"), false);
  assert.equal(canChangeAdminRole({ admin: false, adminRole: "super_admin" }, "finance"), true);
});
