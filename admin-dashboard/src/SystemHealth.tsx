import { useEffect, useState } from "react";
import { Activity, AlertTriangle, BadgeCheck, CheckCircle2, Clock3, RefreshCw, Server, ShieldCheck, Wifi } from "lucide-react";
import { auth, firebaseConfigured } from "./firebase";
import { loadAdminSummary } from "./adminApi";

type Probe = { label: string; detail: string; state: "ok" | "error" | "pending"; icon: typeof Activity };
function formatTime(value: number) {
  return Number.isFinite(value) ? new Date(value).toLocaleString("en-IN", { dateStyle: "medium", timeStyle: "short" }) : "—";
}

export default function SystemHealth() {
  const [probes, setProbes] = useState<Probe[]>([]);
  const [checkedAt, setCheckedAt] = useState<number | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  async function runChecks() {
    setLoading(true);
    setError("");
    const next: Probe[] = [{
      label: "Firebase web configuration",
      detail: firebaseConfigured ? "Required public web-app configuration values are present." : "One or more Firebase web configuration values are missing.",
      state: firebaseConfigured ? "ok" : "error",
      icon: Wifi
    }, {
      label: "Administrator authentication",
      detail: auth?.currentUser ? "A Firebase user session is active." : "No authenticated Firebase user is available.",
      state: auth?.currentUser ? "ok" : "error",
      icon: ShieldCheck
    }, {
      label: "Admin summary callable",
      detail: "Waiting for a server-authorized request.",
      state: "pending",
      icon: Server
    }];
    if (firebaseConfigured && auth?.currentUser) {
      try {
        await auth.currentUser.getIdToken(true);
        next[2] = { ...next[2], detail: "Refreshing secure session token and checking the protected admin endpoint.", state: "pending" };
        const summary = await loadAdminSummary();
        next[2] = {
          ...next[2],
          detail: summary.generatedAt ? "Protected callable responded successfully. Server timestamp: " + formatTime(summary.generatedAt) : "Protected callable responded, but did not include a server timestamp.",
          state: summary.generatedAt ? "ok" : "error"
        };
      } catch (e) {
        const message = e instanceof Error ? e.message : "Protected admin endpoint check failed.";
        next[2] = { ...next[2], detail: message, state: "error" };
        setError(message);
      }
    } else {
      next[2] = { ...next[2], detail: "Skipped because Firebase configuration or administrator authentication is unavailable.", state: "error" };
    }
    setProbes(next);
    setCheckedAt(Date.now());
    setLoading(false);
  }

  useEffect(() => { void runChecks(); }, []);

  const passed = probes.filter((item) => item.state === "ok").length;
  const Icon = loading ? RefreshCw : passed === probes.length && probes.length > 0 ? BadgeCheck : AlertTriangle;

  return <div className="analytics-management">
    <div className="module-toolbar"><div><span className="eyebrow">SYSTEM · DIAGNOSTICS</span><h2>System Health</h2><p>Live checks available to this authenticated administrator session.</p></div><button className="secondary-button" onClick={() => void runChecks()} disabled={loading}><RefreshCw size={15}/> {loading ? "Checking…" : "Run checks"}</button></div>
    <section className="panel-card analytics-group">
      <div className="panel-heading"><div><h3><Icon size={17}/> Diagnostic summary</h3><p>{loading ? "Running secure connectivity checks…" : passed + " of " + probes.length + " checks passed"}</p></div><span className="count-pill">{loading ? "CHECKING" : passed === probes.length ? "HEALTHY" : "ATTENTION"}</span></div>
      <div className="analytics-grid">{probes.map((probe) => {
        const ProbeIcon = probe.icon;
        return <article className="analytics-metric" key={probe.label}>
          <span className="analytics-metric-icon"><ProbeIcon size={17}/></span>
          <div><small>{probe.label}</small><strong>{probe.state === "ok" ? "Passed" : probe.state === "pending" ? "Checking" : "Failed"}</strong><small>{probe.detail}</small></div>
        </article>;
      })}</div>
      {error && <div className="module-error"><AlertTriangle size={15}/>{error}</div>}
      <div className="analytics-meta"><span><Clock3 size={14}/> Last checked: {checkedAt ? formatTime(checkedAt) : "Not checked yet"}</span><span><CheckCircle2 size={14}/> No synthetic uptime values</span></div>
    </section>
    <div className="module-error analytics-limitation"><AlertTriangle size={16}/><span><b>Monitoring boundary:</b> These checks verify Firebase configuration, the current admin session and one protected callable. They do not measure Cloud Functions uptime, Firestore latency, Storage health, push delivery, crash rates or background job queues. Those require dedicated server-side telemetry and monitoring endpoints.</span></div>
  </div>;
}
