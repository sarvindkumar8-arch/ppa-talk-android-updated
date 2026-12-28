"use strict";

function buildFeedPostIndex(postId, post, fallbackCreatedAt, fallbackUpdatedAt) {
  if (typeof postId !== "string" || !postId.trim()) return null;
  const source = post && typeof post === "object" ? post : {};
  const ownerUid = typeof source.uid === "string" ? source.uid.trim() : "";
  if (!ownerUid) return null;
  const audience = ["public", "friends", "private"].includes(source.audience)
    ? source.audience : "public";
  return {
    postId: postId.trim(), ownerUid, audience,
    createdAt: source.createdAt || fallbackCreatedAt || null,
    mediaType: typeof source.mediaType === "string" ? source.mediaType : "",
    postType: typeof source.postType === "string" ? source.postType : "",
    isVideo: source.mediaType === "video" || source.postType === "reel",
    sourceUpdatedAt: source.updatedAt || fallbackUpdatedAt || null
  };
}
module.exports = { buildFeedPostIndex };
