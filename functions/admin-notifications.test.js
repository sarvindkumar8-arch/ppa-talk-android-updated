"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const { validateAdminAnnouncement, isAnnouncementAdmin } = require("./admin-notifications");

test("validates and trims an admin announcement", () => {
  const result = validateAdminAnnouncement({
    title: "  Service update  ",
    body: "  PPA CONNECT will be updated tonight.  ",
    requestId: "announcement_request_20261225_0001"
  });
  assert.equal(result.ok, true);
  assert.equal(result.value.title, "Service update");
  assert.equal(result.value.body, "PPA CONNECT will be updated tonight.");
});

test("rejects missing or out-of-range title and body", () => {
  assert.equal(validateAdminAnnouncement({ title: "x", body: "valid message", requestId: "announcement_request_20261225_0001" }).ok, false);
  assert.equal(validateAdminAnnouncement({ title: "Valid title", body: "tiny", requestId: "announcement_request_20261225_0001" }).ok, false);
  assert.equal(validateAdminAnnouncement({ title: "Valid title", body: "x".repeat(501), requestId: "announcement_request_20261225_0001" }).ok, false);
});

test("requires an idempotency request ID", () => {
  assert.equal(validateAdminAnnouncement({ title: "Valid title", body: "A valid announcement body", requestId: "bad" }).ok, false);
});

test("only Super Admin may send platform announcements", () => {
  assert.equal(isAnnouncementAdmin({ admin: true, adminRole: "super_admin" }), true);
  assert.equal(isAnnouncementAdmin({ admin: true, adminRole: "finance" }), false);
  assert.equal(isAnnouncementAdmin({ admin: false, adminRole: "super_admin" }), false);
});
