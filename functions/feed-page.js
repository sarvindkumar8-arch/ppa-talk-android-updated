"use strict";

function canViewerReadPost({
  viewerUid, ownerUid, audience, profileIsPublic, isAcceptedFriend, isBlocked
}) {
  if (!viewerUid || !ownerUid || isBlocked) return false;
  if (viewerUid === ownerUid) return true;
  if (profileIsPublic && audience === "public") return true;
  return isAcceptedFriend && ["public", "friends"].includes(audience);
}

function getNextFeedScanEnd({ offset, nextOffset, total, pageSize }) {
  if (![offset, nextOffset, total, pageSize].every(Number.isSafeInteger) ||
      offset < 0 || nextOffset < offset || total < nextOffset || pageSize < 1) {
    throw new TypeError("Invalid feed scan window.");
  }
  const maxScanEnd = Math.min(total, offset + pageSize * 5);
  return Math.min(maxScanEnd, nextOffset + Math.min(30, pageSize * 2));
}

module.exports = { canViewerReadPost, getNextFeedScanEnd };
