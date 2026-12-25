"use strict";

const ADMIN_ROLES = Object.freeze(["super_admin", "finance", "kyc", "moderation"]);

function canChangeAdminRole(currentClaims, requestedRole) {
  if (!ADMIN_ROLES.includes(requestedRole)) return false;
  const claims = currentClaims && typeof currentClaims === "object" ? currentClaims : {};
  // Super Admin access is the recovery root and cannot be demoted here.
  if (claims.admin === true && claims.adminRole === "super_admin" && requestedRole !== "super_admin") return false;
  return true;
}

module.exports = { ADMIN_ROLES, canChangeAdminRole };
