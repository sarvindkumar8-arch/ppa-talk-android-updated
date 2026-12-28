"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const { buildActiveStoryIndex } = require("./story-index");

const ts = (ms) => ({ toMillis: () => ms });

test("indexes only minimal fields for an active Story", () => {
  const result = buildActiveStoryIndex("s1", {
    uid: "owner-1", createdAt: ts(1000), expiresAt: ts(5000),
    mediaUrl: "secret-url", caption: "private caption"
  }, 2000);
  assert.deepEqual(result, {
    storyId: "s1", ownerUid: "owner-1", createdAtMs: 1000, expiresAtMs: 5000
  });
  assert.equal("mediaUrl" in result, false);
  assert.equal("caption" in result, false);
});

test("uses the existing 24-hour fallback for legacy Stories", () => {
  const result = buildActiveStoryIndex("legacy", {
    uid: "owner-1", createdAt: ts(1000)
  }, 2000);
  assert.equal(result.expiresAtMs, 1000 + 24 * 60 * 60 * 1000);
});

test("does not index expired or malformed Stories", () => {
  assert.equal(buildActiveStoryIndex("expired", {
    uid: "owner-1", createdAt: ts(1000), expiresAt: ts(2000)
  }, 2000), null);
  assert.equal(buildActiveStoryIndex("missing-owner", {
    createdAt: ts(1000), expiresAt: ts(5000)
  }, 2000), null);
  assert.equal(buildActiveStoryIndex("missing-time", { uid: "owner-1" }, 2000), null);
  assert.equal(buildActiveStoryIndex("", { uid: "owner-1" }, 0), null);
});
