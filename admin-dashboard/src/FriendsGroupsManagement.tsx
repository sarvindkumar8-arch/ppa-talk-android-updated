import { useEffect, useMemo, useState } from "react";
import { Search, RefreshCw, Users, UserRound, UsersRound, Mail, Download } from "lucide-react";
import { loadFriendsAndGroups, type FriendsGroupsData } from "./adminApi";

type View = "friends" | "requests" | "groups" | "invitations";
function stamp(value: number | null) {
  return value ? new Date(value).toLocaleDateString("en-IN", { day: "2-digit", month: "short", year: "numeric" }) : "—";
}
function shortUid(value: string) { return value ? value.length > 18 ? value.slice(0, 9) + "…" + value.slice(-5) : value : "—"; }
function csvCell(value: unknown) { const text = value == null ? "" : String(value); return '"' + text.replace(/"/g, '""') + '"'; }
function downloadCsv(filename: string, rows: unknown[][]) {
  const csv = "\uFEFF" + rows.map((row) => row.map(csvCell).join(",")).join("\r\n");
  const url = URL.createObjectURL(new Blob([csv], { type: "text/csv;charset=utf-8" }));
  const anchor = document.createElement("a"); anchor.href = url; anchor.download = filename; anchor.click(); URL.revokeObjectURL(url);
}

export default function FriendsGroupsManagement() {
  const [data, setData] = useState<FriendsGroupsData>({ requests: [], groups: [], invitations: [], friendEdges: [] });
  const [view, setView] = useState<View>("friends");
  const [query, setQuery] = useState("");
  const [statusFilter, setStatusFilter] = useState("all");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  async function refresh() {
    setLoading(true); setError("");
    try { setData(await loadFriendsAndGroups()); }
    catch (e) { setError(e instanceof Error ? e.message : "Unable to load community connections."); }
    finally { setLoading(false); }
  }
  useEffect(() => { void refresh(); }, []);
  const pendingRequests = data.requests.filter((r) => r.status === "pending");
  const pendingInvitations = data.invitations.filter((r) => r.status === "pending");
  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (view === "friends") return data.friendEdges.filter((r) => !q || [r.ownerName, r.friendName, r.ownerUsername, r.friendUsername, r.ownerUid, r.friendUid].some((v) => v.toLowerCase().includes(q)));
    if (view === "requests") return data.requests.filter((r) => (statusFilter === "all" || r.status.toLowerCase() === statusFilter) && (!q || [r.id, r.fromUid, r.toUid, r.status].some((v) => v.toLowerCase().includes(q))));
    if (view === "groups") return data.groups.filter((r) => (statusFilter === "all" || r.visibility.toLowerCase() === statusFilter) && (!q || [r.name, r.description, r.id, r.ownerUid].some((v) => v.toLowerCase().includes(q))));
    return data.invitations.filter((r) => (statusFilter === "all" || r.status.toLowerCase() === statusFilter) && (!q || [r.groupName, r.groupId, r.inviterUid, r.invitedUid, r.status].some((v) => v.toLowerCase().includes(q))));
  }, [data, view, query, statusFilter]);
  const tabs: { id: View; label: string; count: number }[] = [
    { id: "friends", label: "Friend connections", count: data.friendEdges.length },
    { id: "requests", label: "Friend requests", count: data.requests.length },
    { id: "groups", label: "Groups", count: data.groups.length },
    { id: "invitations", label: "Group invitations", count: data.invitations.length }
  ];
  const exportRows = () => {
    const headers = view === "friends" ? ["Owner Name","Owner Username","Owner UID","Friend Name","Friend Username","Friend UID"] : view === "requests" ? ["Request ID","From UID","To UID","Status"] : view === "groups" ? ["Group ID","Name","Description","Owner UID","Members","Admins","Visibility","Created At"] : ["Invitation ID","Group ID","Group Name","Inviter UID","Invited UID","Status","Created At"];
    const rows = filtered.map((item) => { const r = item as unknown as Record<string, unknown>; return view === "friends" ? [r.ownerName,r.ownerUsername,r.ownerUid,r.friendName,r.friendUsername,r.friendUid] : view === "requests" ? [r.id,r.fromUid,r.toUid,r.status] : view === "groups" ? [r.id,r.name,r.description,r.ownerUid,r.memberCount,r.adminCount,r.visibility,r.createdAt ? new Date(Number(r.createdAt)).toISOString() : ""] : [r.id,r.groupId,r.groupName,r.inviterUid,r.invitedUid,r.status,r.createdAt ? new Date(Number(r.createdAt)).toISOString() : ""]; });
    downloadCsv("ppa-connect-"+view+"-"+new Date().toISOString().slice(0,10)+".csv", [headers,...rows]);
  };
  const filterOptions = view === "groups" ? ["public","private"] : ["pending","accepted","rejected","declined"];
  return <section className="community-management panel-card">
    <div className="community-toolbar">
      <label className="feed-search"><Search size={16}/><input value={query} onChange={(e) => setQuery(e.target.value)} placeholder="Search names, IDs, groups or status"/></label>
      {view !== "friends" && <select className="community-filter" aria-label="Filter status or visibility" value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)}><option value="all">All {view === "groups" ? "visibility" : "statuses"}</option>{filterOptions.map((value) => <option key={value} value={value}>{value[0].toUpperCase()+value.slice(1)}</option>)}</select>}
      <button className="secondary-button" onClick={exportRows} disabled={loading || filtered.length === 0}><Download size={14}/> Export CSV</button>
      <button className="secondary-button" onClick={() => void refresh()} disabled={loading}><RefreshCw size={14}/> Refresh</button>
    </div>
    <div className="community-stats">
      <div><Users size={17}/><b>{data.friendEdges.length}</b><span>Friend edges loaded</span></div>
      <div><Mail size={17}/><b>{pendingRequests.length}</b><span>Pending friend requests</span></div>
      <div><UsersRound size={17}/><b>{data.groups.length}</b><span>Groups loaded</span></div>
      <div><UserRound size={17}/><b>{pendingInvitations.length}</b><span>Pending group invites</span></div>
    </div>
    <div className="community-tabs">{tabs.map((tab) => <button key={tab.id} className={view === tab.id ? "selected" : ""} onClick={() => { setView(tab.id); setStatusFilter("all"); }}>{tab.label}<span>{tab.count}</span></button>)}</div>
    {error && <div className="users-alert error">{error}</div>}
    {loading ? <div className="users-empty">Loading protected community records…</div> : filtered.length === 0 ? <div className="users-empty">No records found in this view.</div> :
      <div className="users-table-wrap">
        {view === "friends" && <table className="users-table"><thead><tr><th>Member</th><th>Connected to</th><th>Account IDs</th><th>Record</th></tr></thead><tbody>
          {(filtered as FriendsGroupsData["friendEdges"]).map((r, i) => <tr key={r.ownerUid + "_" + r.friendUid + "_" + i}><td><b>{r.ownerName}</b><small>{r.ownerUsername ? "@"+r.ownerUsername : shortUid(r.ownerUid)}</small></td><td><b>{r.friendName}</b><small>{r.friendUsername ? "@"+r.friendUsername : shortUid(r.friendUid)}</small></td><td><code>{shortUid(r.ownerUid)} ↔ {shortUid(r.friendUid)}</code></td><td><span className="community-status accepted">Connection</span></td></tr>)}
        </tbody></table>}
        {view === "requests" && <table className="users-table"><thead><tr><th>Request ID</th><th>From UID</th><th>To UID</th><th>Status</th></tr></thead><tbody>
          {(filtered as FriendsGroupsData["requests"]).map((r) => <tr key={r.id}><td><code>{shortUid(r.id)}</code></td><td><code>{shortUid(r.fromUid)}</code></td><td><code>{shortUid(r.toUid)}</code></td><td><span className={"community-status "+r.status}>{r.status}</span></td></tr>)}
        </tbody></table>}
        {view === "groups" && <table className="users-table"><thead><tr><th>Group</th><th>Owner UID</th><th>Members</th><th>Admins</th><th>Visibility</th><th>Created</th></tr></thead><tbody>
          {(filtered as FriendsGroupsData["groups"]).map((g) => <tr key={g.id}><td><b>{g.name}</b><small>{g.description || "No description"} · {shortUid(g.id)}</small></td><td><code>{shortUid(g.ownerUid)}</code></td><td>{g.memberCount}</td><td>{g.adminCount}</td><td><span className="community-status">{g.visibility}</span></td><td>{stamp(g.createdAt)}</td></tr>)}
        </tbody></table>}
        {view === "invitations" && <table className="users-table"><thead><tr><th>Group</th><th>Invited UID</th><th>Inviter UID</th><th>Status</th><th>Sent</th></tr></thead><tbody>
          {(filtered as FriendsGroupsData["invitations"]).map((r) => <tr key={r.id}><td><b>{r.groupName || "Group"}</b><small>{shortUid(r.groupId)}</small></td><td><code>{shortUid(r.invitedUid)}</code></td><td><code>{shortUid(r.inviterUid)}</code></td><td><span className={"community-status "+r.status}>{r.status}</span></td><td>{stamp(r.createdAt)}</td></tr>)}
        </tbody></table>}
      </div>}
    <p className="users-footnote">Showing {filtered.length} filtered of {view === "friends" ? data.friendEdges.length : view === "requests" ? data.requests.length : view === "groups" ? data.groups.length : data.invitations.length} loaded records. Export includes only the currently filtered rows. Read-only administration view. Friend connections, requests, group membership and invitations are not modified here. Private group messages and private account data are never loaded. Lists are capped by the server (friend edges up to 250, requests up to 200, groups up to 100, invitations up to 150).</p>
  </section>;
}
