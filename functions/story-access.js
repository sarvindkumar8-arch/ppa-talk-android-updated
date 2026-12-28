"use strict";

// Story visibility mirrors the app's existing Story policy while also
// applying bilateral block checks before metadata or media can be returned.
function canViewerReadStory({
  viewerUid,
  ownerUid,
  profileIsPublic = false,
  isAcceptedFriend = false,
  isBlocked = false,
  audience = ""
}) {
  if (typeof viewerUid !== "string" || !viewerUid ||
      typeof ownerUid !== "string" || !ownerUid) return false;
  if (viewerUid === ownerUid) return true;
  if (isBlocked === true) return false;

  const normalizedAudience = typeof audience === "string" ? audience.toLowerCase() : "";
  if (normalizedAudience && !["public", "friends", "private"].includes(normalizedAudience)) return false;
  if (normalizedAudience === "private") return false;
  if (normalizedAudience === "public") {
    return (profileIsPublic === true && true) || isAcceptedFriend === true;
  }
  // Legacy Stories without an explicit audience retain profile-public or
  // accepted-friend visibility. Explicit "friends" Stories require friendship.
  if (normalizedAudience === "friends") return isAcceptedFriend === true;
  return profileIsPublic === true || isAcceptedFriend === true;
}

module.exports = { canViewerReadStory };
