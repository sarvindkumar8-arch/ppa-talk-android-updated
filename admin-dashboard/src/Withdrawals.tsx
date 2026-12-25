import { useCallback, useEffect, useState } from "react";
import { ArrowDownLeft, Check, Download, RefreshCw, Search, Wallet, X } from "lucide-react";
import { loadCreatorWithdrawals, reviewCreatorWithdrawal, type CreatorWithdrawal } from "./adminApi";

export default function Withdrawals() {
  const [requests, setRequests] = useState<CreatorWithdrawal[]>([]);
  const [reasons, setReasons] = useState<Record<string, string>>({});
  const [references, setReferences] = useState<Record<string, string>>({});
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState("");
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");
  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState("all");
  const refresh = useCallback(async () => {
    setLoading(true); setError("");
    try { setRequests(await loadCreatorWithdrawals()); }
    catch (cause) { setError(cause instanceof Error ? cause.message : "Unable to load withdrawal requests."); }
    finally { setLoading(false); }
  }, []);
  useEffect(() => { void refresh(); }, [refresh]);
  const act = async (item: CreatorWithdrawal, decision: "approve" | "reject" | "mark_paid") => {
    const reason = (reasons[item.id] || "").trim(), transferReference = (references[item.id] || "").trim();
    if (reason.length < 10 || reason.length > 500) { setError("Action reason must be 10–500 characters."); return; }
    if (decision === "mark_paid" && (transferReference.length < 4 || transferReference.length > 100)) { setError("Enter the bank/UPI transfer reference before marking paid."); return; }
    setBusy(item.id); setError(""); setMessage("");
    try {
      await reviewCreatorWithdrawal({ requestId: item.id, decision, reason, ...(decision === "mark_paid" ? { transferReference } : {}) });
      setMessage(decision === "reject" ? "Withdrawal rejected and Diamonds refunded." : decision === "approve" ? "Withdrawal approved. Complete the external payout, then record its transfer reference." : "Withdrawal marked paid.");
      setReasons((old) => ({ ...old, [item.id]: "" })); await refresh();
    } catch (cause) { setError(cause instanceof Error ? cause.message : "Unable to update withdrawal."); }
    finally { setBusy(""); }
  };
  const money = (paise: number) => "₹" + (paise / 100).toLocaleString("en-IN", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
  const date = (value: number | null) => value == null ? "—" : new Intl.DateTimeFormat("en-IN", { dateStyle: "medium", timeStyle: "short" }).format(new Date(value));
  const filteredRequests = requests.filter((item) => {
    const term = search.trim().toLowerCase();
    const matchesStatus = statusFilter === "all" || item.status === statusFilter;
    const matchesSearch = !term || [item.id, item.uid, item.status, item.payoutMethod, String(item.diamonds), money(item.amountPaise)].some((value) => value.toLowerCase().includes(term));
    return matchesStatus && matchesSearch;
  });
  const exportCsv = () => {
    const cell = (value: unknown) => '"' + String(value ?? "").replace(/"/g, '""') + '"';
    const rows = [
      ["Request ID", "Creator UID", "Diamonds", "Amount INR", "Rate per Diamond INR", "Fee INR", "Payout Method", "Status", "Requested At", "Reviewed At", "Paid At", "Transfer Reference"],
      ...filteredRequests.map((item) => [item.id, item.uid, item.diamonds, (item.amountPaise / 100).toFixed(2), (item.paisePerDiamond / 100).toFixed(2), (item.feePaise / 100).toFixed(2), item.payoutMethod, item.status, date(item.createdAt), date(item.reviewedAt), date(item.paidAt), item.transferReference || ""])
    ];
    const csv = "\uFEFF" + rows.map((row) => row.map(cell).join(",")).join("\r\n");
    const url = URL.createObjectURL(new Blob([csv], { type: "text/csv;charset=utf-8" }));
    const anchor = document.createElement("a");
    anchor.href = url;
    anchor.download = "ppa-connect-withdrawals.csv";
    anchor.click();
    URL.revokeObjectURL(url);
  };

  return <section className="panel-card operations-panel">
    <div className="panel-heading"><div><h3>Creator Diamond withdrawals</h3><p>Finance-only payout data · latest 100 requests · approved KYC required.</p></div><button className="audit-refresh" type="button" onClick={() => void refresh()} disabled={loading} aria-label="Refresh withdrawals"><RefreshCw size={15} /></button></div>
    <div className="finance-safety-note"><Wallet size={16} /> Diamonds are held on submission. Rejection refunds them. Approval is not payment: record the external bank/UPI transfer reference after payout. No extra fee is deducted.</div>
    {error && <p className="admin-feedback error" role="alert">{error}</p>}{message && <p className="admin-feedback success" role="status">{message}</p>}
    <div className="audit-toolbar">
      <label className="audit-search"><Search size={15} /><input value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Search request ID, creator UID, status…" /></label>
      <select value={statusFilter} onChange={(event) => setStatusFilter(event.target.value)} aria-label="Filter withdrawal status">
        <option value="all">All statuses</option><option value="pending">Pending</option><option value="approved">Approved</option><option value="paid">Paid</option><option value="rejected">Rejected</option>
      </select>
      <button type="button" className="audit-export" onClick={exportCsv} disabled={filteredRequests.length === 0}><Download size={15} /> Export CSV</button>
      <span className="audit-count">{filteredRequests.length} of {requests.length} requests</span>
    </div>
    {loading ? <p className="audit-empty">Loading withdrawals…</p> : requests.length === 0 ? <p className="audit-empty"><ArrowDownLeft size={17} /> No creator withdrawal requests found.</p> : filteredRequests.length === 0 ? <p className="audit-empty">No withdrawals match these filters.</p> :
      <div className="withdrawal-list">{filteredRequests.map((item) => <article className="withdrawal-card" key={item.id}>
        <div className="withdrawal-card-top"><div><strong>{money(item.amountPaise)}</strong><small>{item.diamonds.toLocaleString("en-IN")} Diamonds · ₹{(item.paisePerDiamond / 100).toFixed(2)} per Diamond</small></div><span className={"finance-status " + item.status}>{item.status.replace("_", " ")}</span></div>
        <div className="withdrawal-meta"><span>Creator UID: <b>{item.uid}</b></span><span>Requested: <b>{date(item.createdAt)}</b></span><span>Fee: <b>{money(item.feePaise)}</b></span></div>
        <div className="payout-destination"><b>{item.payoutMethod === "upi" ? "UPI payout" : "Bank transfer"}</b>
          {item.payoutMethod === "upi" ? <span>{item.payoutDetails.upiId || "—"}</span> : <><span>Account holder: {item.payoutDetails.accountHolderName || "—"}</span><span>Bank: {item.payoutDetails.bankName || "—"} · IFSC: {item.payoutDetails.ifsc || "—"}</span><span>Account number: {item.payoutDetails.accountNumber || "—"}</span></>}
        </div>
        {item.status === "pending" && <div className="withdrawal-actions"><label htmlFor={"withdraw-reason-" + item.id}>Approval/rejection reason</label><textarea id={"withdraw-reason-" + item.id} rows={2} maxLength={500} value={reasons[item.id] || ""} onChange={(event) => setReasons((old) => ({ ...old, [item.id]: event.target.value }))} placeholder="10–500 characters." /><div className="finance-review-actions"><button type="button" className="finance-reject" disabled={busy === item.id} onClick={() => void act(item, "reject")}><X size={14} /> Reject & refund</button><button type="button" className="finance-approve" disabled={busy === item.id} onClick={() => void act(item, "approve")}><Check size={14} /> Approve payout</button></div></div>}
        {item.status === "approved" && <div className="withdrawal-actions"><label htmlFor={"paid-reference-" + item.id}>Bank/UPI transfer reference (UTR)</label><input id={"paid-reference-" + item.id} value={references[item.id] || ""} onChange={(event) => setReferences((old) => ({ ...old, [item.id]: event.target.value }))} placeholder="Enter transfer reference" /><label htmlFor={"paid-reason-" + item.id}>Payment confirmation note</label><textarea id={"paid-reason-" + item.id} rows={2} maxLength={500} value={reasons[item.id] || ""} onChange={(event) => setReasons((old) => ({ ...old, [item.id]: event.target.value }))} placeholder="Confirm payout details." /><div className="finance-review-actions"><button type="button" className="finance-approve" disabled={busy === item.id} onClick={() => void act(item, "mark_paid")}>Mark as paid</button></div></div>}
        {["rejected", "paid"].includes(item.status) && <div className="finance-reviewed"><span>{item.status === "paid" ? "Paid" : "Rejected"} · {date(item.paidAt || item.reviewedAt)}</span>{item.transferReference && <b>Transfer ref: {item.transferReference}</b>}{item.reviewReason && <p>{item.reviewReason}</p>}</div>}
      </article>)}</div>}
  </section>;
}
