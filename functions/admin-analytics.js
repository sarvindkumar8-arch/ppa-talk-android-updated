"use strict";

const ROLES = ["super_admin", "finance", "kyc", "moderation"];
function canViewAnalytics(claims) {
  return claims?.admin === true && ROLES.includes(claims?.adminRole);
}
function analyticsScopes(role) {
  return {
    community: role === "super_admin" || role === "moderation",
    finance: role === "super_admin" || role === "finance",
    kyc: role === "super_admin" || role === "kyc"
  };
}
module.exports = { canViewAnalytics, analyticsScopes, ROLES };
