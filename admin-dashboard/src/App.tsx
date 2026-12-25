import { useEffect, useState } from "react";
import AdminAccess from "./AdminAccess";
import { useAdminSession, type AdminRole } from "./useAdminSession";
import {
  Activity, ArrowDownLeft, ArrowUpRight, BadgeCheck, Bell, Blocks, ChartNoAxesCombined,
  ChevronDown, CircleDollarSign, CreditCard, Film, Flag, Gift, Handshake,
  LayoutDashboard, Megaphone, Menu, MessageSquare, Radio, Settings,
  ShieldCheck, Swords, Users, Wallet, X
} from "lucide-react";

type Module = { name: string; group: string; icon: typeof LayoutDashboard; description: string };
const modules: Module[] = [
  { name: "Overview", group: "Workspace", icon: LayoutDashboard, description: "Platform health, growth and operational snapshot." },
  { name: "Users", group: "Community", icon: Users, description: "Accounts, profile status, access and account support." },
  { name: "Feed & Posts", group: "Community", icon: MessageSquare, description: "Posts, comments, reactions and content visibility." },
  { name: "Friends & Groups", group: "Community", icon: Handshake, description: "Friend connections, group membership and reports." },
  { name: "Stories & Reels", group: "Community", icon: Film, description: "Stories, Reels, creator content and safety review." },
  { name: "Live Arena", group: "Engagement", icon: Radio, description: "Live rooms, guests, audience moderation and sessions." },
  { name: "Battles & Debates", group: "Engagement", icon: Swords, description: "Battle sessions, debate rooms and results." },
  { name: "Coins & Wallet", group: "Finance", icon: Wallet, description: "Coin balances, wallet ledger and adjustment requests." },
  { name: "Gifts & Diamonds", group: "Finance", icon: Gift, description: "Gift catalogue, Diamond earnings and creator balances." },
  { name: "Withdrawals", group: "Finance", icon: ArrowDownLeft, description: "Creator withdrawal requests, payout status and finance review." },
  { name: "KYC Review", group: "Trust & Safety", icon: BadgeCheck, description: "Legal identity, age, bank and UPI document verification." },
  { name: "Payments", group: "Finance", icon: CreditCard, description: "Payment status, refunds, reconciliation and disputes." },
  { name: "Ads & Campaigns", group: "Growth", icon: Megaphone, description: "Ad placements, campaigns and delivery reporting." },
  { name: "Notifications", group: "Growth", icon: Bell, description: "Push announcements and in-app communication." },
  { name: "Reports & Safety", group: "Trust & Safety", icon: Flag, description: "User reports, complaints, appeals and enforcement." },
  { name: "Analytics", group: "Insights", icon: ChartNoAxesCombined, description: "Audience, retention, creator and revenue insights." },
  { name: "System Health", group: "System", icon: Activity, description: "Service status, backend jobs and operational alerts." },
  { name: "Admin Management", group: "System", icon: ShieldCheck, description: "Admin accounts, scoped roles and audit history." },
  { name: "Settings", group: "System", icon: Settings, description: "Platform configuration and administrative policies." }
];

const stats = [
  { label: "Total users", value: "—", note: "Awaiting secure API", icon: Users, tone: "blue" },
  { label: "Live rooms", value: "—", note: "Awaiting secure API", icon: Radio, tone: "purple" },
  { label: "Pending KYC", value: "—", note: "Awaiting secure API", icon: BadgeCheck, tone: "amber" },
  { label: "Withdrawal queue", value: "—", note: "Awaiting secure API", icon: ArrowDownLeft, tone: "green" }
];

const roleModules: Record<AdminRole, string[]> = {
  super_admin: modules.map((item) => item.name),
  finance: ["Overview", "Coins & Wallet", "Gifts & Diamonds", "Withdrawals", "Payments", "Analytics"],
  kyc: ["Overview", "KYC Review"],
  moderation: ["Overview", "Users", "Feed & Posts", "Friends & Groups", "Stories & Reels", "Live Arena", "Battles & Debates", "Reports & Safety"]
};

