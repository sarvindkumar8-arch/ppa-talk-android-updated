import { useEffect, useState } from "react";
import { RefreshCw, ScrollText } from "lucide-react";
import { loadAdminAuditLogs, type AdminAuditEntry } from "./adminApi";

export default function AdminAuditLogs() {
  const [entries, setEntries] = useState<AdminAuditEntry[]>([]);
  const [busy, setBusy] = useState(true);
  const [error, setError] = useState("");

  const refresh = async () => {
    setBusy(true);
    setError("");
    try {
      setEntries(await loadAdminAuditLogs());
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Unable to load audit history.");
    } finally {
      setBusy(false);
    }
  };

  useEffect(() => { void refresh(); }, []);

  const date = (value: number | null) => value == null
    ? "—"
    : new Intl.DateTimeFormat("en-IN", { dateStyle: "medium", timeStyle: "short" }).format(new Date(value));

  return <section className="audit-panel panel-card">
    <div className="panel-heading">
      <div><h3>Administrator audit history</h3><p>Latest 50 records · read-only · Super Admin only</p></div>
      <button className="audit-refresh" onClick={() => void refresh()} disabled={busy} aria-label="Refresh audit history"><RefreshCw size={15} /></button>
    </div>
    {error && <p className="admin-feedback error" role="alert">{error}</p>}
    {busy ? <p className="audit-empty">Loading audit records…</p> : entries.length === 0
      ? <p className="audit-empty"><ScrollText size={18} /> No audit records found.</p>
      : <div className="audit-table-wrap"><table className="audit-table">
        <thead><tr><th>Time</th><th>Actor</th><th>Action</th><th>Target</th><th>Reason</th><th>Result</th></tr></thead>
        <tbody>{entries.map((entry) => <tr key={entry.id}>
          <td>{date(entry.createdAt)}</td>
          <td>{entry.actorEmail || entry.actorUid}<small>{entry.actorRole}</small></td>
          <td>{entry.action}</td>
          <td>{entry.targetEmail || entry.target}<small>{entry.targetRole || ""}</small></td>
          <td>{entry.reason || "—"}</td>
          <td><span className={entry.outcome === "success" ? "audit-success" : "audit-failure"}>{entry.outcome || "—"}</span></td>
        </tr>)}</tbody>
      </table></div>}
  </section>;
}
