import { useMemo } from "react";
import { auth, firebaseConfigured } from "./firebase";
import { ShieldCheck, LockKeyhole, Server, Globe, UserRound, Info } from "lucide-react";

export default function SettingsManagement() {
  const details = useMemo(() => {
    const env = import.meta.env;
    return [
      { label: "Firebase project", value: env.VITE_FIREBASE_PROJECT_ID || "Not configured" },
      { label: "Authentication domain", value: env.VITE_FIREBASE_AUTH_DOMAIN || "Not configured" },
      { label: "Firebase app ID", value: env.VITE_FIREBASE_APP_ID ? "Configured (hidden)" : "Not configured" },
      { label: "Functions region", value: "asia-south1" },
      { label: "Admin session", value: auth?.currentUser ? "Signed in" : "No active Firebase user" },
      { label: "Admin identity", value: auth?.currentUser?.email || "Unavailable" },
    ];
  }, []);

  const checks = [
    { label: "Firebase web configuration", ok: firebaseConfigured, detail: firebaseConfigured ? "Required public web config values are present." : "One or more required VITE_FIREBASE values are missing." },
    { label: "Authenticated session", ok: Boolean(auth?.currentUser), detail: auth?.currentUser ? "Firebase Authentication has an active user." : "No authenticated user is available in this session." },
    { label: "Server-side authorization", ok: true, detail: "Administrative permissions must continue to be enforced by protected Cloud Functions; this screen does not grant roles." },
    { label: "Audit history", ok: true, detail: "Admin actions are reviewed in Admin Management → audit history." },
  ];

  return <section className="settings-management">
    <article className="panel-card">
      <div className="panel-heading"><div><h3>Platform configuration</h3><p>Read-only environment and session information.</p></div><Server size={20} /></div>
      <div className="settings-grid">{details.map((item) => <div className="settings-item" key={item.label}><span>{item.label}</span><strong>{item.value}</strong></div>)}</div>
    </article>
    <article className="panel-card settings-security">
      <div className="panel-heading"><div><h3>Security & access policy</h3><p>Current dashboard guardrails and configuration checks.</p></div><ShieldCheck size={20} /></div>
      <div className="settings-checks">{checks.map((item) => <div className="settings-check" key={item.label}><span className={item.ok ? "settings-check-icon good" : "settings-check-icon bad"}>{item.ok ? "✓" : "!"}</span><div><strong>{item.label}</strong><p>{item.detail}</p></div></div>)}</div>
      <div className="settings-notice"><LockKeyhole size={17} /><p><b>Protected settings</b><br />Role changes, payment rules, withdrawal rates and other sensitive platform values are not editable from this page. They require dedicated server-validated workflows and an audit record.</p></div>
    </article>
    <article className="panel-card">
      <div className="panel-heading"><div><h3>Configuration boundaries</h3><p>Values intentionally not exposed in the browser.</p></div><Info size={20} /></div>
      <div className="settings-boundaries"><div><Globe size={17} /><span>Secret keys and service-account credentials</span><b>Never displayed</b></div><div><UserRound size={17} /><span>Role and privilege assignments</span><b>Admin Management only</b></div><div><LockKeyhole size={17} /><span>Financial and payout policy</span><b>Server-controlled</b></div></div>
    </article>
  </section>;
}
