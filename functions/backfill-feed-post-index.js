"use strict";
// One-time feedPostIndex backfill. Dry-run by default; pass --apply to write.
// Uses Application Default Credentials in an authenticated Firebase/GCP shell.
const { initializeApp, applicationDefault, getApps } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const { buildFeedPostIndex } = require("./feed-post-index");
if (getApps().length === 0) initializeApp({ credential: applicationDefault() });
const db = getFirestore();
const APPLY = process.argv.includes("--apply");
const PAGE_SIZE = 400;

async function main() {
  let cursor = null, scanned = 0, indexed = 0, skipped = 0;
  for (;;) {
    let query = db.collection("posts").orderBy("__name__").limit(PAGE_SIZE);
    if (cursor) query = query.startAfter(cursor);
    const page = await query.get();
    if (page.empty) break;
    const batch = db.batch();
    let writes = 0;
    for (const doc of page.docs) {
      scanned++;
      const item = buildFeedPostIndex(doc.id, doc.data(), doc.createTime, doc.updateTime);
      if (!item) { skipped++; continue; }
      if (APPLY) {
        batch.set(db.collection("feedPostIndex").doc(doc.id), {
          ...item, indexedAt: new Date()
        }, { merge: false });
      }
      indexed++;
      writes++;
    }
    if (APPLY && writes) await batch.commit();
    cursor = page.docs[page.docs.length - 1];
    console.info(JSON.stringify({ mode: APPLY ? "apply" : "dry-run", scanned, indexed, skipped, lastDocument: cursor.id }));
    if (page.size < PAGE_SIZE) break;
  }
  console.info("Feed post index backfill finished", { mode: APPLY ? "apply" : "dry-run", scanned, indexed, skipped });
}
main().catch((error) => { console.error("Feed post index backfill failed", error); process.exitCode = 1; });
