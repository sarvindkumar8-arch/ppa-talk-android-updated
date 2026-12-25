import { useState, type FormEvent } from "react";
import { getFunctions, httpsCallable } from "firebase/functions";
import { ShieldCheck, UserCog } from "lucide-react";
import { auth } from "./firebase";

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
    <div className="admin-management-foot"><UserCog size={15} /> This currently manages existing Firebase accounts. New-account invitations require an approved email delivery workflow.</div>
  </section>;
}