export default function App() {
  const session = useAdminSession();
  const [active, setActive] = useState("Overview");
  const [mobileOpen, setMobileOpen] = useState(false);
  const allowedNames = session.role ? roleModules[session.role] : [];
  const visibleModules = modules.filter((item) => allowedNames.includes(item.name));
  const current = modules.find((item) => item.name === active) ?? modules[0];

  useEffect(() => {
    if (session.state === "allowed" && !allowedNames.includes(active)) setActive("Overview");
  }, [session.state, session.role, active]);

  const choose = (name: string) => {
    setActive(name);
    setMobileOpen(false);
  };

  if (session.state === "checking") return <main className="access-screen"><div className="access-loading">Checking administrator access…</div></main>;
  if (session.state === "unconfigured") return <AdminAccess mode="unconfigured" />;
  if (session.state === "signed_out") return <AdminAccess mode="login" onLogin={session.login} />;
  if (session.state === "denied") return <AdminAccess mode="denied" onLogout={session.logout} />;

  return (
    <div className="app-shell">
      {mobileOpen && <button className="mobile-scrim" aria-label="Close navigation" onClick={() => setMobileOpen(false)} />}
      <aside className={`sidebar ${mobileOpen ? "sidebar-open" : ""}`}>
        <div className="brand">
          <div className="brand-mark">P</div>
          <div><strong>PPA CONNECT</strong><span>ADMIN CONSOLE</span></div>
          <button className="icon-button sidebar-close" onClick={() => setMobileOpen(false)} aria-label="Close menu"><X size={18} /></button>
        </div>
        <div className="workspace-chip"><span className="status-dot" /> Platform workspace <ChevronDown size={14} /></div>
        <div className="nav-caption">MAIN MENU</div>
        <nav className="nav-list" aria-label="Admin modules">
          {visibleModules.map((item) => {
            const Icon = item.icon;
            return <button key={item.name} className={`nav-item ${active === item.name ? "active" : ""}`} onClick={() => choose(item.name)}>
              <Icon size={17} strokeWidth={1.8} /><span>{item.name}</span>{item.name === "Reports & Safety" && <i className="nav-pip" />}
            </button>;
          })}
        </nav>
        <div className="sidebar-bottom">
          <div className="security-note"><ShieldCheck size={17} /><div><b>Protected workspace</b><span>Role-scoped navigation</span></div></div>
          <div className="sidebar-foot">PPA CONNECT · ADMIN PREVIEW</div>
        </div>
      </aside>

      <main className="main-area">
        <header className="topbar">
          <div className="topbar-left">
            <button className="icon-button mobile-menu" onClick={() => setMobileOpen(true)} aria-label="Open menu"><Menu size={20} /></button>
            <div className="crumb">Workspace <span>/</span> <b>{active}</b></div>
          </div>
          <div className="topbar-right">
            <div className="environment"><span className="status-dot" /> Admin session active</div>
            <button className="icon-button notification-button" aria-label="Notifications"><Bell size={18} /><i /></button>
            <div className="profile-chip"><div className="avatar">PA</div><div><b>{session.user?.email || "Admin"}</b><span>{session.role?.replace("_", " ")}</span></div><button className="logout-button" onClick={() => void session.logout()}>Sign out</button></div>
          </div>
        </header>

        <div className="page-content">
          <section className="welcome-row">
            <div>
              <div className="eyebrow">PPA CONNECT / CONTROL CENTER</div>
              <h1>{active === "Overview" ? "Platform overview" : active}</h1>
              <p>{active === "Overview" ? "A unified view of your community, creators and platform operations." : current.description}</p>
            </div>
            <div className="date-pill"><Activity size={15} /> Live data connection pending</div>
          </section>

          {active === "Overview" ? <>
            <section className="hero-card">
              <div className="hero-copy">
                <span className="hero-label"><Blocks size={14} /> PLATFORM COMMAND CENTER</span>
                <h2>Everything happening across<br /><em>PPA CONNECT.</em></h2>
                <p>One secure workspace for community, creators, finance and platform safety.</p>
                <button className="hero-button" onClick={() => choose(visibleModules[1]?.name ?? "Overview")}>Open management <ArrowUpRight size={16} /></button>
              </div>
              <div className="hero-art" aria-hidden="true">
                <div className="orbit orbit-one" /><div className="orbit orbit-two" />
                <div className="hero-core"><span>PPA</span><b>CONNECT</b><small>ADMIN</small></div>
                <div className="float-card float-users"><Users size={17} /><span>Community</span></div>
                <div className="float-card float-live"><Radio size={17} /><span>Live Arena</span></div>
                <div className="float-card float-wallet"><CircleDollarSign size={17} /><span>Finance</span></div>
              </div>
            </section>

            <div className="section-heading"><div><h3>Platform snapshot</h3><p>Numbers will appear after secure Firebase APIs are connected.</p></div><span className="muted-tag">NO MOCK DATA</span></div>
            <section className="stats-grid">
              {stats.map((item) => { const Icon = item.icon; return <article className="stat-card" key={item.label}>
                <div className={`stat-icon ${item.tone}`}><Icon size={19} /></div>
                <div className="stat-label">{item.label}</div><div className="stat-value">{item.value}</div><div className="stat-note">{item.note}</div>
              </article>; })}
            </section>

            <section className="lower-grid">
              <article className="panel-card modules-panel">
                <div className="panel-heading"><div><h3>Management modules</h3><p>Choose an area to manage.</p></div><span className="count-pill">{visibleModules.length} modules</span></div>
                <div className="quick-grid">
                  {visibleModules.filter((item) => item.name !== "Overview").slice(0, 6).map((item) => { const Icon = item.icon; return <button className="quick-module" key={item.name} onClick={() => choose(item.name)}><span><Icon size={18} /></span><b>{item.name}</b><ArrowUpRight size={14} /></button>; })}
                </div>
              </article>
              <article className="panel-card security-panel">
                <div className="panel-heading"><div><h3>Security foundations</h3><p>Required before live operations.</p></div><ShieldCheck size={20} /></div>
                <div className="security-list">
                  <div><span className="check-mark">1</span><p><b>Server-side permissions</b><small>Every action checked against admin role.</small></p></div>
                  <div><span className="check-mark">2</span><p><b>Audit trail</b><small>Actor, target, reason and timestamp.</small></p></div>
                  <div><span className="check-mark">3</span><p><b>Two-person money approvals</b><small>Requester cannot approve own adjustment.</small></p></div>
                </div>
              </article>
            </section>
          </> : <section className="module-placeholder panel-card">
            <div className="placeholder-icon"><current.icon size={25} /></div>
            <span className="eyebrow">{current.group.toUpperCase()}</span>
            <h2>{active}</h2>
            <p>{current.description}</p>
            <div className="connection-state"><span className="status-dot" /> Secure backend connection has not been enabled for this module.</div>
            <div className="placeholder-rule">This area will load real platform records only after role-protected Firebase APIs are implemented and verified.</div>
            <button className="secondary-button" onClick={() => choose("Overview")}>Back to overview</button>
          </section>}

          <footer className="page-footer"><span>© PPA CONNECT</span><span>Secure administration · Build in progress</span></footer>
        </div>
      </main>
    </div>
  );
}