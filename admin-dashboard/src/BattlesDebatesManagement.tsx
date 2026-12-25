import { useEffect, useMemo, useState } from "react";
import { Search, RefreshCw, Swords, MessageSquare, Trophy, Radio } from "lucide-react";
import { loadLiveArenaBattles, type AdminBattleRecord } from "./adminApi";

type Filter = "all" | "battle" | "debate" | "live" | "pending" | "ended";
function stamp(value: number | null) {
  return value ? new Date(value).toLocaleString("en-IN", { dateStyle: "medium", timeStyle: "short" }) : "—";
}
function shortUid(value: string) { return value ? value.length > 18 ? value.slice(0, 9) + "…" + value.slice(-5) : value : "—"; }

export default function BattlesDebatesManagement() {
  const [items, setItems] = useState<AdminBattleRecord[]>([]);
  const [filter, setFilter] = useState<Filter>("all");
  const [query, setQuery] = useState("");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  async function refresh() {
    setLoading(true); setError("");
    try { setItems(await loadLiveArenaBattles()); }
    catch (e) { setError(e instanceof Error ? e.message : "Unable to load Battles & Debates."); }
    finally { setLoading(false); }
  }
  useEffect(() => { void refresh(); }, []);
  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return items.filter((item) => {
      const matchesFilter = filter === "all" || item.mode === filter ||
        (filter === "live" && item.status === "live") ||
        (filter === "pending" && item.status === "pending") ||
        (filter === "ended" && item.status === "ended");
      const matchesQuery = !q || [item.id, item.topic, item.hostAName, item.hostBName,
        item.hostALiveId, item.hostBLiveId, item.hostAUid, item.hostBUid, item.status].some((v) => v.toLowerCase().includes(q));
      return matchesFilter && matchesQuery;
    });
  }, [items, filter, query]);
  const live = items.filter((x) => x.status === "live").length;
  const pending = items.filter((x) => x.status === "pending").length;
  const debates = items.filter((x) => x.mode === "debate").length;
  return <section className="battles-management panel-card">
    <div className="community-toolbar">
      <label className="feed-search"><Search size={16}/><input value={query} onChange={(e) => setQuery(e.target.value)} placeholder="Search topic, creator, Live ID or session"/></label>
      <button className="secondary-button" onClick={() => void refresh()} disabled={loading}><RefreshCw size={14}/> Refresh</button>
    </div>
    <div className="community-stats">
      <div><Swords size={17}/><b>{items.length}</b><span>Recent sessions</span></div>
      <div><Radio size={17}/><b>{live}</b><span>Live now</span></div>
      <div><MessageSquare size={17}/><b>{debates}</b><span>Debate sessions</span></div>
      <div><Trophy size={17}/><b>{pending}</b><span>Pending invitations</span></div>
    </div>
    <div className="community-tabs">
      {(["all","battle","debate","live","pending","ended"] as Filter[]).map((value) =>
        <button key={value} className={filter === value ? "selected" : ""} onClick={() => setFilter(value)}>
          {value === "all" ? "All sessions" : value === "live" ? "Live now" : value === "pending" ? "Pending" : value === "ended" ? "Ended" : value === "battle" ? "Battles" : "Debates"}
        </button>)}
    </div>
    {error && <div className="users-alert error">{error}</div>}
    {loading ? <div className="users-empty">Loading secure battle and debate records…</div> :
      filtered.length === 0 ? <div className="users-empty">No matching battle or debate sessions found.</div> :
      <div className="battle-record-list">{filtered.map((item) => <article className="battle-record-card" key={item.id}>
        <div className="battle-record-head">
          <span className={"battle-mode-tag " + item.mode}>{item.mode === "debate" ? <MessageSquare size={13}/> : <Swords size={13}/>} {item.mode}</span>
          <span className={"community-status " + item.status}>{item.status}</span>
        </div>
        <h3>{item.topic || "Untitled session"}</h3>
        <div className="battle-contestants">
          <div><b>{item.hostAName}</b><small>{item.hostALiveId || shortUid(item.hostAUid)}</small></div>
          <strong>{item.scoreA} <i>:</i> {item.scoreB}</strong>
          <div><b>{item.hostBName}</b><small>{item.hostBLiveId || shortUid(item.hostBUid)}</small></div>
        </div>
        <div className="battle-record-meta">
          <span>Created {stamp(item.createdAt)}</span>
          {item.startedAt && <span>Started {stamp(item.startedAt)}</span>}
          {item.endedAt && <span>Ended {stamp(item.endedAt)}</span>}
          {item.mode === "debate" && <span>Turn #{item.turnNumber}</span>}
          {item.roomStatus && <span>Room: {item.roomStatus}</span>}
          {item.winnerUid && <span>Winner: {item.winnerUid === item.hostAUid ? item.hostAName : item.winnerUid === item.hostBUid ? item.hostBName : shortUid(item.winnerUid)}</span>}
        </div>
        <small className="battle-session-id">Session {item.id} · Room {item.roomId || "not started"} · Host IDs {shortUid(item.hostAUid)} / {shortUid(item.hostBUid)}</small>
      </article>)}</div>}
    <p className="users-footnote">This is a read-only operations view of the latest 100 records. It does not end sessions, change scores, alter turns or expose private chat and wallet data.</p>
  </section>;
}
