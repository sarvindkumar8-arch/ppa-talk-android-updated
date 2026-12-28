"use strict";

function buildNextStoryCursor({ visible, pageSize, indexDocs, scanLimit }) {
  if (!Array.isArray(visible) || !Number.isInteger(pageSize) || pageSize < 1 ||
      !Array.isArray(indexDocs) || !Number.isInteger(scanLimit) || scanLimit < 1) {
    throw new TypeError("Invalid Story pagination state.");
  }
  if (visible.length > pageSize) {
    const lastReturned = visible[pageSize - 1]?.indexDoc;
    if (!lastReturned || !Number.isFinite(Number(lastReturned.get("expiresAtMs")))) return null;
    return {
      expiresAtMs: Number(lastReturned.get("expiresAtMs")),
      storyId: lastReturned.id
    };
  }
  if (indexDocs.length === scanLimit) {
    const lastScanned = indexDocs[indexDocs.length - 1];
    if (!lastScanned || !Number.isFinite(Number(lastScanned.get("expiresAtMs")))) return null;
    return {
      expiresAtMs: Number(lastScanned.get("expiresAtMs")),
      storyId: lastScanned.id
    };
  }
  return null;
}

module.exports = { buildNextStoryCursor };
