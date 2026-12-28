"use strict";

// Minimal server-only active Story index. No media URLs, captions, or profile
// data are copied. The source Story remains authoritative for every future read.
const DAY_MS = 24 * 60 * 60 * 1000;

function timestampMillis(value) {
  if (value && typeof value.toMillis === "function") return value.toMillis();
  if (value instanceof Date) return value.getTime();
  if (typeof value === "number" && Number.isFinite(value)) return value;
  return null;
}

function buildActiveStoryIndex(storyId, story, nowMs = Date.now()) {
  if (typeof storyId !== "string" || !storyId.trim() ||
      !story || typeof story !== "object") return null;
  const ownerUid = typeof story.uid === "string" ? story.uid.trim() : "";
  if (!ownerUid) return null;
  const createdAtMs = timestampMillis(story.createdAt);
  const explicitExpiryMs = timestampMillis(story.expiresAt);
  // Legacy Stories without expiresAt retain the app's established 24-hour rule.
  const expiresAtMs = explicitExpiryMs ?? (createdAtMs === null ? null : createdAtMs + DAY_MS);
  if (expiresAtMs === null || expiresAtMs <= nowMs) return null;
  return {
    storyId: storyId.trim(),
    ownerUid,
    createdAtMs,
    expiresAtMs
  };
}

module.exports = { buildActiveStoryIndex };
