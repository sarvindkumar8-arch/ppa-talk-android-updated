"use strict";

const MAX_TITLE_LENGTH = 80;
const MAX_BODY_LENGTH = 500;

function validateAdminAnnouncement(input) {
  const title = typeof input?.title === "string" ? input.title.trim() : "";
  const body = typeof input?.body === "string" ? input.body.trim() : "";
  const requestId = typeof input?.requestId === "string" ? input.requestId.trim() : "";
  if (title.length < 3 || title.length > MAX_TITLE_LENGTH) {
    return { ok: false, error: "Title must be between 3 and 80 characters." };
  }
  if (body.length < 5 || body.length > MAX_BODY_LENGTH) {
    return { ok: false, error: "Message must be between 5 and 500 characters." };
  }
  if (!/^[A-Za-z0-9_-]{20,80}$/.test(requestId)) {
    return { ok: false, error: "A valid announcement request ID is required." };
  }
  return { ok: true, value: { title, body, requestId } };
}

function isAnnouncementAdmin(claims) {
  return claims?.admin === true && claims?.adminRole === "super_admin";
}

module.exports = { validateAdminAnnouncement, isAnnouncementAdmin, MAX_TITLE_LENGTH, MAX_BODY_LENGTH };
