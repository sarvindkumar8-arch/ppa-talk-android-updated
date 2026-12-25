"use strict";

const PLACEMENTS = ["feed", "reels", "live"];
const STATUSES = ["draft", "approved", "paused"];

function validateCampaign(input) {
  const name = typeof input?.name === "string" ? input.name.trim() : "";
  const advertiser = typeof input?.advertiser === "string" ? input.advertiser.trim() : "";
  const placement = input?.placement;
  const destinationUrl = typeof input?.destinationUrl === "string" ? input.destinationUrl.trim() : "";
  const budgetRupees = input?.budgetRupees;
  const startDate = typeof input?.startDate === "string" ? input.startDate : "";
  const endDate = typeof input?.endDate === "string" ? input.endDate : "";
  if (name.length < 3 || name.length > 100) return { ok: false, error: "Campaign name must be 3–100 characters." };
  if (advertiser.length < 2 || advertiser.length > 80) return { ok: false, error: "Advertiser must be 2–80 characters." };
  if (!PLACEMENTS.includes(placement)) return { ok: false, error: "Choose a valid ad placement." };
  let parsed;
  try { parsed = new URL(destinationUrl); } catch { return { ok: false, error: "Destination must be a valid HTTPS URL." }; }
  if (parsed.protocol !== "https:" || destinationUrl.length > 500) return { ok: false, error: "Destination must be a valid HTTPS URL under 500 characters." };
  if (!Number.isSafeInteger(budgetRupees) || budgetRupees < 1 || budgetRupees > 100000000) return { ok: false, error: "Budget must be a whole rupee amount between 1 and 10 crore." };
  if (!/^\d{4}-\d{2}-\d{2}$/.test(startDate) || !/^\d{4}-\d{2}-\d{2}$/.test(endDate) || endDate < startDate) {
    return { ok: false, error: "Provide valid campaign dates; end date cannot be before start date." };
  }
  return { ok: true, value: { name, advertiser, placement, destinationUrl, budgetRupees, startDate, endDate } };
}

function canManageCampaigns(claims) {
  return claims?.admin === true && claims?.adminRole === "super_admin";
}
function canViewCampaigns(claims) {
  return claims?.admin === true && ["super_admin", "finance"].includes(claims?.adminRole);
}
function validateCampaignStatus(status) {
  return STATUSES.includes(status) && status !== "draft";
}

module.exports = { validateCampaign, canManageCampaigns, canViewCampaigns, validateCampaignStatus, PLACEMENTS, STATUSES };
