"use strict";

// Shared policy for the future server-side Story reader.
// Owners can always read their own Stories. Other viewers need a public
// profile or an accepted friendship, and either-side blocking denies access.
function canViewerReadStory({
  viewerUid,
  ownerUid,
  profileIsPublic = false,
  isAcceptedFriend = false,
  isBlocked = false
}) {
  if (typeof viewerUid !== "string" || !viewerUid ||
      typeof ownerUid !== "string" || !ownerUid) return false;
  if (viewerUid === ownerUid) return true;
  if (isBlocked === true) return false;
  return profileIsPublic === true || isAcceptedFriend === true;
}

module.exports = { canViewerReadStory };
