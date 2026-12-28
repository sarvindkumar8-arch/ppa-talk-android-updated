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


test("feed scan advances past stale entries while keeping a bounded work window", () => {
  const { getNextFeedScanEnd } = require("./feed-page");
  assert.equal(getNextFeedScanEnd({ offset: 0, nextOffset: 0, total: 100, pageSize: 20 }), 30);
  assert.equal(getNextFeedScanEnd({ offset: 0, nextOffset: 30, total: 100, pageSize: 20 }), 60);
  assert.equal(getNextFeedScanEnd({ offset: 80, nextOffset: 80, total: 95, pageSize: 20 }), 95);
});

test("feed scan window rejects invalid offsets and page sizes", () => {
  const { getNextFeedScanEnd } = require("./feed-page");
  assert.throws(() => getNextFeedScanEnd({ offset: -1, nextOffset: 0, total: 10, pageSize: 20 }), TypeError);
  assert.throws(() => getNextFeedScanEnd({ offset: 0, nextOffset: 11, total: 10, pageSize: 20 }), TypeError);
  assert.throws(() => getNextFeedScanEnd({ offset: 0, nextOffset: 0, total: 10, pageSize: 0 }), TypeError);
});
