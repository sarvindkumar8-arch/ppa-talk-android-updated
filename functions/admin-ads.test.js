"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const { validateCampaign, canManageCampaigns, canViewCampaigns, validateCampaignStatus } = require("./admin-ads");

const valid = {
  name: "Summer launch",
  advertiser: "PPA Partner",
  placement: "feed",
  destinationUrl: "https://example.com/offer",
  budgetRupees: 25000,
  startDate: "2026-12-25",
  endDate: "2027-01-25"
};

test("validates and trims a campaign draft", () => {
  const result = validateCampaign({ ...valid, name: "  Summer launch  " });
  assert.equal(result.ok, true);
  assert.equal(result.value.name, "Summer launch");
});

test("rejects non-HTTPS destination and unsupported placement", () => {
  assert.equal(validateCampaign({ ...valid, destinationUrl: "http://example.com" }).ok, false);
  assert.equal(validateCampaign({ ...valid, placement: "stories" }).ok, false);
});

test("rejects invalid budget and date range", () => {
  assert.equal(validateCampaign({ ...valid, budgetRupees: -10 }).ok, false);
  assert.equal(validateCampaign({ ...valid, endDate: "2026-12-01" }).ok, false);
});

test("campaign permissions are role-scoped", () => {
  assert.equal(canManageCampaigns({ admin: true, adminRole: "super_admin" }), true);
  assert.equal(canManageCampaigns({ admin: true, adminRole: "finance" }), false);
  assert.equal(canViewCampaigns({ admin: true, adminRole: "finance" }), true);
  assert.equal(canViewCampaigns({ admin: true, adminRole: "moderation" }), false);
});

test("only approved or paused are valid review states", () => {
  assert.equal(validateCampaignStatus("approved"), true);
  assert.equal(validateCampaignStatus("paused"), true);
  assert.equal(validateCampaignStatus("draft"), false);
});
