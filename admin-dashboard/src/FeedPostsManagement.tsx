import { useEffect, useMemo, useState } from "react";
import { Search, RefreshCw, EyeOff, Eye, Heart, MessageCircle, Image, Video, FileText, Download } from "lucide-react";
import { loadFeedModerationPosts, moderateFeedPost, type FeedModerationPost } from "./adminApi";
import { useAdminSession } from "./useAdminSession";

function dateLabel(value: number | null) {
  return value ? new Date(value).toLocaleString("en-IN", { dateStyle: "medium", timeStyle: "short" }) : "—";
}

export default function FeedPostsManagement() {
  const { role } = useAdminSession();
  const [posts, setPosts] = useState<FeedModerationPost[]>([]);
  const [query, setQuery] = useState("");
  const [filter, setFilter] = useState<"all" | "visible" | "hidden">("all");
  const [typeFilter, setTypeFilter] = useState("all");
  const [audienceFilter, setAudienceFilter] = useState("all");
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState("");
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  async function refresh() {
    setLoading(true); setError("");
    try { setPosts(await loadFeedModerationPosts()); }
    catch (e) { setError(e instanceof Error ? e.message : "Unable to load feed posts."); }
    finally { setLoading(false); }
  }
  useEffect(() => { void refresh(); }, []);

  const filtered = useMemo(() => {
    const needle = query.trim().toLowerCase();
    return posts.filter((p) => (filter === "all" || (filter === "hidden" ? p.moderationHidden : !p.moderationHidden)) &&
      (typeFilter === "all" || p.postType.toLowerCase() === typeFilter) &&
      (audienceFilter === "all" || p.audience.toLowerCase() === audienceFilter) &&
      (!needle || [p.authorName, p.username, p.uid, p.id, p.text].some((v) => v.toLowerCase().includes(needle))));
  }, [posts, query, filter, typeFilter, audienceFilter]);

  function exportCsv() {
    const headers = ["Post ID", "Author", "Username", "User ID", "Text", "Post type", "Media type", "Audience", "Visibility", "Likes", "Comments", "Created at", "Moderation reason"];
    const quote = (value: unknown) => '"' + String(value ?? "").replace(/"/g, '""') + '"';
    const rows = filtered.map((post) => [
      post.id, post.authorName, post.username, post.uid, post.text, post.postType,
      post.mediaType, post.audience, post.moderationHidden ? "hidden" : "visible",
      post.likes, post.comments, post.createdAt ? new Date(post.createdAt).toISOString() : "",
      post.moderationReason
    ]);
    const csv = "\uFEFF" + [headers, ...rows].map((row) => row.map(quote).join(",")).join("\r\n");
    const url = URL.createObjectURL(new Blob([csv], { type: "text/csv;charset=utf-8;" }));
    const link = document.createElement("a");
    link.href = url;
    link.download = "ppa-connect-feed-moderation.csv";
    document.body.appendChild(link);
    link.click();
    link.remove();
    URL.revokeObjectURL(url);
  }

  async function moderate(post: FeedModerationPost) {
    const operation = post.moderationHidden ? "restore" : "hide";
    const reason = window.prompt(operation === "hide" ? "Reason for hiding this post (minimum 10 characters):" : "Reason for restoring this post (minimum 10 characters):");
    if (reason === null) return;
    if (reason.trim().length < 10) { setError("Please enter a reason with at least 10 characters."); return; }
    setBusyId(post.id); setError(""); setNotice("");
    try {
      await moderateFeedPost({ postId: post.id, operation, reason: reason.trim() });
      setNotice(operation === "hide" ? "Post hidden from other users." : "Post visibility restored to its previous audience.");
      await refresh();
    } catch (e) { setError(e instanceof Error ? e.message : "Post moderation failed."); }
    finally { setBusyId(""); }
  }

  const canModerate = role === "super_admin" || role === "moderation";
  return <section className="feed-management panel-card">
    <div className="feed-toolbar">
      <label className="feed-search"><Search size={16}/><input value={query} onChange={(e) => setQuery(e.target.value)} placeholder="Search author, user ID, post ID or text"/></label>
      <button className="secondary-button feed-export" onClick={exportCsv} disabled={filtered.length === 0}><Download size={14}/> Export CSV</button>
      <button className="secondary-button" onClick={() => void refresh()} disabled={loading}><RefreshCw size={14}/> Refresh</button>
    </div>
    <div className="feed-filters">
      {(["all","visible","hidden"] as const).map((v) => <button key={v} className={filter===v?"selected":""} onClick={() => setFilter(v)}>{v==="all"?"All posts":v==="visible"?"Visible":"Hidden"}</button>)}
      <select className="feed-filter-select" aria-label="Filter by post type" value={typeFilter} onChange={(e) => setTypeFilter(e.target.value)}>
        <option value="all">All types</option>
        {[...new Set(posts.map((post) => post.postType.toLowerCase()).filter(Boolean))].sort().map((type) => <option key={type} value={type}>{type}</option>)}
      </select>
      <select className="feed-filter-select" aria-label="Filter by audience" value={audienceFilter} onChange={(e) => setAudienceFilter(e.target.value)}>
        <option value="all">All audiences</option>
        {[...new Set(posts.map((post) => post.audience.toLowerCase()).filter(Boolean))].sort().map((audience) => <option key={audience} value={audience}>{audience}</option>)}
      </select>
      <span>{filtered.length} of {posts.length} posts · latest 100</span>
    </div>
    {error && <div className="users-alert error">{error}</div>}
    {notice && <div className="users-alert success">{notice}</div>}
    {loading ? <div className="users-empty">Loading feed moderation queue…</div> : filtered.length===0 ? <div className="users-empty">No posts match this filter.</div> :
      <div className="feed-post-list">{filtered.map((post) => <article className="feed-post-row" key={post.id}>
        <div className="feed-post-icon">{post.mediaType.toLowerCase().includes("video") || post.postType.toLowerCase().includes("reel") ? <Video size={18}/> : post.mediaType ? <Image size={18}/> : <FileText size={18}/>}</div>
        <div className="feed-post-content">
          <div className="feed-post-heading"><b>{post.authorName}{post.username ? " @"+post.username : ""}</b><span>{dateLabel(post.createdAt)}</span></div>
          <p>{post.text || (post.mediaType ? "Media post" : "No text content")}</p>
          <div className="feed-post-meta"><span>{post.postType}</span><span>{post.audience} audience</span><span><Heart size={12}/> {post.likes}</span><span><MessageCircle size={12}/> {post.comments}</span><code>{post.id}</code></div>
          {post.moderationHidden && <small className="feed-hidden-reason">Hidden: {post.moderationReason || "No reason recorded"}</small>}
        </div>
        <div className="feed-post-action">{canModerate && <button className={post.moderationHidden?"user-action positive":"user-action danger"} disabled={busyId===post.id} onClick={() => void moderate(post)}>{post.moderationHidden?<><Eye size={14}/> Restore</>:<><EyeOff size={14}/> Hide</>}</button>}</div>
      </article>)}</div>}
    <p className="users-footnote">This moderation queue displays text and engagement metadata only; private media URLs and KYC data are not exposed. Hiding preserves the original audience setting for restoration. Every action is audited.</p>
  </section>;
}
