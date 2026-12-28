"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const { buildNextStoryCursor } = require("./story-page");

function doc(id, expiresAtMs) {
  return { id, get: (field) => field === "expiresAtMs" ? expiresAtMs : undefined };
}

test("continues after the last Story returned when another visible Story exists", () => {
  const visible = [
    { indexDoc: doc("a", 900) },
    { indexDoc: doc("b", 800) },
    { indexDoc: doc("c", 700) }
  ];
  assert.deepEqual(buildNextStoryCursor({
    visible, pageSize: 2, indexDocs: visible.map(x => x.indexDoc), scanLimit: 10
  }), { expiresAtMs: 800, storyId: "b" });
});

test("continues after the last scanned index when a full scan contains too few visible Stories", () => {
  const indexDocs = [doc("a", 900), doc("b", 800), doc("c", 700)];
  assert.deepEqual(buildNextStoryCursor({
    visible: [{ indexDoc: indexDocs[0] }],
    pageSize: 2, indexDocs, scanLimit: 3
  }), { expiresAtMs: 700, storyId: "c" });
});

test("returns no cursor when the index scan is not full and the visible page is exhausted", () => {
  assert.equal(buildNextStoryCursor({
    visible: [{ indexDoc: doc("a", 900) }],
    pageSize: 2, indexDocs: [doc("a", 900)], scanLimit: 3
  }), null);
});

test("returns no cursor for an empty visible page after a short scan", () => {
  assert.equal(buildNextStoryCursor({
    visible: [], pageSize: 2, indexDocs: [doc("a", 900)], scanLimit: 3
  }), null);
});

test("rejects invalid pagination state", () => {
  assert.throws(() => buildNextStoryCursor({
    visible: [], pageSize: 0, indexDocs: [], scanLimit: 5
  }), TypeError);
});

const { buildVisibleStory } = require("./story-page");

const baseStoryInput = {
  indexDoc: doc("story-1", 9000),
  indexed: { storyId: "story-1", ownerUid: "owner-1" },
  story: {
    uid: "owner-1",
    createdAt: { toMillis: () => 1000 },
    expiresAt: { toMillis: () => 9000 },
    mediaType: "image",
    authorName: "Owner"
  },
  viewerUid: "viewer-1",
  access: { profileIsPublic: true, isAcceptedFriend: false, isBlocked: false },
  nowMs: 5000
};

test("returns minimal metadata for an authorized active Story", () => {
  const result = buildVisibleStory(baseStoryInput);
  assert.deepEqual(result, {
    storyId: "story-1",
    ownerUid: "owner-1",
    authorName: "Owner",
    mediaType: "image",
    createdAtMs: 1000,
    expiresAtMs: 9000
  });
  assert.equal("mediaUrl" in result, false);
});

test("excludes expired Stories", () => {
  assert.equal(buildVisibleStory({
    ...baseStoryInput,
    story: { ...baseStoryInput.story, expiresAt: { toMillis: () => 5000 } }
  }), null);
});

test("excludes malformed media types and mismatched index owners", () => {
  assert.equal(buildVisibleStory({
    ...baseStoryInput,
    story: { ...baseStoryInput.story, mediaType: "document" }
  }), null);
  assert.equal(buildVisibleStory({
    ...baseStoryInput,
    indexed: { storyId: "story-1", ownerUid: "other-owner" }
  }), null);
});

test("blocks deny metadata even when the profile is public", () => {
  assert.equal(buildVisibleStory({
    ...baseStoryInput,
    access: { profileIsPublic: true, isAcceptedFriend: false, isBlocked: true }
  }), null);
});

test("friends-only Stories deny strangers and allow accepted friends", () => {
  const story = { ...baseStoryInput.story, audience: "friends" };
  assert.equal(buildVisibleStory({ ...baseStoryInput, story }), null);
  assert.ok(buildVisibleStory({
    ...baseStoryInput,
    story,
    access: { profileIsPublic: true, isAcceptedFriend: true, isBlocked: false }
  }));
});

test("legacy Stories use the 24-hour expiry fallback", () => {
  const result = buildVisibleStory({
    ...baseStoryInput,
    story: { uid: "owner-1", createdAt: { toMillis: () => 1000 }, mediaType: "video" }
  });
  assert.equal(result.expiresAtMs, 1000 + 24 * 60 * 60 * 1000);
});
