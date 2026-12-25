import { useEffect, useMemo, useState } from "react";
import { Search, RefreshCw, ShieldCheck, Flag, UserRound, FileVideo, CheckCircle2, XCircle, Download } from "lucide-react";
import { loadSafetyReports, reviewSafetyReport, type AdminSafetyReport } from "./adminApi";

type StatusFilter = "all" | "open" | "resolved" | "dismissed";
function stamp(value: number | null) {
  return value ? new Date(value).toLocaleString("en-IN", { dateStyle: "medium", timeStyle: "short" }) : "—";
}
function shortUid(value: string) { return value ? value.length > 18 ? value.slice(0, 9) + "…" + value.slice(-5) : value : "—"; }\nfunction csvCell(value: unknown) { return '"' + String(value ?? "").replace(/"/g, '""') + '"'; }

export default function SafetyManagement() {
  const [reports, setReports] = useState<AdminSafetyReport[]>([]);
  const [query, setQuery] = useState("");
  const [status, setStatus] = useState<StatusFilter>("open");
  const [kind, setKind] = useState<"all" | "user" | "post">("all");
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState("");
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  async function refresh() {
    setLoading(true); setError("");
    try { const data = await loadSafetyReports(); setReports(data.reports); }
    catch (e) { setError(e instanceof Error ? e.message : "Unable to load safety reports."); }
    finally { setLoading(false); }
  }
  useEffect(() => { void refresh(); }, []);
  const openCount = reports.filter((r) => r.status === "open").length;
  const userCount = reports.filter((r) => r.type === "user").length;
  const postCount = reports.filter((r) => r.type === "post").length;
  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return reports.filter((r) => (status === "all" || r.status === status) &&
      (kind === "all" || r.type === kind) &&
      (!q || [r.id, r.reporterUid, r.targetUid, r.postId || "", r.reason, r.details, r.reviewNote, r.status].some((v) => v.toLowerCase().includes(q))));
  }, [reports, query, status, kind]);
  async function review(report: AdminSafetyReport, decision: "resolved" | "dismissed") {
    const note = window.prompt(decision === "resolved" ? "Resolution note (minimum 10 characters):" : "Reason for dismissing this report (minimum 10 characters):");
    if (note === null) return;
    if (note.trim().length < 10) { setError("Review note must contain at least 10 characters."); return; }
    setBusy(report.type + ":" + report.id); setError(""); setNotice("");
    try {
      await reviewSafetyReport({ type: report.type, reportId: report.id, status: decision, reviewNote: note.trim() });
      setNotice(decision === "resolved" ? "Safety report resolved." : "Safety report dismissed.");
      await refresh();
    } catch (e) { setError(e instanceof Error ? e.message : "Could not update this report."); }
    finally { setBusy(""); }
  }
  return <section className="safety-management panel-card">
    <div className="community-toolbar">
      <label className="feed-search"><Search size={16}/><input value={query} onChange={(e) => setQuery(e.target.value)} placeholder="Search report, user ID, post ID or reason"/></label>
      <div className="feed-toolbar-actions"><button className="secondary-button" onClick={() => { const header = ["Report ID","Type","Reporter UID","Target UID","Post ID","Reason","Details","Status","Created At","Review Note"]; const rows = filtered.map(r => [r.id,r.type,r.reporterUid,r.targetUid,r.postId || "",r.reason,r.details,r.status,stamp(r.createdAt),r.reviewNote]); const csv = "\\uFEFF" + [header,...rows].map(row => row.map(csvCell).join(",")).join("\\r\\n"); const url = URL.createObjectURL(new Blob([csv], { type: "text/csv;charset=utf-8;" })); const link = document.createElement("a"); link.href = url; link.download = "ppa-connect-safety-reports.csv"; document.body.appendChild(link); link.click(); link.remove(); URL.revokeObjectURL(url); }} disabled={filtered.length===0}><Download size={14}/> Export CSV</button><button className="secondary-button" onClick={() => void refresh()} disabled={loading}><RefreshCw size={14}/> Refresh</button></div>
    </div>
    <div className="community-stats">
      <div><ShieldCheck size={17}/><b>{reports.length}</b><span>Total reports loaded</span></div>
      <div><Flag size={17}/><b>{openCount}</b><span>Open reports</span></div>
      <div><UserRound size={17}/><b>{userCount}</b><span>Profile reports</span></div>
      <div><FileVideo size={17}/><b>{postCount}</b><span>Post / Reel reports</span></div>
    </div>
    <div className="safety-filters">
      <div className="community-tabs">
        {(["open","resolved","dismissed","all"] as StatusFilter[]).map((value) => <button key={value} className={status===value?"selected":""} onClick={() => setStatus(value)}>{value==="all"?"All statuses":value[0].toUpperCase()+value.slice(1)}<span>{value==="all"?reports.length:reports.filter(r=>r.status===value).length}</span></button>)}
      </div>
      <div className="community-tabs">
        {(["all","user","post"] as const).map((value) => <button key={value} className={kind===value?"selected":""} onClick={() => setKind(value)}>{value==="all"?"All report types":value==="user"?"Profiles":"Posts & Reels"}</button>)}
      </div>
    </div>
    {error && <div className="users-alert error">{error}</div>}
    {notice && <div className="users-alert success">{notice}</div>}
    {loading ? <div className="users-empty">Loading private safety reports…</div> : filtered.length===0 ? <div className="users-empty">No reports match these filters.</div> :
      <div className="safety-report-list">{filtered.map((report) => <article className="safety-report-card" key={report.type+":"+report.id}>
        <div className="safety-report-content">
          <div className="live-report-heading">
            <b>{report.type==="user"?<UserRound size={15}/>:<FileVideo size={15}/>} {report.type==="user"?"Profile report":"Post / Reel report"} · {report.reason}</b>
            <span className={"community-status "+report.status}>{report.status}</span>
          </div>
          {report.details && <p>{report.details}</p>}
          <div className="safety-report-meta">
            <span>Reporter <code>{shortUid(report.reporterUid)}</code></span>
            <span>Target <code>{shortUid(report.targetUid)}</code></span>
            {report.postId && <span>Post <code>{shortUid(report.postId)}</code></span>}
            <span>{stamp(report.createdAt)}</span>
          </div>
          {report.reviewNote && <small className="feed-hidden-reason">Review note: {report.reviewNote}</small>}
          <small className="safety-report-id">Report ID: {shortUid(report.id)}</small>
        </div>
        {report.status==="open" && <div className="live-report-actions">
          <button className="user-action positive" disabled={busy===report.type+":"+report.id} onClick={() => void review(report,"resolved")}><CheckCircle2 size={14}/> Resolve</button>
          <button className="user-action danger" disabled={busy===report.type+":"+report.id} onClick={() => void review(report,"dismissed")}><XCircle size={14}/> Dismiss</button>
        </div>}
      </article>)}</div>}
    <p className="users-footnote">Profile and post/reel reports are loaded from the app's userReports and postReports collections. Only Super Admin and Moderation roles can access this queue. Reviewing a report records the decision and note; it does not automatically suspend users, delete content, or reveal private media.</p>
  </section>;
}
