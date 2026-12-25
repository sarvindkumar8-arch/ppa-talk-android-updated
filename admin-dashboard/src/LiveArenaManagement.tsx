import { useEffect, useMemo, useState } from "react";
import { Search, RefreshCw, Radio, Users, ShieldAlert, Swords, MessageSquareWarning, CheckCircle2, XCircle, Download } from "lucide-react";
import { loadLiveArenaOperations, reviewLiveArenaReport, type AdminLiveArenaData, type AdminLiveArenaReport } from "./adminApi";

type View = "rooms" | "reports";
function stamp(value: number | null) {
  return value ? new Date(value).toLocaleString("en-IN", { dateStyle: "medium", timeStyle: "short" }) : "—";
}
function shortUid(value: string) { return value ? value.length > 18 ? value.slice(0, 9) + "…" + value.slice(-5) : value : "—"; }
function csvCell(value: unknown) { const text = value == null ? "" : String(value); return '"' + text.replace(/"/g, '""') + '"'; }
function downloadCsv(filename: string, rows: unknown[][]) { const csv = "\uFEFF" + rows.map((row) => row.map(csvCell).join(",")).join("\r\n"); const url = URL.createObjectURL(new Blob([csv], { type: "text/csv;charset=utf-8" })); const anchor = document.createElement("a"); anchor.href = url; anchor.download = filename; anchor.click(); URL.revokeObjectURL(url); }

export default function LiveArenaManagement() {
  const [data, setData] = useState<AdminLiveArenaData>({ rooms: [], reports: [] });
  const [view, setView] = useState<View>("rooms");
  const [query, setQuery] = useState("");
  const [filter, setFilter] = useState("all");
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState("");
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  async function refresh() {
    setLoading(true); setError("");
    try { setData(await loadLiveArenaOperations()); }
    catch (e) { setError(e instanceof Error ? e.message : "Unable to load Live Arena operations."); }
    finally { setLoading(false); }
  }
  useEffect(() => { void refresh(); }, []);
  const openReports = data.reports.filter((r) => r.status === "open");
  const filteredRooms = useMemo(() => {
    const q = query.trim().toLowerCase();
    return data.rooms.filter((r) => (filter === "all" || (filter === "battle" ? r.isBattleRoom : r.visibility.toLowerCase() === filter)) && (!q || [r.hostName, r.liveId, r.hostUid, r.roomId, r.title, r.battleId].some((v) => v.toLowerCase().includes(q))));
  }, [data.rooms, query, filter]);
  const filteredReports = useMemo(() => {
    const q = query.trim().toLowerCase();
    return data.reports.filter((r) => (filter === "all" || r.status.toLowerCase() === filter) && (!q || [r.id, r.roomId, r.reporterUid, r.targetUid, r.reason, r.details, r.status].some((v) => v.toLowerCase().includes(q))));
  }, [data.reports, query, filter]);
  async function review(report: AdminLiveArenaReport, status: "resolved" | "dismissed") {
    const note = window.prompt(status === "resolved" ? "Resolution note (minimum 10 characters):" : "Reason for dismissing this report (minimum 10 characters):");
    if (note === null) return;
    if (note.trim().length < 10) { setError("Please enter a review note with at least 10 characters."); return; }
    setBusy(report.id); setError(""); setNotice("");
    try {
      await reviewLiveArenaReport({ reportId: report.id, status, reviewNote: note.trim() });
      setNotice(status === "resolved" ? "Live Arena report resolved." : "Live Arena report dismissed.");
      await refresh();
    } catch (e) { setError(e instanceof Error ? e.message : "Report review failed."); }
    finally { setBusy(""); }
  }
  const filtered = view === "rooms" ? filteredRooms : filteredReports;
  const exportRows = () => {
    const headers = view === "rooms" ? ["Room ID","Title","Host","Live ID","Host UID","Visibility","Entry Coins","Viewers","Accepted Guests","Moderated Members","Battle Room","Battle Mode","Battle ID","Started At"] : ["Report ID","Room ID","Reporter UID","Target UID","Reason","Details","Reported Chat","Status","Created At","Review Note"];
    const rows = view === "rooms" ? filteredRooms.map((r) => [r.roomId,r.title,r.hostName,r.liveId,r.hostUid,r.visibility,r.entryCoins,r.viewerCount,r.acceptedGuests,r.moderatedMembers,r.isBattleRoom,r.battleMode,r.battleId,r.liveStartedAt ? new Date(r.liveStartedAt).toISOString() : ""]) : filteredReports.map((r) => [r.id,r.roomId,r.reporterUid,r.targetUid,r.reason,r.details,r.messageText,r.status,r.createdAt ? new Date(r.createdAt).toISOString() : "",r.reviewNote]);
    downloadCsv("ppa-connect-live-"+view+"-"+new Date().toISOString().slice(0,10)+".csv", [headers,...rows]);
  };
  return <section className="live-arena-management panel-card">
    <div className="community-toolbar">
      <label className="feed-search"><Search size={16}/><input value={query} onChange={(e) => setQuery(e.target.value)} placeholder="Search Live ID, creator, room or report"/></label>
      <select className="community-filter" aria-label={view === "rooms" ? "Filter Live rooms" : "Filter report status"} value={filter} onChange={(e) => setFilter(e.target.value)}>{(view === "rooms" ? [["all","All rooms"],["public","Public"],["private","Private"],["battle","Battle rooms"]] : [["all","All reports"],["open","Open"],["resolved","Resolved"],["dismissed","Dismissed"]]).map(([value,label]) => <option key={value} value={value}>{label}</option>)}</select>
      <button className="secondary-button" onClick={exportRows} disabled={loading || filtered.length === 0}><Download size={14}/> Export CSV</button>
      <button className="secondary-button" onClick={() => void refresh()} disabled={loading}><RefreshCw size={14}/> Refresh</button>
    </div>
    <div className="community-stats">
      <div><Radio size={17}/><b>{data.rooms.length}</b><span>Active Live rooms</span></div>
      <div><Users size={17}/><b>{data.rooms.reduce((sum, r) => sum + r.viewerCount, 0)}</b><span>Viewers currently reported</span></div>
      <div><ShieldAlert size={17}/><b>{openReports.length}</b><span>Open safety reports</span></div>
      <div><Swords size={17}/><b>{data.rooms.filter((r) => r.isBattleRoom).length}</b><span>Battle / debate rooms</span></div>
    </div>
    <div className="community-tabs">
      <button className={view === "rooms" ? "selected" : ""} onClick={() => { setView("rooms"); setFilter("all"); }}>Live rooms <span>{data.rooms.length}</span></button>
      <button className={view === "reports" ? "selected" : ""} onClick={() => { setView("reports"); setFilter("all"); }}>Safety reports <span>{data.reports.length}</span></button>
    </div>
    {error && <div className="users-alert error">{error}</div>}
    {notice && <div className="users-alert success">{notice}</div>}
    {loading ? <div className="users-empty">Loading secure Live Arena records…</div> :
      view === "rooms" ? filteredRooms.length === 0 ? <div className="users-empty">No active Live rooms found.</div> :
        <div className="live-room-grid">{filteredRooms.map((room) => <article className="live-room-card" key={room.roomId}>
          <div className="live-room-top"><span className="live-room-indicator"><i/> LIVE</span><span>{room.visibility}{room.entryCoins > 0 ? " · "+room.entryCoins+" coins" : " · Free"}</span></div>
          <h3>{room.title}</h3><b>{room.hostName}</b><div className="live-room-id">{room.liveId || "Live ID unavailable"} · {shortUid(room.hostUid)}</div>
          <div className="live-room-metrics"><span><Users size={13}/>{room.viewerCount} viewers</span><span><Users size={13}/>{room.acceptedGuests} guests</span><span><ShieldAlert size={13}/>{room.moderatedMembers} moderation records</span></div>
          {room.isBattleRoom && <div className="live-room-battle"><Swords size={13}/>{room.battleMode} room · {shortUid(room.battleId)}</div>}
          <div className="live-room-time">Started {stamp(room.liveStartedAt)}</div>
        </article>)}</div> :
        filteredReports.length === 0 ? <div className="users-empty">No Live Arena reports found.</div> :
        <div className="live-report-list">{filteredReports.map((report) => <article className="live-report-card" key={report.id}>
          <div className="live-report-main"><div className="live-report-heading"><b><MessageSquareWarning size={15}/>{report.reason}</b><span className={"community-status "+report.status}>{report.status}</span></div>
            <p>{report.details || "No additional details provided."}</p>
            {report.messageText && <blockquote>Reported chat: “{report.messageText}”</blockquote>}
            <div className="feed-post-meta"><span>Room {shortUid(report.roomId)}</span><span>Reporter {shortUid(report.reporterUid)}</span><span>Target {shortUid(report.targetUid)}</span><span>{stamp(report.createdAt)}</span></div>
            {report.reviewNote && <small className="feed-hidden-reason">Review note: {report.reviewNote}</small>}
          </div>
          {report.status === "open" && <div className="live-report-actions"><button className="user-action positive" disabled={busy===report.id} onClick={() => void review(report,"resolved")}><CheckCircle2 size={14}/> Resolve</button><button className="user-action danger" disabled={busy===report.id} onClick={() => void review(report,"dismissed")}><XCircle size={14}/> Dismiss</button></div>}
        </article>)}</div>}
    <p className="users-footnote">Showing {filtered.length} filtered records. Export includes only the currently filtered {view === "rooms" ? "rooms" : "reports"}. This module shows active room metadata and Live Arena safety reports. Reviewing a report records the administrator, decision and note. It does not end a Live, block a viewer, or expose private chat history or media.</p>
  </section>;
}
