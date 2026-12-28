"use strict";

const { canViewerReadStory } = require("./story-access");

function buildVisibleStory({ indexDoc, indexed, story, viewerUid, access, nowMs = Date.now() }) {
  if (!indexDoc || typeof indexDoc.id !== "string" || !indexed || !story) return null;
  const ownerUid = typeof indexed.ownerUid === "string" ? indexed.ownerUid : "";
  if (!ownerUid || indexed.storyId !== indexDoc.id || story.uid !== ownerUid) return null;

  const createdAtMs = story.createdAt?.toMillis?.() ??
    (story.createdAt instanceof Date ? story.createdAt.getTime() : null);
  const explicitExpiryMs = story.expiresAt?.toMillis?.() ??
    (story.expiresAt instanceof Date ? story.expiresAt.getTime() : null);
  const expiresAtMs = explicitExpiryMs ??
    (Number.isFinite(createdAtMs) ? createdAtMs + 24 * 60 * 60 * 1000 : null);
  if (!Number.isFinite(expiresAtMs) || expiresAtMs <= nowMs) return null;
  if (!["image", "video"].includes(story.mediaType)) return null;

  if (!canViewerReadStory({
    viewerUid,
    ownerUid,
    ...(access || {}),
    audience: story.audience || ""
  })) return null;

  return {
    storyId: indexDoc.id,
    ownerUid,
    authorName: typeof story.authorName === "string" ? story.authorName : "",
    mediaType: story.mediaType === "video" ? "video" : "image",
    createdAtMs: Number.isFinite(createdAtMs) ? createdAtMs : null,
    expiresAtMs
  };
}

function buildNextStoryCursor({ visible, pageSize, indexDocs, scanLimit }) {
  if (!Array.isArray(visible) || !Number.isInteger(pageSize) || pageSize < 1 ||
      !Array.isArray(indexDocs) || !Number.isInteger(scanLimit) || scanLimit < 1) {
    throw new TypeError("Invalid Story pagination state.");
  }
  if (visible.length > pageSize) {
    const lastReturned = visible[pageSize - 1]?.indexDoc;
    if (!lastReturned || !Number.isFinite(Number(lastReturned.get("expiresAtMs")))) return null;
    return { expiresAtMs: Number(lastReturned.get("expiresAtMs")), storyId: lastReturned.id };
  }
  if (indexDocs.length === scanLimit) {
    const lastScanned = indexDocs[indexDocs.length - 1];
    if (!lastScanned || !Number.isFinite(Number(lastScanned.get("expiresAtMs")))) return null;
    return { expiresAtMs: Number(lastScanned.get("expiresAtMs")), storyId: lastScanned.id };
  }
  return null;
}

module.exports = { buildVisibleStory, buildNextStoryCursor };
