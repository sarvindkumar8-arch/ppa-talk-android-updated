"use strict";

function canViewerReadPost({
  viewerUid, ownerUid, audience, profileIsPublic, isAcceptedFriend, isBlocked
}) {
  if (!viewerUid || !ownerUid || isBlocked) return false;
  if (viewerUid === ownerUid) return true;
  if (profileIsPublic && audience === "public") return true;
  return isAcceptedFriend && ["public", "friends"].includes(audience);
}

module.exports = { canViewerReadPost };
