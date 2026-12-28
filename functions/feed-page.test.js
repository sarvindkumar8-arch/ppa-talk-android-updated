"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const { canViewerReadPost } = require("./feed-page");

test("owner can read own posts regardless of audience", () => {
  for (const audience of ["public", "friends", "private"]) {
    assert.equal(canViewerReadPost({
      viewerUid: "u1", ownerUid: "u1", audience,
      profileIsPublic: false, isAcceptedFriend: false, isBlocked: false
    }), true);
  }
});

test("public profile exposes only public audience posts", () => {
  assert.equal(canViewerReadPost({
    viewerUid: "u1", ownerUid: "u2", audience: "public",
    profileIsPublic: true, isAcceptedFriend: false, isBlocked: false
  }), true);
  for (const audience of ["friends", "private"]) {
    assert.equal(canViewerReadPost({
      viewerUid: "u1", ownerUid: "u2", audience,
      profileIsPublic: true, isAcceptedFriend: false, isBlocked: false
    }), false);
  }
});

test("accepted friends can read public and friends posts, not private posts", () => {
  for (const audience of ["public", "friends"]) {
    assert.equal(canViewerReadPost({
      viewerUid: "u1", ownerUid: "u2", audience,
      profileIsPublic: false, isAcceptedFriend: true, isBlocked: false
    }), true);
  }
  assert.equal(canViewerReadPost({
    viewerUid: "u1", ownerUid: "u2", audience: "private",
    profileIsPublic: false, isAcceptedFriend: true, isBlocked: false
  }), false);
});

test("block in either direction overrides visibility", () => {
  assert.equal(canViewerReadPost({
    viewerUid: "u1", ownerUid: "u2", audience: "public",
    profileIsPublic: true, isAcceptedFriend: true, isBlocked: true
  }), false);
});

test("unrelated users cannot read private or friends posts", () => {
  for (const audience of ["public", "friends", "private"]) {
    assert.equal(canViewerReadPost({
      viewerUid: "u1", ownerUid: "u2", audience,
      profileIsPublic: false, isAcceptedFriend: false, isBlocked: false
    }), false);
  }
});
