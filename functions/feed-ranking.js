"use strict";
const { createHash } = require("node:crypto");

function stableUnit(seed, value) {
  const digest = createHash("sha256").update(String(seed) + ":" + String(value)).digest();
  return digest.readUInt32BE(0) / 0xffffffff;
}

function normalizeTokens(value) {
  if (Array.isArray(value)) return value.flatMap(normalizeTokens);
  if (typeof value !== "string") return [];
  return value.toLowerCase().split(/[^a-z0-9]+/).filter((token) => token.length > 1).slice(0, 40);
}

function scoreFeedCandidate(candidate, context, nowMs, seed) {
  const tags = normalizeTokens(candidate.tags || candidate.hashtags || candidate.caption || "");
  const interests = new Set(normalizeTokens(context.interests || ""));
  const watched = context.watchedTagWeights || {};
  let interestScore = 0;
  for (const tag of tags) {
    if (interests.has(tag)) interestScore += 1.5;
    interestScore += Math.max(0, Math.min(5, Number(watched[tag] || 0))) * 0.7;
  }
  const creatorScore = Math.max(0, Math.min(5, Number((context.creatorWeights || {})[candidate.ownerUid] || 0)));
  const ageHours = Math.max(0, (nowMs - Number(candidate.createdAtMillis || nowMs)) / 3600000);
  const freshnessScore = 4 * Math.exp(-ageHours / 72);
  const seenPenalty = (context.recentlySeenIds || new Set()).has(candidate.id) ? 5 : 0;
  const friendScore = (context.friendUids || new Set()).has(candidate.ownerUid) ? 2.25 : 0;
  const discoveryScore = stableUnit(seed, candidate.id) * 1.8;
  return interestScore + creatorScore + freshnessScore + friendScore + discoveryScore - seenPenalty;
}

function rankFeedCandidates(candidates, context = {}, options = {}) {
  const nowMs = Number(options.nowMs || Date.now());
  const seed = String(options.seed || "feed-session");
  const scored = candidates.map((candidate) => ({
    candidate,
    score: scoreFeedCandidate(candidate, context, nowMs, seed)
  })).sort((a, b) => b.score - a.score || String(a.candidate.id).localeCompare(String(b.candidate.id)));

  // Interleave creators where possible to avoid long runs from one account.
  const ranked = [];
  const remaining = scored.slice();
  let previousOwner = null;
  while (remaining.length) {
    let index = remaining.findIndex((item) => item.candidate.ownerUid !== previousOwner);
    if (index < 0) index = 0;
    const [next] = remaining.splice(index, 1);
    ranked.push(next.candidate);
    previousOwner = next.candidate.ownerUid;
  }
  return ranked;
}

function getSessionPage(items, cursor, pageSize) {
  if (!Array.isArray(items)) throw new TypeError("Session items must be an array.");
  if (!Number.isInteger(pageSize) || pageSize < 1 || pageSize > 30) {
    throw new RangeError("Page size must be between 1 and 30.");
  }
  const offset = cursor == null ? 0 : Number(cursor.offset);
  if (!Number.isInteger(offset) || offset < 0 || offset > items.length) {
    throw new TypeError("Invalid session cursor.");
  }
  const page = items.slice(offset, offset + pageSize);
  const nextOffset = offset + page.length;
  return {
    items: page,
    nextCursor: nextOffset < items.length ? { offset: nextOffset } : null
  };
}

module.exports = { normalizeTokens, scoreFeedCandidate, rankFeedCandidates, getSessionPage };
