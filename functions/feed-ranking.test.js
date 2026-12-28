"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const { rankFeedCandidates, getSessionPage } = require("./feed-ranking");

test("interest and watch signals raise matching topic posts", () => {
  const posts = [
    { id: "dance", ownerUid: "a", tags: ["dance"], createdAtMillis: 1000 },
    { id: "food", ownerUid: "b", tags: ["food"], createdAtMillis: 1000 }
  ];
  const ranked = rankFeedCandidates(posts, { interests: "dance", watchedTagWeights: { dance: 4 } }, { nowMs: 1000, seed: "same" });
  assert.equal(ranked[0].id, "dance");
});

test("fresh posts rank above old posts when other signals are equal", () => {
  const posts = [
    { id: "old", ownerUid: "a", createdAtMillis: 1 },
    { id: "new", ownerUid: "b", createdAtMillis: 2592000000 }
  ];
  const ranked = rankFeedCandidates(posts, {}, { nowMs: 2592000000, seed: "same" });
  assert.equal(ranked[0].id, "new");
});

test("recently seen posts receive a lower score", () => {
  const posts = [
    { id: "seen", ownerUid: "a", createdAtMillis: 1000 },
    { id: "unseen", ownerUid: "b", createdAtMillis: 1000 }
  ];
  const ranked = rankFeedCandidates(posts, { recentlySeenIds: new Set(["seen"]) }, { nowMs: 1000, seed: "same" });
  assert.equal(ranked[0].id, "unseen");
});

test("session pages are stable, ordered, and contain no duplicates", () => {
  const items = Array.from({ length: 53 }, (_, i) => ({ id: "p" + i }));
  const first = getSessionPage(items, null, 20);
  const second = getSessionPage(items, first.nextCursor, 20);
  const third = getSessionPage(items, second.nextCursor, 20);
  const all = [...first.items, ...second.items, ...third.items].map((x) => x.id);
  assert.equal(all.length, 53);
  assert.equal(new Set(all).size, 53);
  assert.equal(first.nextCursor.offset, 20);
  assert.equal(second.nextCursor.offset, 40);
  assert.equal(third.nextCursor, null);
});

test("different session seeds can change discovery ordering", () => {
  const posts = Array.from({ length: 20 }, (_, i) => ({ id: "p" + i, ownerUid: "same", createdAtMillis: 1000 }));
  const a = rankFeedCandidates(posts, {}, { nowMs: 1000, seed: "visit-a" }).map((x) => x.id).join(",");
  const b = rankFeedCandidates(posts, {}, { nowMs: 1000, seed: "visit-b" }).map((x) => x.id).join(",");
  assert.notEqual(a, b);
});
