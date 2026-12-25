import { useEffect, useState, type FormEvent } from "react";
import { getFunctions, httpsCallable } from "firebase/functions";
import { ShieldCheck, UserCog } from "lucide-react";
import { auth } from "./firebase";
import { createAdminInvitation, loadAdministrators, type AdminDirectoryEntry, type AdminInvitationResult } from "./adminApi";

type Operation = "set_role" | "suspend" | "reactivate";
type Role = "super_admin" | "finance" | "kyc" | "moderation";

export default function AdminManagement() {
  const [targetUid, setTargetUid] = useState("");
  const [operation, setOperation] = useState<Operation>("set_role");
  const [role, setRole] = useState<Role>("moderation");
  const [reason, setReason] = useState("");
  const [busy, setBusy] = useState(false);
  const [feedback, setFeedback] = useState("");
  const [error, setError] = useState("");
  const [administrators, setAdministrators] = useState<AdminDirectoryEntry[]>([]);
  const [directoryError, setDirectoryError] = useState("");
  const [directoryBusy, setDirectoryBusy] = useState(true);
  const [inviteEmail, setInviteEmail] = useState("");
  const [inviteRole, setInviteRole] = useState<Role>("moderation");
  const [inviteReason, setInviteReason] = useState("");
  const [inviteBusy, setInviteBusy] = useState(false);
  const [inviteError, setInviteError] = useState("");
  const [invitation, setInvitation] = useState<AdminInvitationResult | null>(null);
  const [copyFeedback, setCopyFeedback] = useState("");

  const refreshDirectory = async () => {
    setDirectoryBusy(true);
    setDirectoryError("");
    try { setAdministrators(await loadAdministrators()); }
    catch (cause) { setDirectoryError(cause instanceof Error ? cause.message : "Unable to load administrator directory."); }
    finally { setDirectoryBusy(false); }
  };

  useEffect(() => { void refreshDirectory(); }, []);

  const createInvitation = async (event: FormEvent) => {
    event.preventDefault();
    setInviteBusy(true);
    setInviteError("");
    setInvitation(null);
    setCopyFeedback("");
    try {
      const result = await createAdminInvitation({ email: inviteEmail.trim(), role: inviteRole, reason: inviteReason.trim() });
      setInvitation(result);
      setInviteEmail("");
      setInviteReason("");
      await refreshDirectory();
    } catch (cause) {
      setInviteError(cause instanceof Error ? cause.message : "Unable to create administrator invitation.");
    } finally {
      setInviteBusy(false);
    }
  };

  const copyLink = async (value: string, label: string) => {
    try {
      await navigator.clipboard.writeText(value);
      setCopyFeedback(label + " copied.");
    } catch {
      setCopyFeedback("Copy was blocked by this browser. Select and copy the link manually.");
    }
  };

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (!auth) {
      setError("Firebase is not configured.");
      return;
    }
    setBusy(true);
    setFeedback("");
    setError("");
    try {
      const callable = httpsCallable<
        { targetUid: string; operation: Operation; role?: Role; reason: string },
        { success: boolean; targetUid: string; role: Role; status: string }
      >(getFunctions(auth.app, "asia-south1"), "adminUpdateAdminAccess");
      const payload: { targetUid: string; operation: Operation; role?: Role; reason: string } = {
        targetUid: targetUid.trim(),
        operation,
        reason: reason.trim()
      };
      if (operation === "set_role") payload.role = role;
      const response = await callable(payload);
      setFeedback("Access updated successfully. Role: " + response.data.role + " · Status: " + response.data.status);
      setTargetUid("");
      setReason("");
      await refreshDirectory();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Unable to update administrator access.");
    } finally {
      setBusy(false);
    }
  };

  return <section className="admin-management panel-card">
    <div className="panel-heading"><div><h3>Administrator access</h3><p>Assign or suspend access for an existing Firebase account.</p></div><ShieldCheck size={21} /></div>
    <div className="admin-management-warning">Only Super Admin can use this control. Every change is verified by Cloud Functions and recorded in the admin audit log. Super Admin suspension is blocked here to protect platform recovery.</div>
    <form className="admin-management-form" onSubmit={submit}>
      <label htmlFor="admin-target-uid">Existing Firebase user UID</label>
      <input id="admin-target-uid" value={targetUid} onChange={(event) => setTargetUid(event.target.value)} placeholder="Paste the exact Firebase Auth UID" required />
      <label htmlFor="admin-operation">Action</label>
      <select id="admin-operation" value={operation} onChange={(event) => setOperation(event.target.value as Operation)}>
        <option value="set_role">Assign / change role</option>
        <option value="suspend">Suspend admin access</option>
        <option value="reactivate">Reactivate suspended admin</option>
      </select>
      {operation === "set_role" && <>
        <label htmlFor="admin-role">Administrator role</label>
        <select id="admin-role" value={role} onChange={(event) => setRole(event.target.value as Role)}>
          <option value="finance">Finance</option>
          <option value="kyc">KYC</option>
          <option value="moderation">Moderation</option>
          <option value="super_admin">Super Admin</option>
        </select>
      </>}
      <label htmlFor="admin-reason">Reason (required, 10–500 characters)</label>
      <textarea id="admin-reason" value={reason} onChange={(event) => setReason(event.target.value)} minLength={10} maxLength={500} rows={3} placeholder="Record the business reason for this access change." required />
      {error && <p className="admin-feedback error" role="alert">{error}</p>}
      {feedback && <p className="admin-feedback success" role="status">{feedback}</p>}
      <button type="submit" disabled={busy}>{busy ? "Updating access…" : "Confirm administrator change"}</button>
    </form>
    <div className="admin-invitation-section">
      <div className="panel-heading"><div><h3>Invite a new administrator</h3><p>Create a restricted account and prepare its verification and password setup links.</p></div><UserCog size={19} /></div>
      <form className="admin-management-form" onSubmit={createInvitation}>
        <label htmlFor="invite-admin-email">New administrator email</label>
        <input id="invite-admin-email" type="email" value={inviteEmail} onChange={(event) => setInviteEmail(event.target.value)} placeholder="name@example.com" required />
        <label htmlFor="invite-admin-role">Assigned role</label>
        <select id="invite-admin-role" value={inviteRole} onChange={(event) => setInviteRole(event.target.value as Role)}>
          <option value="finance">Finance</option><option value="kyc">KYC</option><option value="moderation">Moderation</option><option value="super_admin">Super Admin</option>
        </select>
        <label htmlFor="invite-admin-reason">Invitation reason (10–500 characters)</label>
        <textarea id="invite-admin-reason" value={inviteReason} onChange={(event) => setInviteReason(event.target.value)} minLength={10} maxLength={500} rows={3} placeholder="Why this person needs administrator access." required />
        {inviteError && <p className="admin-feedback error" role="alert">{inviteError}</p>}
        <button type="submit" disabled={inviteBusy}>{inviteBusy ? "Creating invitation…" : "Create administrator invitation"}</button>
      </form>
      {invitation && <div className="admin-invitation-result">
        <b>Invitation created for {invitation.email}</b>
        <p>Send both links to the invitee using your approved communication channel. They must verify the email, set a password, sign in, then activate access from the dashboard sign-in screen.</p>
        <div><span>Email verification link</span><button type="button" onClick={() => void copyLink(invitation.verificationUrl, "Verification link")}>Copy verification link</button></div>
        <div><span>Password setup link</span><button type="button" onClick={() => void copyLink(invitation.passwordSetupUrl, "Password setup link")}>Copy password link</button></div>
        <small>Role: {invitation.role.replace("_", " ")} · Status: pending setup</small>
        {copyFeedback && <small role="status">{copyFeedback}</small>}
      </div>}
    </div>
    <div className="admin-directory-heading"><div><h4>Managed administrators</h4><p>Only accounts previously added to the admin directory appear here.</p></div><button type="button" onClick={() => void refreshDirectory()} disabled={directoryBusy}>Refresh</button></div>
    {directoryError && <p className="admin-feedback error" role="alert">{directoryError}</p>}
    {directoryBusy ? <p className="audit-empty">Loading administrator directory…</p> : administrators.length === 0
      ? <p className="audit-empty">No managed administrator records yet.</p>
      : <div className="audit-table-wrap"><table className="audit-table">
        <thead><tr><th>Email</th><th>UID</th><th>Role</th><th>Status</th></tr></thead>
        <tbody>{administrators.map((admin) => <tr key={admin.uid}>
          <td>{admin.email || "—"}</td><td>{admin.uid}</td><td>{admin.role || "—"}</td><td>{admin.status}</td>
        </tr>)}</tbody>
      </table></div>}
  </section>;
}
