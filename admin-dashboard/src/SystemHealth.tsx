import { useEffect, useState } from "react";
import { Activity, AlertTriangle, BadgeCheck, CheckCircle2, Clock3, RefreshCw, Server, ShieldCheck, Database, HardDrive, KeyRound } from "lucide-react";
import { auth, firebaseConfigured } from "./firebase";
import { loadAdminSystemHealth, type AdminSystemHealth } from "./adminApi";

const icons = { Firestore: Database, "Cloud Storage": HardDrive, "Firebase Authentication": KeyRound, "Scheduled chat cleanup": Clock3, "Announcement push dispatch": Activity };
function formatTime(value: number) {
  return Number.isFinite(value) ? new Date(value).toLocaleString("en-IN", { dateStyle: "medium", timeStyle: "short" }) : "—";
}
export default function SystemHealth() {
  const [data, setData] = useState<AdminSystemHealth | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  async function runChecks() {
    setLoading(true); setError("");
    try {
      if (!firebaseConfigured || !auth?.currentUser) throw new Error("Firebase configuration or administrator session is unavailable.");
      await auth.currentUser.getIdToken(true);
      setData(await loadAdminSystemHealth());
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Unable to run system diagnostics.");
      setData(null);
    } finally { setLoading(false); }
  }
  useEffect(() => { void runChecks(); }, []);
  const checks = data?.checks ?? [];
  const passed = checks.filter((item) => item.status === "ok").length;
  const Icon = loading ? RefreshCw : checks.length > 0 && passed === checks.length ? BadgeCheck : AlertTriangle;
  return <div className="analytics-management">
    <div className="module-toolbar"><div><span className="eyebrow">SYSTEM · DIAGNOSTICS</span><h2>System Health</h2><p>Live, read-only service checks from the protected Firebase backend.</p></div><button className="secondary-button" onClick={() => void runChecks()} disabled={loading}><RefreshCw size={15}/> {loading ? "Checking…" : "Run checks"}</button></div>
    {error && <div className="module-error"><AlertTriangle size={15}/>{error}</div>}
    <section className="panel-card analytics-group">
      <div className="panel-heading"><div><h3><Icon size={17}/> Diagnostic summary</h3><p>{loading ? "Running service checks…" : checks.length ? passed + " of " + checks.length + " services passed" : "No diagnostic results available"}</p></div><span className="count-pill">{loading ? "CHECKING" : checks.length && passed === checks.length ? "HEALTHY" : "ATTENTION"}</span></div>
      <div className="analytics-grid">
        <article className="analytics-metric"><span className="analytics-metric-icon"><Activity size={17}/></span><div><small>Firebase web configuration</small><strong>{firebaseConfigured ? "Configured" : "Missing"}</strong><small>{firebaseConfigured ? "Required public web-app configuration values are present." : "One or more Firebase web configuration values are missing."}</small></div></article>
        <article className="analytics-metric"><span className="analytics-metric-icon"><ShieldCheck size={17}/></span><div><small>Administrator authentication</small><strong>{auth?.currentUser ? "Signed in" : "Signed out"}</strong><small>{auth?.currentUser?.email || "No authenticated Firebase user."}</small></div></article>
        {checks.map((item) => { const ServiceIcon = icons[item.name as keyof typeof icons] || Server; return <article className="analytics-metric" key={item.name}><span className="analytics-metric-icon"><ServiceIcon size={17}/></span><div><small>{item.name}</small><strong>{item.status === "ok" ? "Passed" : item.status === "unknown" ? "No recent run" : "Failed"} · {item.latencyMs} ms</strong><small>{item.detail}</small></div></article>; })}
      </div>
      <div className="analytics-meta"><span><Clock3 size={14}/> Last checked: {data ? formatTime(data.generatedAt) : "—"}</span><span><CheckCircle2 size={14}/> Read-only probes</span></div>
    </section>
    <div className="module-error analytics-limitation"><AlertTriangle size={16}/><span><b>Monitoring boundary:</b> These checks verify Firebase service reachability, scheduled chat cleanup execution and recorded FCM announcement dispatch results. FCM acceptance is not proof that a notification appeared on a user device; app crash rates, media playback and client network quality are not measured.</span></div>
  </div>;
}
