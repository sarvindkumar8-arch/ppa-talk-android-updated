import { useEffect, useMemo, useState } from "react";
import { Download, RefreshCw, ScrollText, Search } from "lucide-react";
import { loadAdminAuditLogs, type AdminAuditEntry } from "./adminApi";

type OutcomeFilter = "all" | "success" | "failure" | "other";

export default function AdminAuditLogs() {
  const [entries, setEntries] = useState<AdminAuditEntry[]>([]);
  const [busy, setBusy] = useState(true);
  const [error, setError] = useState("");
  const [query, setQuery] = useState("");
  const [outcome, setOutcome] = useState<OutcomeFilter>("all");

  const refresh = async () => {
    setBusy(true);
    setError("");
    try { setEntries(await loadAdminAuditLogs()); }
    catch (cause) { setError(cause instanceof Error ? cause.message : "Unable to load audit history."); }
    finally { setBusy(false); }
  };

  useEffect(() => { void refresh(); }, []);

  const date = (value: number | null) => value == null ? "—" :
    new Intl.DateTimeFormat("en-IN", { dateStyle: "medium", timeStyle: "short" }).format(new Date(value));

  const filtered = useMemo(() => {
    const term = query.trim().toLowerCase();
    return entries.filter((entry) => {
      const normalizedOutcome = entry.outcome?.trim().toLowerCase() || "";\n      const matchesOutcome = outcome === "all" ||\n        (outcome === "other" ? !["success", "failure"].includes(normalizedOutcome) : normalizedOutcome === outcome);
      const haystack = [entry.actorEmail, entry.actorUid, entry.actorRole, entry.action, entry.target,
        entry.targetEmail, entry.targetRole, entry.reason, entry.outcome].filter(Boolean).join(" ").toLowerCase();
      return matchesOutcome && (!term || haystack.includes(term));
    });
  }, [entries, query, outcome]);

  const exportCsv = () => {
    const columns = ["Time", "Actor email", "Actor UID", "Actor role", "Action", "Target", "Target email", "Target role", "Reason", "Outcome"];
    const rows = filtered.map((entry) => [date(entry.createdAt), entry.actorEmail || "", entry.actorUid,
      entry.actorRole, entry.action, entry.target, entry.targetEmail || "", entry.targetRole || "", entry.reason, entry.outcome]);
    const csvCell = (value: string) => {\n      const raw = String(value ?? "");\n      // Prevent spreadsheet formula injection from user-controlled audit text.\n      const safe = /^[\\s]*[=+\\-@]/.test(raw) ? "'" + raw : raw;\n      return '"' + safe.replace(/"/g, '""') + '"';\n    };
    const csv = [columns, ...rows].map((row) => row.map(csvCell).join(",")).join("\r\n");
    const url = URL.createObjectURL(new Blob(["\uFEFF" + csv], { type: "text/csv;charset=utf-8" }));
    const link = document.createElement("a");
    link.href = url;
    link.download = "ppa-connect-admin-audit.csv";
    link.click();
    URL.revokeObjectURL(url);
  };

  return <section className="audit-panel panel-card">
    <div className="panel-heading">
      <div><h3>Administrator audit history</h3><p>Latest 50 records · read-only · Super Admin only</p></div>
      <div className="audit-actions">
        <button className="audit-refresh" onClick={() => void refresh()} disabled={busy} aria-label="Refresh audit history"><RefreshCw size={15} /></button>
        <button className="audit-export" onClick={exportCsv} disabled={busy || filtered.length === 0}><Download size={15} /> Export CSV</button>
      </div>
    </div>
    <div className="audit-filters">
      <label className="audit-search"><Search size={16} /><input value={query} onChange={(event) => setQuery(event.target.value)} placeholder="Search actor, action, target or reason" aria-label="Search audit records" /></label>
      <select value={outcome} onChange={(event) => setOutcome(event.target.value as OutcomeFilter)} aria-label="Filter by result">
        <option value="all">All results</option><option value="success">Success</option><option value="failure">Failure</option><option value="other">Other statuses</option>
      </select>
      <span>{filtered.length} of {entries.length} records</span>
    </div>
    {error && <p className="admin-feedback error" role="alert">{error}</p>}
    {busy ? <p className="audit-empty">Loading audit records…</p> : filtered.length === 0
      ? <p className="audit-empty"><ScrollText size={18} /> {entries.length ? "No records match these filters." : "No audit records found."}</p>
      : <div className="audit-table-wrap"><table className="audit-table">
        <thead><tr><th>Time</th><th>Actor</th><th>Action</th><th>Target</th><th>Reason</th><th>Result</th></tr></thead>
        <tbody>{filtered.map((entry) => <tr key={entry.id}>
          <td>{date(entry.createdAt)}</td><td>{entry.actorEmail || entry.actorUid}<small>{entry.actorRole}</small></td>
          <td>{entry.action}</td><td>{entry.targetEmail || entry.target}<small>{entry.targetRole || ""}</small></td>
          <td>{entry.reason || "—"}</td><td><span className={entry.outcome === "success" ? "audit-success" : "audit-failure"}>{entry.outcome || "—"}</span></td>
        </tr>)}</tbody>
      </table></div>}
  </section>;
}
