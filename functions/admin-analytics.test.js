"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const { canViewAnalytics, analyticsScopes } = require("./admin-analytics");

test("analytics access requires a valid administrator claim and role", () => {
  assert.equal(canViewAnalytics({admin:true,adminRole:"super_admin"}), true);
  assert.equal(canViewAnalytics({admin:true,adminRole:"finance"}), true);
  assert.equal(canViewAnalytics({admin:false,adminRole:"super_admin"}), false);
  assert.equal(canViewAnalytics({admin:true,adminRole:"unknown"}), false);
  assert.equal(canViewAnalytics(null), false);
});
test("analytics scopes follow least-privilege roles", () => {
  assert.deepEqual(analyticsScopes("super_admin"), {community:true,finance:true,kyc:true});
  assert.deepEqual(analyticsScopes("moderation"), {community:true,finance:false,kyc:false});
  assert.deepEqual(analyticsScopes("finance"), {community:false,finance:true,kyc:false});
  assert.deepEqual(analyticsScopes("kyc"), {community:false,finance:false,kyc:true});
});
