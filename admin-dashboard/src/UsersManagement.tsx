import { useEffect, useMemo, useState } from "react";
import { Search, RefreshCw, UserRound, ShieldCheck, Ban, CheckCircle2, Download } from "lucide-react";
import { loadPlatformUsers, setPlatformUserStatus, type PlatformUser } from "./adminApi";
import { useAdminSession } from "./useAdminSession";

function formatDate(value: number | null) {
  return value ? new Date(value).toLocaleDateString("en-IN", { day: "2-digit", month: "short", year: "numeric" }) : "—";
}

export default function UsersManagement() {
  const session = useAdminSession();
  const [users, setUsers] = useState<PlatformUser[]>([]);
  const [query, setQuery] = useState("");
  const [statusFilter, setStatusFilter] = useState("all");
  const [visibilityFilter, setVisibilityFilter] = useState("all");
  const [loading, setLoading] = useState(true);
  const [busyUid, setBusyUid] = useState("");
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  async function refresh() {
    setLoading(true); setError("");
    try { setUsers(await loadPlatformUsers()); }
    catch (e) { setError(e instanceof Error ? e.message : "Unable to load users."); }
    finally { setLoading(false); }
  }

  useEffect(() => { void refresh(); }, []);

  const filtered = useMemo(() => {
    const needle = query.trim().toLowerCase();
    return users.filter((u) => {
      const matchesQuery = !needle || [u.displayName, u.username, u.uid, u.email || "", u.phoneNumber || ""].some((v) => v.toLowerCase().includes(needle));
      const matchesStatus = statusFilter === "all" || u.status === statusFilter;
      const matchesVisibility = visibilityFilter === "all" || u.profileVisibility === visibilityFilter;
      return matchesQuery && matchesStatus && matchesVisibility;
    });
  }, [users, query, statusFilter, visibilityFilter]);

  function exportCsv() {
    const headers = ["Display name", "Username", "UID", "Email", "Phone", "Visibility", "Status", "Joined"];
    const escapeCsv = (value: unknown) => '"' + String(value ?? "").replace(/"/g, '""') + '"';
    const rows = filtered.map((user) => [
      user.displayName, user.username, user.uid, user.email, user.phoneNumber,
      user.profileVisibility, user.status,
      user.createdAt ? new Date(user.createdAt).toISOString() : ""
    ]);
    const csv = "\uFEFF" + [headers, ...rows].map((row) => row.map(escapeCsv).join(",")).join("\r\n");
    const url = URL.createObjectURL(new Blob([csv], { type: "text/csv;charset=utf-8;" }));
    const link = document.createElement("a");
    link.href = url;
    link.download = "ppa-connect-users-filtered.csv";
    document.body.appendChild(link);
    link.click();
    link.remove();
    URL.revokeObjectURL(url);
  }

  async function changeStatus(user: PlatformUser, operation: "suspend" | "reactivate") {
    const reason = window.prompt(operation === "suspend" ? "Reason for suspending this account (minimum 10 characters):" : "Reason for reactivating this account (minimum 10 characters):");
    if (reason === null) return;
    if (reason.trim().length < 10) { setError("Please enter a reason with at least 10 characters."); return; }
    setBusyUid(user.uid); setError(""); setNotice("");
    try {
      await setPlatformUserStatus({ targetUid: user.uid, operation, reason: reason.trim() });
      setNotice(operation === "suspend" ? "Account suspended and refresh tokens revoked." : "Account reactivated.");
      await refresh();
    } catch (e) { setError(e instanceof Error ? e.message : "Account action failed."); }
    finally { setBusyUid(""); }
  }

  const canManage = session.role === "super_admin" || session.role === "moderation";
  return <section className="users-management panel-card">
    <div className="users-toolbar">
      <label className="users-search"><Search size={17} /><input value={query} onChange={(e) => setQuery(e.target.value)} placeholder="Search name, username or user ID" /></label>
      <select className="users-filter" aria-label="Filter by account status" value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)}>
        <option value="all">All statuses</option><option value="active">Active</option><option value="suspended">Suspended</option><option value="disabled">Disabled</option><option value="auth_missing">Auth missing</option>
      </select>
      <select className="users-filter" aria-label="Filter by profile visibility" value={visibilityFilter} onChange={(e) => setVisibilityFilter(e.target.value)}>
        <option value="all">All profiles</option><option value="public">Public</option><option value="private">Private</option>
      </select>
      <button className="secondary-button users-export" onClick={exportCsv} disabled={filtered.length === 0}><Download size={15} /> Export CSV</button>
      <button className="secondary-button users-refresh" onClick={() => void refresh()} disabled={loading}><RefreshCw size={15} /> Refresh</button>
    </div>
    <div className="users-summary"><span><b>{filtered.length}</b> of <b>{users.length}</b> loaded users shown</span><span>Latest 100 accounts · protected server data</span></div>
    {error && <div className="users-alert error">{error}</div>}
    {notice && <div className="users-alert success">{notice}</div>}
    {loading ? <div className="users-empty">Loading secure user directory…</div> : filtered.length === 0 ? <div className="users-empty">No matching users found in the latest 100 accounts.</div> :
      <div className="users-table-wrap"><table className="users-table"><thead><tr><th>User</th><th>Account ID</th><th>Visibility</th><th>Status</th><th>Joined</th><th>Action</th></tr></thead><tbody>
        {filtered.map((user) => <tr key={user.uid}>
          <td><div className="user-cell">{user.photoUrl ? <img src={user.photoUrl} alt="" /> : <span className="user-avatar"><UserRound size={17} /></span>}<span><b>{user.displayName}</b><small>{user.username ? "@"+user.username : (user.email || user.phoneNumber || "PPA CONNECT member")}</small></span></div></td>
          <td><code>{user.uid}</code></td><td>{user.profileVisibility}</td>
          <td><span className={"user-status "+user.status}>{user.status.replace("_", " ")}</span></td><td>{formatDate(user.createdAt)}</td>
          <td>{canManage && (user.status === "active" || user.status === "suspended") ?
            <button className={user.status === "active" ? "user-action danger" : "user-action positive"} disabled={busyUid === user.uid} onClick={() => void changeStatus(user, user.status === "active" ? "suspend" : "reactivate")}>
              {user.status === "active" ? <><Ban size={14} /> Suspend</> : <><CheckCircle2 size={14} /> Reactivate</>}
            </button> : <span className="user-no-action"><ShieldCheck size={14} /> {user.status === "disabled" ? "Disabled externally" : "View only"}</span>}</td>
        </tr>)}
      </tbody></table></div>}
    <p className="users-footnote">Account actions are checked by Firebase on the server and recorded in the admin audit log. Suspension disables sign-in and revokes refresh tokens. This view does not expose private profile details or KYC documents.</p>
  </section>;
}
