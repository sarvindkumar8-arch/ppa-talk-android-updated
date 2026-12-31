import { useEffect, useMemo, useState } from "react";
import { AlertTriangle, CheckCircle2, Clock3, CreditCard, RefreshCw, Search, ShoppingBag, Wallet, Download } from "lucide-react";
import { loadAdminPayments, type AdminPaymentsData } from "./adminApi";

const money = (paise: number) => "₹" + (paise / 100).toLocaleString("en-IN", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const date = (value: number | null) => value ? new Date(value).toLocaleString("en-IN") : "—";
const csvCell = (value: unknown) => '"' + String(value ?? "").replace(/"/g, '""') + '"';
const downloadCsv = (filename: string, headers: string[], rows: unknown[][]) => {
  const csv = "\uFEFF" + [headers, ...rows].map(row => row.map(csvCell).join(",")).join("\r\n");
  const url = URL.createObjectURL(new Blob([csv], { type: "text/csv;charset=utf-8" }));
  const link = document.createElement("a"); link.href = url; link.download = filename;
  document.body.appendChild(link); link.click(); link.remove(); URL.revokeObjectURL(url);
};
const statusClass = (value: string) => /captured|paid|success/i.test(value) ? "payment-status good" : /refund|required|failed|error/i.test(value) ? "payment-status danger" : "payment-status pending";

export default function PaymentsManagement() {
  const [data, setData] = useState<AdminPaymentsData | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [query, setQuery] = useState("");
  const [kind, setKind] = useState<"all" | "coins" | "marketplace">("all");
  const [statusFilter, setStatusFilter] = useState("all");

  const refresh = async () => {
    setLoading(true); setError("");
    try { setData(await loadAdminPayments()); }
    catch (e) { setError(e instanceof Error ? e.message : "Could not load payment records."); }
    finally { setLoading(false); }
  };
  useEffect(() => { void refresh(); }, []);

  const coinOrders = useMemo(() => (data?.coinOrders ?? []).filter((o) =>
    [o.id,o.uid,o.paymentStatus,o.providerOrderId,o.providerPaymentId].join(" ").toLowerCase().includes(query.toLowerCase()) && (statusFilter === "all" || o.paymentStatus.toLowerCase() === statusFilter)), [data,query,statusFilter]);
  const marketplaceOrders = useMemo(() => (data?.marketplaceOrders ?? []).filter((o) =>
    [o.id,o.buyerId,o.sellerId,o.listingTitle,o.paymentStatus,o.orderStatus,o.providerOrderId,o.providerPaymentId].join(" ").toLowerCase().includes(query.toLowerCase()) && (statusFilter === "all" || o.paymentStatus.toLowerCase() === statusFilter || o.orderStatus.toLowerCase() === statusFilter)), [data,query,statusFilter]);
  const refundReview = (data?.coinOrders ?? []).filter(o => /refund_required/i.test(o.paymentStatus)).length +
    (data?.marketplaceOrders ?? []).filter(o => /refund_required/i.test(o.paymentStatus) || /payment_review/i.test(o.orderStatus)).length;
  const paidCount = (data?.coinOrders ?? []).filter(o => o.paymentStatus === "captured").length +
    (data?.marketplaceOrders ?? []).filter(o => o.paymentStatus === "captured" || o.orderStatus === "paid").length;

  return <div className="payments-management">
    <div className="module-toolbar"><div><span className="eyebrow">FINANCE · RECONCILIATION</span><h2>Payments</h2><p>Live Arena Coin purchases and Marketplace order records. Razorpay is reserved for Live Arena; Marketplace payments are currently disabled.</p></div>
      <button className="secondary-button" onClick={() => void refresh()} disabled={loading}><RefreshCw size={15}/> Refresh</button></div>
    {error && <div className="module-error"><AlertTriangle size={16}/>{error}</div>}
    <div className="payments-kpis">
      <article><span><CreditCard size={17}/> Coin orders</span><strong>{data?.coinOrderCount ?? "—"}</strong><small>Latest 100 shown</small></article>
      <article><span><ShoppingBag size={17}/> Marketplace orders</span><strong>{data?.marketplaceOrderCount ?? "—"}</strong><small>Latest 100 shown</small></article>
      <article><span><CheckCircle2 size={17}/> Paid / captured</span><strong>{data ? paidCount : "—"}</strong><small>Within loaded records</small></article>
      <article><span><AlertTriangle size={17}/> Needs refund review</span><strong>{data ? refundReview : "—"}</strong><small>Flagged in loaded records</small></article>
    </div>
    <div className="payments-controls">
      <div className="module-search"><Search size={15}/><input value={query} onChange={e=>setQuery(e.target.value)} placeholder="Search UID, order ID, payment ID or listing"/></div>
      <div className="filter-pills">
        <button className={kind==="all"?"active":""} onClick={()=>setKind("all")}>All</button>
        <button className={kind==="coins"?"active":""} onClick={()=>setKind("coins")}>Coin purchases</button>
        <button className={kind==="marketplace"?"active":""} onClick={()=>setKind("marketplace")}>Marketplace</button>
      </div>
      <select className="users-filter" value={statusFilter} onChange={e=>setStatusFilter(e.target.value)}>
        <option value="all">All statuses</option>
        {[...new Set([...(data?.coinOrders ?? []).map(o=>o.paymentStatus),...(data?.marketplaceOrders ?? []).flatMap(o=>[o.paymentStatus,o.orderStatus])])].sort().map(v=><option key={v} value={v.toLowerCase()}>{v}</option>)}
      </select>
      <button className="audit-export" type="button" disabled={!data} onClick={()=>{
        if(kind==="coins") downloadCsv("ppa-coin-payments.csv",["Order ID","UID","Coins","Amount INR","Currency","Provider","Mode","Payment Status","Provider Order ID","Provider Payment ID","Created At","Paid At"],coinOrders.map(o=>[o.id,o.uid,o.coins,o.amountRupees,o.currency,o.provider,o.providerMode,o.paymentStatus,o.providerOrderId,o.providerPaymentId,date(o.createdAt),date(o.paidAt)]));
        else if(kind==="marketplace") downloadCsv("ppa-marketplace-payments.csv",["Order ID","Listing ID","Listing","Buyer UID","Seller UID","Amount Paise","Currency","Fulfillment","Provider","Mode","Payment Status","Order Status","Provider Order ID","Provider Payment ID","Created At","Paid At"],marketplaceOrders.map(o=>[o.id,o.listingId,o.listingTitle,o.buyerId,o.sellerId,o.totalAmountPaise,o.currency,o.fulfillmentMethod,o.provider,o.providerMode,o.paymentStatus,o.orderStatus,o.providerOrderId,o.providerPaymentId,date(o.createdAt),date(o.paidAt)]));
        else downloadCsv("ppa-all-payments.csv",["Type","Order ID","User / Buyer UID","Seller UID","Description","Amount","Currency","Payment Status","Order Status","Provider Order ID","Provider Payment ID","Created At","Paid At"],[
          ...coinOrders.map(o=>["Coin",o.id,o.uid,"",o.coins+" coins",o.amountRupees,o.currency,o.paymentStatus,"",o.providerOrderId,o.providerPaymentId,date(o.createdAt),date(o.paidAt)]),
          ...marketplaceOrders.map(o=>["Marketplace",o.id,o.buyerId,o.sellerId,o.listingTitle,o.totalAmountPaise,o.currency,o.paymentStatus,o.orderStatus,o.providerOrderId,o.providerPaymentId,date(o.createdAt),date(o.paidAt)])
        ]);
      }}><Download size={14}/> Export CSV</button>
    </div>
    {loading && !data ? <div className="module-loading"><RefreshCw size={18}/> Loading payment records…</div> : <>
      {(kind==="all" || kind==="coins") && <section className="panel-card payments-panel">
        <div className="panel-heading"><div><h3><Wallet size={17}/> Live Arena Coin purchases</h3><p>{coinOrders.length} records shown · INR · Razorpay mode recorded per order</p></div></div>
        <div className="table-scroll"><table className="admin-data-table"><thead><tr><th>Order / User</th><th>Coins</th><th>Amount</th><th>Payment status</th><th>Provider IDs</th><th>Created / Paid</th></tr></thead>
          <tbody>{coinOrders.map(o=><tr key={o.id}><td><b>{o.id}</b><small>{o.uid}</small></td><td>{o.coins.toLocaleString("en-IN")}</td><td>{money(o.amountRupees*100)}</td><td><span className={statusClass(o.paymentStatus)}>{o.paymentStatus}</span><small>{o.provider} · {o.providerMode}</small></td><td><small>Order: {o.providerOrderId || "—"}</small><small>Payment: {o.providerPaymentId || "—"}</small></td><td><small>{date(o.createdAt)}</small><small>Paid: {date(o.paidAt)}</small></td></tr>)}
          {!coinOrders.length && <tr><td colSpan={6} className="empty-cell">{loading?"Refreshing…":"No matching Coin orders."}</td></tr>}</tbody></table></div>
        {data?.coinOrdersMayBePartial && <p className="partial-note"><Clock3 size={13}/> Showing latest 100 of {data.coinOrderCount} Coin orders.</p>}
      </section>}
      {(kind==="all" || kind==="marketplace") && <section className="panel-card payments-panel">
        <div className="panel-heading"><div><h3><ShoppingBag size={17}/> Marketplace orders</h3><p>{marketplaceOrders.length} records shown · payment and order states are separate · no payment provider enabled</p></div></div>
        <div className="table-scroll"><table className="admin-data-table"><thead><tr><th>Order / Listing</th><th>Buyer / Seller</th><th>Amount</th><th>Payment / Order</th><th>Historical provider reference</th><th>Created / Paid</th></tr></thead>
          <tbody>{marketplaceOrders.map(o=><tr key={o.id}><td><b>{o.listingTitle}</b><small>{o.id} · {o.listingId}</small></td><td><small>Buyer: {o.buyerId}</small><small>Seller: {o.sellerId}</small></td><td>{money(o.totalAmountPaise)}</td><td><span className={statusClass(o.paymentStatus)}>{o.paymentStatus}</span><small>Order: {o.orderStatus}</small><small>{o.fulfillmentMethod}</small></td><td><small>Order: {o.providerOrderId || "—"}</small><small>Payment: {o.providerPaymentId || "—"}</small></td><td><small>{date(o.createdAt)}</small><small>Paid: {date(o.paidAt)}</small></td></tr>)}
          {!marketplaceOrders.length && <tr><td colSpan={6} className="empty-cell">{loading?"Refreshing…":"No matching Marketplace orders."}</td></tr>}</tbody></table></div>
        {data?.marketplaceOrdersMayBePartial && <p className="partial-note"><Clock3 size={13}/> Showing latest 100 of {data.marketplaceOrderCount} Marketplace orders.</p>}
      </section>}
      <p className="payments-footnote">Read-only reconciliation. Razorpay is used only for Live Arena Coin purchases. Marketplace online checkout is disabled until a separate payment provider is selected and approved; historical provider references, if present, do not mean Marketplace Razorpay checkout is active.</p>
    </>}
  </div>;
}
