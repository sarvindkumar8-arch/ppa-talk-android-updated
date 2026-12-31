import { useEffect, useState, type FormEvent } from "react";
import { getFunctions, httpsCallable } from "firebase/functions";
import { ShieldCheck, UserCog } from "lucide-react";
import { auth } from "./firebase";
import { createAdminInvitation, sendAdminInvitationSetupEmail, loadAdministrators, type AdminDirectoryEntry, type AdminInvitationResult } from "./adminApi";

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
  const [inviteEmailBusy, setInviteEmailBusy] = useState(false);
  const [inviteEmailStatus, setInviteEmailStatus] = useState("");
  const [inviteError, setInviteError] = useState("");
  const [invitation, setInvitation] = useState<AdminInvitationResult | null>(null);
  const [directoryQuery, setDirectoryQuery] = useState("");
  const [directoryRole, setDirectoryRole] = useState("all");
  const [directoryStatus, setDirectoryStatus] = useState("all");

  const filteredAdministrators = administrators.filter((admin) => {
    const query = directoryQuery.trim().toLowerCase();
    const matchesQuery = !query || [admin.email, admin.uid, admin.role, admin.status]
      .some((value) => (value || "").toLowerCase().includes(query));
    return matchesQuery &&
      (directoryRole === "all" || admin.role === directoryRole) &&
      (directoryStatus === "all" || admin.status === directoryStatus);
  });

  const exportAdministrators = () => {
    const quote = (value: string | null | undefined) => {
      const raw = String(value ?? "");
      // Prevent spreadsheet formula injection from administrator directory data.
      const safe = /^\\s*[=+\\-@]/.test(raw) ? "'" + raw : raw;
      return '"' + safe.replace(/"/g, '""') + '"';
    };
    const rows = [
      ["Email", "UID", "Role", "Status", "Updated at"],
      ...filteredAdministrators.map((admin) => [
        admin.email || "", admin.uid, admin.role || "", admin.status,
        admin.updatedAt ? new Date(admin.updatedAt).toISOString() : ""
      ])
    ];
    const csv = rows.map((row) => row.map((value) => quote(String(value))).join(",")).join("\\r\\n");
    const url = URL.createObjectURL(new Blob(["\\uFEFF" + csv], { type: "text/csv;charset=utf-8" }));
    const link = document.createElement("a");
    link.href = url;
    link.download = "ppa-connect-administrators.csv";
    link.click();
    URL.revokeObjectURL(url);
  };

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
    setInviteEmailStatus("");
    setInvitation(null);
    try {
      const result = await createAdminInvitation({ email: inviteEmail.trim(), role: inviteRole, reason: inviteReason.trim() });
      setInvitation(result);
      setInviteEmail("");
      setInviteReason("");
      await refreshDirectory();
      await sendSetupEmail(result.email);
    } catch (cause) {
      setInviteError(cause instanceof Error ? cause.message : "Unable to create administrator invitation.");
    } finally {
      setInviteBusy(false);
    }
  };

  const sendSetupEmail = async (email: string) => {
    setInviteEmailBusy(true);
    setInviteEmailStatus("");
    try {
      await sendAdminInvitationSetupEmail(email);
      setInviteEmailStatus("Password setup email sent by Firebase Authentication to " + email + ".");
    } catch (cause) {
      setInviteEmailStatus("The admin account was created, but Firebase could not send the setup email. Retry below. " +
        (cause instanceof Error ? cause.message : ""));
    } finally {
      setInviteEmailBusy(false);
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
        <p>Firebase Authentication sends the password setup email. After setting a password, the invitee signs in, requests a verification email from the access screen, verifies the address, then activates the invitation.</p>
        <div><span>Password setup email</span><button type="button" onClick={() => void sendSetupEmail(invitation.email)} disabled={inviteEmailBusy}>{inviteEmailBusy ? "Sending…" : "Send / resend setup email"}</button></div>
        {inviteEmailStatus && <small role="status">{inviteEmailStatus}</small>}
        <small>Role: {invitation.role.replace("_", " ")} · Status: pending setup</small>
      </div>}
    </div>
    <div className="admin-directory-heading"><div><h4>Managed administrators</h4><p>Only accounts previously added to the admin directory appear here.</p></div><button type="button" onClick={() => void refreshDirectory()} disabled={directoryBusy}>Refresh</button></div>
    {directoryError && <p className="admin-feedback error" role="alert">{directoryError}</p>}
    {directoryBusy ? <p className="audit-empty">Loading administrator directory…</p> : administrators.length === 0
      ? <p className="audit-empty">No managed administrator records yet.</p>
      : <>
        <div className="admin-directory-controls">
          <input aria-label="Search administrators" value={directoryQuery} onChange={(event) => setDirectoryQuery(event.target.value)} placeholder="Search email, UID, role or status" />
          <select aria-label="Filter administrators by role" value={directoryRole} onChange={(event) => setDirectoryRole(event.target.value)}>
            <option value="all">All roles</option><option value="super_admin">Super Admin</option><option value="finance">Finance</option><option value="kyc">KYC</option><option value="moderation">Moderation</option>
          </select>
          <select aria-label="Filter administrators by status" value={directoryStatus} onChange={(event) => setDirectoryStatus(event.target.value)}>
            <option value="all">All statuses</option>
            {[...new Set(administrators.map((admin) => admin.status))].map((status) => <option key={status} value={status}>{status}</option>)}
          </select>
          <button type="button" onClick={exportAdministrators} disabled={filteredAdministrators.length === 0}>Export CSV</button>
          <span>{filteredAdministrators.length} of {administrators.length} administrators</span>
        </div>
        {filteredAdministrators.length === 0 ? <p className="audit-empty">No administrators match these filters.</p> :
          <div className="audit-table-wrap"><table className="audit-table">
            <thead><tr><th>Email</th><th>UID</th><th>Role</th><th>Status</th></tr></thead>
            <tbody>{filteredAdministrators.map((admin) => <tr key={admin.uid}>
              <td>{admin.email || "—"}</td><td>{admin.uid}</td><td>{admin.role || "—"}</td><td>{admin.status}</td>
            </tr>)}</tbody>
          </table></div>}
      </>}
  </section>;
}
