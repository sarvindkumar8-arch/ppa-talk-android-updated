"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const { buildNextStoryCursor } = require("./story-page");

function doc(id, expiresAtMs) {
  return { id, get: (field) => field === "expiresAtMs" ? expiresAtMs : undefined };
}

test("continues after the last Story returned when another visible Story exists", () => {
  const visible = [
    { indexDoc: doc("a", 900) },
    { indexDoc: doc("b", 800) },
    { indexDoc: doc("c", 700) }
  ];
  assert.deepEqual(buildNextStoryCursor({
    visible, pageSize: 2, indexDocs: visible.map(x => x.indexDoc), scanLimit: 10
  }), { expiresAtMs: 800, storyId: "b" });
});

test("continues after the last scanned index when a full scan contains too few visible Stories", () => {
  const indexDocs = [doc("a", 900), doc("b", 800), doc("c", 700)];
  assert.deepEqual(buildNextStoryCursor({
    visible: [{ indexDoc: indexDocs[0] }],
    pageSize: 2, indexDocs, scanLimit: 3
  }), { expiresAtMs: 700, storyId: "c" });
});

test("returns no cursor when the index scan is not full and the visible page is exhausted", () => {
  assert.equal(buildNextStoryCursor({
    visible: [{ indexDoc: doc("a", 900) }],
    pageSize: 2, indexDocs: [doc("a", 900)], scanLimit: 3
  }), null);
});

test("returns no cursor for an empty visible page after a short scan", () => {
  assert.equal(buildNextStoryCursor({
    visible: [], pageSize: 2, indexDocs: [doc("a", 900)], scanLimit: 3
  }), null);
});

test("rejects invalid pagination state", () => {
  assert.throws(() => buildNextStoryCursor({
    visible: [], pageSize: 0, indexDocs: [], scanLimit: 5
  }), TypeError);
});
