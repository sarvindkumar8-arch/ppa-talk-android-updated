import { useEffect, useState } from "react";
import { AlertTriangle, BarChart3, Bell, CheckCircle2, Clock3, Download, RefreshCw, Search, Send, ShieldCheck, Users } from "lucide-react";
import { loadAdminAnnouncements, sendAdminAnnouncement, type AdminAnnouncement } from "./adminApi";

const stamp = (value: number | null) => value ? new Date(value).toLocaleString("en-IN") : "—";
const statusTone = (status: string) => status === "sent" ? "good" : status === "partially_sent" ? "pending" : "danger";

export default function NotificationsManagement() {
  const [items, setItems] = useState<AdminAnnouncement[]>([]);
  const [title, setTitle] = useState("");
  const [body, setBody] = useState("");
  const [loading, setLoading] = useState(true);
  const [sending, setSending] = useState(false);
  const [error, setError] = useState("");
  const [result, setResult] = useState("");
  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState("all");

  const refresh = async () => {
    setLoading(true); setError("");
    try { setItems(await loadAdminAnnouncements()); }
    catch (e) { setError(e instanceof Error ? e.message : "Could not load announcement history."); }
    finally { setLoading(false); }
  };
  useEffect(() => { void refresh(); }, []);
  const filteredItems = items.filter((item) => {
    const term = search.trim().toLowerCase();
    const matchesStatus = statusFilter === "all" || item.status === statusFilter;
    const matchesSearch = !term || [item.id, item.title, item.body, item.status].some((value) => value.toLowerCase().includes(term));
    return matchesStatus && matchesSearch;
  });
  const deliverySummary = items.reduce((summary, item) => ({
    announcements: summary.announcements + 1,
    sent: summary.sent + (item.status === "sent" ? 1 : 0),
    partial: summary.partial + (item.status === "partially_sent" ? 1 : 0),
    failed: summary.failed + (item.status === "failed" || item.status === "delivery_error" ? 1 : 0),
    deliveredTokens: summary.deliveredTokens + item.successCount,
    failedTokens: summary.failedTokens + item.failureCount
  }), { announcements: 0, sent: 0, partial: 0, failed: 0, deliveredTokens: 0, failedTokens: 0 });

  const exportCsv = () => {
    const cell = (value: unknown) => '"' + String(value ?? "").replace(/"/g, '""') + '"';
    const rows = [
      ["Announcement ID", "Title", "Message", "Status", "Registered Tokens", "Delivered", "Failed", "Recipient Limit Reached", "Created At", "Delivery Completed At"],
      ...filteredItems.map((item) => [item.id, item.title, item.body, item.status, item.registeredTokensFound, item.successCount, item.failureCount, item.recipientLimitReached ? "Yes" : "No", stamp(item.createdAt), stamp(item.deliveryCompletedAt)])
    ];
    const csv = "\uFEFF" + rows.map((row) => row.map(cell).join(",")).join("\r\n");
    const url = URL.createObjectURL(new Blob([csv], { type: "text/csv;charset=utf-8" }));
    const anchor = document.createElement("a");
    anchor.href = url; anchor.download = "ppa-connect-announcements.csv"; anchor.click();
    URL.revokeObjectURL(url);
  };


  const submit = async () => {
    setError(""); setResult("");
    if (title.trim().length < 3 || title.trim().length > 80) { setError("Title 3–80 characters ka hona chahiye."); return; }
    if (body.trim().length < 5 || body.trim().length > 500) { setError("Message 5–500 characters ka hona chahiye."); return; }
    setSending(true);
    try {
      const requestId = "ann_" + crypto.randomUUID().replace(/-/g, "");
      const sent = await sendAdminAnnouncement({ title: title.trim(), body: body.trim(), requestId });
      setResult(`Delivery: ${sent.status}. Successful devices: ${sent.successCount}; failed: ${sent.failureCount}.` + (sent.recipientLimitReached ? " Recipient cap reached; some registered devices may not have been included." : ""));
      setTitle(""); setBody("");
      await refresh();
    } catch (e) { setError(e instanceof Error ? e.message : "Announcement send failed. Check history before retrying."); }
    finally { setSending(false); }
  };

  return <div className="notifications-management">
    <div className="module-toolbar"><div><span className="eyebrow">GROWTH · COMMUNICATION</span><h2>Notifications & Announcements</h2><p>Send a platform-wide push announcement to registered Android devices.</p></div>
      <button className="secondary-button" onClick={() => void refresh()} disabled={loading}><RefreshCw size={15}/> Refresh</button></div>
    <div className="module-error notification-info"><ShieldCheck size={17}/><span><b>Access protected:</b> Super Admin only. Sending is rate-limited and every announcement is audited. No automatic repeat or scheduled sends.</span></div>
    {!loading && items.length > 0 && <section className="panel-card analytics-group" aria-label="Announcement delivery summary">
      <div className="panel-heading"><div><h3><BarChart3 size={17}/> Delivery overview</h3><p>Aggregate of the latest {deliverySummary.announcements} announcements returned by history (maximum 50); token deliveries are not unique people.</p></div></div>
      <div className="analytics-grid">
        <article className="analytics-metric"><div><small>Sent successfully</small><strong>{deliverySummary.sent.toLocaleString("en-IN")}</strong></div></article>
        <article className="analytics-metric"><div><small>Partially sent</small><strong>{deliverySummary.partial.toLocaleString("en-IN")}</strong></div></article>
        <article className="analytics-metric"><div><small>Failed / delivery error</small><strong>{deliverySummary.failed.toLocaleString("en-IN")}</strong></div></article>
        <article className="analytics-metric"><div><small>Successful device deliveries</small><strong>{deliverySummary.deliveredTokens.toLocaleString("en-IN")}</strong></div></article>
        <article className="analytics-metric"><div><small>Failed device deliveries</small><strong>{deliverySummary.failedTokens.toLocaleString("en-IN")}</strong></div></article>
      </div>
    </section>}
    <div className="notification-layout">
      <section className="panel-card notification-compose">
        <div className="panel-heading"><div><h3><Send size={17}/> Compose announcement</h3><p>Audience: all registered devices with an active FCM token</p></div><span className="notification-audience"><Users size={14}/> All devices</span></div>
        <label>Notification title <span>{title.length}/80</span></label>
        <input value={title} maxLength={80} onChange={e=>setTitle(e.target.value)} placeholder="Example: PPA CONNECT update"/>
        <label>Message <span>{body.length}/500</span></label>
        <textarea value={body} maxLength={500} rows={5} onChange={e=>setBody(e.target.value)} placeholder="Write a clear announcement for your users…"/>
        <div className="notification-preview"><span className="eyebrow">PREVIEW</span><div><Bell size={18}/><section><b>{title.trim() || "Your notification title"}</b><p>{body.trim() || "Your announcement message will appear here."}</p><small>PPA CONNECT</small></section></div></div>
        {error && <div className="module-error"><AlertTriangle size={15}/>{error}</div>}
        {result && <div className="notification-result"><CheckCircle2 size={16}/>{result}</div>}
        <button className="primary-button notification-send" onClick={()=>void submit()} disabled={sending || loading || title.trim().length<3 || body.trim().length<5}>
          {sending ? <><RefreshCw size={15}/> Sending…</> : <><Send size={15}/> Send push announcement</>}
        </button>
        <p className="notification-warning"><AlertTriangle size={14}/> Send immediately to up to 5,000 registered device tokens per request. Confirm your message before sending.</p>
      </section>
      <section className="panel-card notification-history">
        <div className="panel-heading"><div><h3>Announcement history</h3><p>Latest 50 admin announcements</p></div><span className="count-pill">{items.length} records</span></div>
        <div className="audit-toolbar">
          <label className="audit-search"><Search size={15}/><input value={search} onChange={e=>setSearch(e.target.value)} placeholder="Search title, message, ID…"/></label>
          <select value={statusFilter} onChange={e=>setStatusFilter(e.target.value)} aria-label="Filter announcement status">
            <option value="all">All statuses</option><option value="sent">Sent</option><option value="partially_sent">Partially sent</option><option value="failed">Failed</option><option value="delivery_error">Delivery error</option><option value="pending">Pending</option>
          </select>
          <button type="button" className="audit-export" onClick={exportCsv} disabled={!filteredItems.length}><Download size={15}/> Export CSV</button>
          <span className="audit-count">{filteredItems.length} of {items.length} records</span>
        </div>
        {loading ? <div className="module-loading"><RefreshCw size={17}/> Loading history…</div> : !items.length ? <div className="empty-state">No announcements sent yet.</div> : !filteredItems.length ? <div className="empty-state">No announcements match these filters.</div> : filteredItems.map(item=><article className="announcement-row" key={item.id}>
          <div className="announcement-row-head"><b>{item.title}</b><span className={`payment-status ${statusTone(item.status)}`}>{item.status === "delivery_error" ? "delivery error" : item.status.replace(/_/g," ")}</span></div>
          <p>{item.body}</p><small><Clock3 size={12}/> {stamp(item.createdAt)}</small>
          <div className="announcement-delivery"><span><CheckCircle2 size={13}/> {item.successCount} delivered</span><span><AlertTriangle size={13}/> {item.failureCount} failed</span><span><Users size={13}/> {item.registeredTokensFound} tokens</span></div>
          {item.recipientLimitReached && <small className="partial-note">5,000-token safety cap reached; some devices may not be included.</small>}
        </article>)}
      </section>
    </div>
    <p className="notification-footnote">Delivery note: Android currently displays this push through the system notification UI while the app is backgrounded. Showing it inside the app's Notifications tab or while the app is open requires a separate Android client update; this task does not modify the Android branch.</p>
  </div>;
}
