import { useEffect, useState } from "react";
import { AlertTriangle, Bell, CheckCircle2, Clock3, RefreshCw, Send, ShieldCheck, Users } from "lucide-react";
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

  const refresh = async () => {
    setLoading(true); setError("");
    try { setItems(await loadAdminAnnouncements()); }
    catch (e) { setError(e instanceof Error ? e.message : "Could not load announcement history."); }
    finally { setLoading(false); }
  };
  useEffect(() => { void refresh(); }, []);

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
        {loading ? <div className="module-loading"><RefreshCw size={17}/> Loading history…</div> : !items.length ? <div className="empty-state">No announcements sent yet.</div> : items.map(item=><article className="announcement-row" key={item.id}>
          <div className="announcement-row-head"><b>{item.title}</b><span className={`payment-status ${statusTone(item.status)}`}>{item.status.replace(/_/g," ")}</span></div>
          <p>{item.body}</p><small><Clock3 size={12}/> {stamp(item.createdAt)}</small>
          <div className="announcement-delivery"><span><CheckCircle2 size={13}/> {item.successCount} delivered</span><span><AlertTriangle size={13}/> {item.failureCount} failed</span><span><Users size={13}/> {item.registeredTokensFound} tokens</span></div>
          {item.recipientLimitReached && <small className="partial-note">5,000-token safety cap reached; some devices may not be included.</small>}
        </article>)}
      </section>
    </div>
    <p className="notification-footnote">Delivery note: Android currently displays this push through the system notification UI while the app is backgrounded. Showing it inside the app's Notifications tab or while the app is open requires a separate Android client update; this task does not modify the Android branch.</p>
  </div>;
}
