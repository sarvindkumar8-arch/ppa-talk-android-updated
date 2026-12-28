"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const { buildFeedPostIndex } = require("./feed-post-index");

test("builds minimal index without media URLs or profile details", () => {
  const createdAt = { seconds: 100 }, updatedAt = { seconds: 110 };
  const result = buildFeedPostIndex("post-1", {
    uid: " user-1 ", audience: "public", mediaType: "image", postType: "post",
    mediaUrl: "https://private.example/image.jpg", displayName: "Private Name",
    profilePhoto: "https://private.example/avatar.jpg"
  }, createdAt, updatedAt);
  assert.deepEqual(result, {
    postId: "post-1", ownerUid: "user-1", audience: "public", createdAt,
    mediaType: "image", postType: "post", isVideo: false, sourceUpdatedAt: updatedAt
  });
  assert.equal("mediaUrl" in result, false);
  assert.equal("displayName" in result, false);
  assert.equal("profilePhoto" in result, false);
});
test("identifies reels and videos", () => {
  assert.equal(buildFeedPostIndex("a", { uid: "u", postType: "reel" }).isVideo, true);
  assert.equal(buildFeedPostIndex("b", { uid: "u", mediaType: "video" }).isVideo, true);
  assert.equal(buildFeedPostIndex("c", { uid: "u", mediaType: "image" }).isVideo, false);
});
test("defaults invalid audience to public, matching current trigger", () => {
  assert.equal(buildFeedPostIndex("p", { uid: "u", audience: "unexpected" }).audience, "public");
});
test("rejects missing post IDs and owner UIDs", () => {
  assert.equal(buildFeedPostIndex("", { uid: "u" }), null);
  assert.equal(buildFeedPostIndex("p", {}), null);
  assert.equal(buildFeedPostIndex("p", { uid: "  " }), null);
});
