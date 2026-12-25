import { useEffect, useMemo, useState } from "react";
import { Search, RefreshCw, UserRound, ShieldCheck, Ban, CheckCircle2 } from "lucide-react";
import { loadPlatformUsers, setPlatformUserStatus, type PlatformUser } from "./adminApi";
import { useAdminSession } from "./useAdminSession";

function formatDate(value: number | null) {
  return value ? new Date(value).toLocaleDateString("en-IN", { day: "2-digit", month: "short", year: "numeric" }) : "—";
}

export default function UsersManagement() {
  const session = useAdminSession();
  const [users, setUsers] = useState<PlatformUser[]>([]);
  const [query, setQuery] = useState("");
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
    if (!needle) return users;
    return users.filter((u) => [u.displayName, u.username, u.uid, u.email || "", u.phoneNumber || ""].some((v) => v.toLowerCase().includes(needle)));
  }, [users, query]);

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
      <button className="secondary-button users-refresh" onClick={() => void refresh()} disabled={loading}><RefreshCw size={15} /> Refresh</button>
    </div>
    <div className="users-summary"><span><b>{filtered.length}</b> users shown</span><span>Latest 100 accounts · protected server data</span></div>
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
