import { useEffect, useMemo, useState } from "react";
import { Gift, Gem, RefreshCw, Search, Wallet, ArrowUpRight, Download } from "lucide-react";
import { loadGiftsAndDiamonds, type GiftsAndDiamondsData } from "./adminApi";
import FinancialAdjustments from "./FinancialAdjustments";

type Tab = "transactions" | "catalogue" | "wallets";
const fmt = (n: number) => n.toLocaleString("en-IN");
const when = (n: number | null) => n ? new Date(n).toLocaleString("en-IN", { dateStyle: "medium", timeStyle: "short" }) : "—";
const short = (s: string) => s ? s.length > 20 ? s.slice(0, 9) + "…" + s.slice(-5) : s : "—";
const csvCell = (value: unknown) => '"' + String(value ?? "").replace(/"/g, '""') + '"';
const downloadCsv = (filename: string, headers: string[], rows: unknown[][]) => {
  const csv = "\uFEFF" + [headers, ...rows].map(row => row.map(csvCell).join(",")).join("\r\n");
  const url = URL.createObjectURL(new Blob([csv], { type: "text/csv;charset=utf-8" }));
  const link = document.createElement("a"); link.href = url; link.download = filename;
  document.body.appendChild(link); link.click(); link.remove(); URL.revokeObjectURL(url);
};

export default function GiftsDiamondsManagement() {
  const [data, setData] = useState<GiftsAndDiamondsData | null>(null);
  const [tab, setTab] = useState<Tab>("transactions");
  const [query, setQuery] = useState("");
  const [catalogueStatus, setCatalogueStatus] = useState<"all" | "active" | "inactive">("all");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  async function refresh() {
    setLoading(true); setError("");
    try { setData(await loadGiftsAndDiamonds()); }
    catch (e) { setError(e instanceof Error ? e.message : "Unable to load Gifts & Diamonds."); }
    finally { setLoading(false); }
  }
  useEffect(() => { void refresh(); }, []);
  const transactions = useMemo(() => {
    const q = query.trim().toLowerCase();
    return (data?.transactions || []).filter(x => !q || [x.giftName,x.giftId,x.senderUid,x.receiverUid,x.roomId,x.battleId].some(v => v.toLowerCase().includes(q)));
  }, [data, query]);
  const catalogue = useMemo(() => {
    const q = query.trim().toLowerCase();
    return (data?.gifts || []).filter(x => (!q || [x.name,x.id].some(v => v.toLowerCase().includes(q))) &&
      (catalogueStatus === "all" || (catalogueStatus === "active" ? x.active : !x.active)));
  }, [data, query, catalogueStatus]);
  const wallets = useMemo(() => {
    const q = query.trim().toLowerCase();
    return (data?.wallets || []).filter(x => !q || x.name.toLowerCase().includes(q) || x.uid.toLowerCase().includes(q));
  }, [data, query]);
  return <div className="gifts-diamonds-management">
    <section className="panel-card gifts-overview">
      <div className="panel-heading"><div><h3>Gifts & Diamonds</h3><p>Live Arena gift catalogue, completed gift activity and creator wallet snapshot.</p></div>
        <button className="audit-refresh" type="button" onClick={() => void refresh()} disabled={loading} aria-label="Refresh Gifts and Diamonds"><RefreshCw size={15}/></button>
      </div>
      <div className="gifts-kpis">
        <div><Gift size={18}/><b>{fmt(data?.gifts.length || 0)}</b><span>Catalogue items</span></div>
        <div><Gem size={18}/><b>{fmt(data?.gifts.filter(x=>x.active).length || 0)}</b><span>Active gifts</span></div>
        <div><Wallet size={18}/><b>{fmt(data?.walletCount || 0)}</b><span>Wallet accounts</span></div>
        <div><ArrowUpRight size={18}/><b>{fmt(data?.transactionCountReturned || 0)}</b><span>Recent transactions</span></div>
      </div>
    </section>
    <section className="panel-card gifts-data-panel">
      <div className="community-toolbar">
        <label className="feed-search"><Search size={16}/><input value={query} onChange={e=>setQuery(e.target.value)} placeholder="Search gift, user UID, creator, room or battle"/></label>
        {tab === "catalogue" && <select className="feed-filter-select" value={catalogueStatus} onChange={e=>setCatalogueStatus(e.target.value as typeof catalogueStatus)}><option value="all">All gifts</option><option value="active">Active</option><option value="inactive">Inactive</option></select>}
        <button className="audit-export" type="button" disabled={!data} onClick={() => {
          if (tab === "transactions") downloadCsv("ppa-gift-transactions.csv", ["Transaction ID","Gift","Gift ID","Quantity","Coins","Diamonds","Sender UID","Creator UID","Room ID","Battle ID","Created At"], transactions.map(x=>[x.id,x.giftName,x.giftId,x.quantity,x.coins,x.diamonds,x.senderUid,x.receiverUid,x.roomId,x.battleId,when(x.createdAt)]));
          else if (tab === "catalogue") downloadCsv("ppa-gift-catalogue.csv", ["Gift ID","Gift Name","Coin Price","Status"], catalogue.map(x=>[x.id,x.name,x.coinPrice,x.active?"Active":"Inactive"]));
          else downloadCsv("ppa-creator-wallet-snapshot.csv", ["UID","Creator","Coins","Diamonds"], wallets.map(x=>[x.uid,x.name,x.coins,x.diamonds]));
        }}><Download size={14}/> Export CSV</button>
      </div>
      {data && <p className="users-footnote">Showing {tab==="transactions"?transactions.length:tab==="catalogue"?catalogue.length:wallets.length} {tab} records in the current view.</p>}
      <div className="community-tabs">
        {(["transactions","catalogue","wallets"] as Tab[]).map(t=><button key={t} className={tab===t?"selected":""} onClick={()=>setTab(t)}>{t==="transactions"?"Gift transactions":t==="catalogue"?"Gift catalogue":"Creator wallets"}</button>)}
      </div>
      {error && <div className="users-alert error">{error}</div>}
      {loading ? <p className="users-empty">Loading finance records…</p> : !data ? <p className="users-empty">No finance data available.</p> :
        tab==="transactions" ? transactions.length===0 ? <p className="users-empty">No matching gift transactions.</p> :
        <div className="gift-transaction-list">{transactions.map(x=><article className="gift-transaction-card" key={x.id}>
          <div className="gift-transaction-top"><b><Gift size={14}/>{x.giftName} × {fmt(x.quantity)}</b><span>{when(x.createdAt)}</span></div>
          <div className="gift-transaction-values"><strong>{fmt(x.coins)} Coins spent</strong><strong>{fmt(x.diamonds)} Diamonds earned</strong></div>
          <div className="gift-transaction-meta"><span>Sender <code>{short(x.senderUid)}</code></span><span>Creator <code>{short(x.receiverUid)}</code></span>{x.roomId&&<span>Room <code>{short(x.roomId)}</code></span>}{x.battleId&&<span>Battle <code>{short(x.battleId)}</code></span>}</div>
          <small>Transaction {x.id}</small>
        </article>)}</div>
        : tab==="catalogue" ? catalogue.length===0 ? <p className="users-empty">No matching catalogue items.</p> : <div className="gift-catalogue-grid">{catalogue.map(x=><article key={x.id} className="gift-catalogue-card"><div><Gift size={17}/><b>{x.name}</b></div><strong>{fmt(x.coinPrice)} Coins</strong><span className={"community-status "+(x.active?"active":"inactive")}>{x.active?"Active":"Inactive"}</span><small>ID: {x.id}</small></article>)}</div>
        : wallets.length===0 ? <p className="users-empty">No matching creator wallets.</p> :
        <div className="gift-wallet-list">{wallets.map(x=><article key={x.uid} className="gift-wallet-row"><div><b>{x.name}</b><small>{x.uid}</small></div><span>{fmt(x.coins)} Coins</span><strong><Gem size={14}/>{fmt(x.diamonds)} Diamonds</strong></article>)}</div>}
      {data && <p className="users-footnote">Showing up to 100 newest gift transactions and top 50 wallets. {data.transactionsMayBePartial?"Transaction history is a recent sample. ":""}{data.walletsMayBePartial?"Wallet list is a top-balance sample, not a complete export. ":""}No wallet data is changed by this screen.</p>}
    </section>
    <div className="gifts-adjustments-heading"><h3>Coin & Diamond balance corrections</h3><p>All balance corrections use independent two-person approval.</p></div>
    <FinancialAdjustments/>
  </div>;
}
