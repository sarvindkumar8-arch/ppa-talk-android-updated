import { useCallback, useEffect, useState, type FormEvent } from "react";
import { Check, Clock3, RefreshCw, ShieldCheck, Wallet, X } from "lucide-react";
import { auth } from "./firebase";
import {
  createFinancialAdjustmentRequest,
  loadFinancialAdjustmentRequests,
  reviewFinancialAdjustmentRequest,
  type FinancialAdjustmentRequest
} from "./adminApi";

export default function FinancialAdjustments() {
  const [targetUid, setTargetUid] = useState("");
  const [currency, setCurrency] = useState<"coin" | "diamond">("coin");
  const [delta, setDelta] = useState("");
  const [reason, setReason] = useState("");
  const [requests, setRequests] = useState<FinancialAdjustmentRequest[]>([]);
  const [reviewReasons, setReviewReasons] = useState<Record<string, string>>({});
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [busyRequest, setBusyRequest] = useState("");
  const [error, setError] = useState("");
  const [feedback, setFeedback] = useState("");

  const refresh = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      setRequests(await loadFinancialAdjustmentRequests());
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Unable to load adjustment requests.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => { void refresh(); }, [refresh]);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const amount = Number(delta);
    if (!Number.isSafeInteger(amount) || amount === 0) {
      setError("Enter a non-zero whole number. Use a negative number to deduct a balance.");
      return;
    }
    setBusy(true);
    setError("");
    setFeedback("");
    try {
      const result = await createFinancialAdjustmentRequest({
        targetUid: targetUid.trim(),
        currency,
        delta: amount,
        reason: reason.trim()
      });
      setFeedback("Adjustment request created. It must be reviewed by a different administrator before any wallet changes.");
      setTargetUid("");
      setDelta("");
      setReason("");
      await refresh();
      if (result.status !== "pending") setFeedback("Request status: " + result.status);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Unable to create adjustment request.");
    } finally {
      setBusy(false);
    }
  };

  const review = async (item: FinancialAdjustmentRequest, decision: "approve" | "reject") => {
    const note = (reviewReasons[item.id] || "").trim();
    if (note.length < 10 || note.length > 500) {
      setError("Enter a review reason of 10–500 characters for this request.");
      return;
    }
    setBusyRequest(item.id);
    setError("");
    setFeedback("");
    try {
      const result = await reviewFinancialAdjustmentRequest({
        requestId: item.id,
        decision,
        reviewReason: note
      });
      setFeedback(decision === "approve"
        ? "Approved. Wallet updated atomically; new balance: " + (result.balanceAfter ?? "—")
        : "Request rejected. No wallet balance was changed.");
      setReviewReasons((previous) => ({ ...previous, [item.id]: "" }));
      await refresh();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Unable to review this request.");
    } finally {
      setBusyRequest("");
    }
  };

  const date = (value: number | null) => value == null
    ? "—"
    : new Intl.DateTimeFormat("en-IN", { dateStyle: "medium", timeStyle: "short" }).format(new Date(value));
  const currentUid = auth?.currentUser?.uid || "";

  return <div className="finance-adjustments">
    <section className="panel-card finance-adjustment-panel">
      <div className="panel-heading">
        <div><h3>Two-person wallet adjustment</h3><p>Coin and Diamond corrections require a different administrator to review.</p></div>
        <ShieldCheck size={21} />
      </div>
      <div className="finance-safety-note"><ShieldCheck size={16} /> No balance changes occur when a request is submitted. Approval updates the wallet and ledger together; the requester cannot approve or reject their own request.</div>
      <form className="admin-management-form finance-adjustment-form" onSubmit={submit}>
        <label htmlFor="adjustment-target">Target Firebase user UID</label>
        <input id="adjustment-target" value={targetUid} onChange={(event) => setTargetUid(event.target.value)} placeholder="Enter the exact account UID" required />
        <label htmlFor="adjustment-currency">Wallet balance</label>
        <select id="adjustment-currency" value={currency} onChange={(event) => setCurrency(event.target.value as "coin" | "diamond")}>
          <option value="coin">Coins</option>
          <option value="diamond">Diamonds</option>
        </select>
        <label htmlFor="adjustment-delta">Adjustment quantity</label>
        <input id="adjustment-delta" inputMode="numeric" value={delta} onChange={(event) => setDelta(event.target.value)} placeholder="Example: 100 or -25" required />
        <p className="finance-field-hint">Positive adds balance. Negative deducts balance. Zero and decimal values are not accepted.</p>
        <label htmlFor="adjustment-reason">Request reason (10–500 characters)</label>
        <textarea id="adjustment-reason" value={reason} onChange={(event) => setReason(event.target.value)} minLength={10} maxLength={500} rows={3} placeholder="Explain the correction and supporting reason." required />
        {error && <p className="admin-feedback error" role="alert">{error}</p>}
        {feedback && <p className="admin-feedback success" role="status">{feedback}</p>}
        <button type="submit" disabled={busy}>{busy ? "Submitting request…" : "Submit for independent approval"}</button>
      </form>
    </section>

    <section className="panel-card finance-requests-panel">
      <div className="panel-heading">
        <div><h3>Adjustment requests</h3><p>Latest 100 requests · pending and review history</p></div>
        <button className="audit-refresh" type="button" onClick={() => void refresh()} disabled={loading} aria-label="Refresh adjustment requests"><RefreshCw size={15} /></button>
      </div>
      {loading ? <p className="audit-empty">Loading adjustment requests…</p> : requests.length === 0
        ? <p className="audit-empty"><Clock3 size={17} /> No adjustment requests found.</p>
        : <div className="finance-request-list">{requests.map((item) => {
          const ownRequest = item.requestedByUid === currentUid;
          const pending = item.status === "pending";
          return <article className="finance-request-card" key={item.id}>
            <div className="finance-request-top">
              <div><span className="finance-request-amount">{item.delta > 0 ? "+" : ""}{item.delta.toLocaleString("en-IN")} {item.currency === "coin" ? "Coins" : "Diamonds"}</span><small>{item.targetEmail || item.targetUid}</small></div>
              <span className={"finance-status " + item.status}>{item.status}</span>
            </div>
            <p className="finance-request-reason">{item.reason}</p>
            <div className="finance-request-meta">
              <span>Requested by {item.requestedByEmail || item.requestedByUid} · {item.requestedByRole}</span>
              <span>{date(item.createdAt)}</span>
            </div>
            {pending && (ownRequest
              ? <p className="finance-waiting">You submitted this request. Another administrator must review it.</p>
              : <div className="finance-review">
                  <label htmlFor={"review-" + item.id}>Independent review reason</label>
                  <textarea id={"review-" + item.id} rows={2} maxLength={500} value={reviewReasons[item.id] || ""} onChange={(event) => setReviewReasons((previous) => ({ ...previous, [item.id]: event.target.value }))} placeholder="10–500 characters explaining the decision." />
                  <div className="finance-review-actions">
                    <button type="button" className="finance-reject" disabled={busyRequest === item.id} onClick={() => void review(item, "reject")}><X size={14} /> Reject</button>
                    <button type="button" className="finance-approve" disabled={busyRequest === item.id} onClick={() => void review(item, "approve")}><Check size={14} /> {busyRequest === item.id ? "Reviewing…" : "Approve & apply"}</button>
                  </div>
                </div>
            )}
            {!pending && <div className="finance-reviewed">
              <span>Reviewed by {item.reviewerEmail || item.reviewerUid || "—"} · {date(item.reviewedAt)}</span>
              {item.status === "approved" && <b>Balance: {item.balanceBefore ?? "—"} → {item.balanceAfter ?? "—"}</b>}
              {item.reviewReason && <p>{item.reviewReason}</p>}
            </div>}
          </article>;
        })}</div>}
    </section>
  </div>;
}
