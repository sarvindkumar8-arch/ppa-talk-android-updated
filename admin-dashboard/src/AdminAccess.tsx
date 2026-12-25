import { useState, type FormEvent } from "react";
import { LockKeyhole, ShieldCheck } from "lucide-react";
import type { AdminRole } from "./useAdminSession";

type Props = {
  mode: "login" | "denied" | "unconfigured";
  onLogin?: (email: string, password: string) => Promise<void>;
  onLogout?: () => Promise<void>;
  role?: AdminRole | null;
};

export default function AdminAccess({ mode, onLogin, onLogout, role }: Props) {
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (!onLogin) return;
    setBusy(true);
    setError("");
    try {
      await onLogin(email, password);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Sign-in failed. Please try again.");
    } finally {
      setBusy(false);
    }
  };

  return <main className="access-screen">
    <section className="access-card">
      <div className="access-brand"><span>P</span><div><b>PPA CONNECT</b><small>ADMIN CONSOLE</small></div></div>
      <div className="access-icon"><ShieldCheck size={25} /></div>
      {mode === "login" ? <>
        <h1>Admin sign in</h1>
        <p>Use an approved administrator account to continue.</p>
        <form className="access-form" onSubmit={submit}>
          <label htmlFor="admin-email">Email address</label>
          <input id="admin-email" type="email" autoComplete="username" value={email} onChange={(event) => setEmail(event.target.value)} required />
          <label htmlFor="admin-password">Password</label>
          <input id="admin-password" type="password" autoComplete="current-password" value={password} onChange={(event) => setPassword(event.target.value)} required />
          {error && <div className="access-error" role="alert">{error}</div>}
          <button type="submit" disabled={busy}>{busy ? "Signing in…" : "Sign in securely"}</button>
        </form>
        <small className="access-foot"><LockKeyhole size={13} /> Admin access is controlled by server-issued Firebase claims.</small>
      </> : mode === "denied" ? <>
        <h1>Access not authorized</h1>
        <p>This account does not have an approved PPA CONNECT admin role. Ask a Super Admin to provision access.</p>
        <button className="access-secondary" onClick={() => void onLogout?.()}>Sign out</button>
      </> : <>
        <h1>Firebase setup required</h1>
        <p>Add the Firebase Web App configuration to the dashboard environment before enabling administrator sign-in.</p>
        <div className="env-help">Configure VITE_FIREBASE_API_KEY, VITE_FIREBASE_AUTH_DOMAIN, VITE_FIREBASE_PROJECT_ID and VITE_FIREBASE_APP_ID.</div>
      </>}
      {role && <small className="access-foot">Current role: {role.replace("_", " ")}</small>}
    </section>
  </main>;
}
