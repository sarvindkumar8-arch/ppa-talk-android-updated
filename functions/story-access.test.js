"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const { canViewerReadStory } = require("./story-access");

const base = {
  viewerUid: "viewer-1",
  ownerUid: "owner-1"
};

test("public profile Stories are visible to signed-in non-blocked viewers", () => {
  assert.equal(canViewerReadStory({ ...base, profileIsPublic: true }), true);
});

test("private profile Stories are visible to accepted friends", () => {
  assert.equal(canViewerReadStory({ ...base, isAcceptedFriend: true }), true);
});

test("private profile Stories are not visible to strangers", () => {
  assert.equal(canViewerReadStory(base), false);
});

test("blocking denies Story access even for public profiles or accepted friends", () => {
  assert.equal(canViewerReadStory({ ...base, profileIsPublic: true, isBlocked: true }), false);
  assert.equal(canViewerReadStory({ ...base, isAcceptedFriend: true, isBlocked: true }), false);
});

test("owners can read their own Stories, including private Stories", () => {
  assert.equal(canViewerReadStory({
    viewerUid: "owner-1",
    ownerUid: "owner-1",
    isBlocked: true
  }), true);
});

test("malformed viewer or owner identifiers are denied", () => {
  assert.equal(canViewerReadStory({ viewerUid: "", ownerUid: "owner-1", profileIsPublic: true }), false);
  assert.equal(canViewerReadStory({ viewerUid: "viewer-1", ownerUid: null, profileIsPublic: true }), false);
});
