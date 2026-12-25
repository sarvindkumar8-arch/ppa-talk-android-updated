import { useCallback, useEffect, useState } from "react";
import { BadgeCheck, Download, ExternalLink, RefreshCw, Search, ShieldCheck } from "lucide-react";
import { getCreatorKycDocumentUrl, loadCreatorKycCases, reviewCreatorKyc, type CreatorKycCase } from "./adminApi";

export default function KycReview() {
  const [cases, setCases] = useState<CreatorKycCase[]>([]);
  const [reasons, setReasons] = useState<Record<string, string>>({});
  const [identityChecks, setIdentityChecks] = useState<Record<string, boolean>>({});
  const [busy, setBusy] = useState("");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");
  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState("all");
  const refresh = useCallback(async () => {
    setLoading(true); setError("");
    try { setCases(await loadCreatorKycCases()); }
    catch (cause) { setError(cause instanceof Error ? cause.message : "Unable to load KYC cases."); }
    finally { setLoading(false); }
  }, []);
  useEffect(() => { void refresh(); }, [refresh]);
  const openDocument = async (item: CreatorKycCase, storagePath: string) => {
    const popup = window.open("about:blank", "_blank");
    if (!popup) { setError("Allow pop-ups to securely open the identity document."); return; }
    setBusy(item.uid); setError("");
    try {
      const url = await getCreatorKycDocumentUrl({ uid: item.uid, storagePath });
      popup.location.href = url;
    } catch (cause) {
      popup.close();
      setError(cause instanceof Error ? cause.message : "Unable to open identity document.");
    } finally { setBusy(""); }
  };
  const review = async (item: CreatorKycCase, decision: "approve" | "reject" | "more_info") => {
    const reason = (reasons[item.uid] || "").trim();
    if (reason.length < 10 || reason.length > 500) { setError("Review reason must be 10–500 characters."); return; }
    if (decision === "approve" && !identityChecks[item.uid]) { setError("Confirm that the government identity document was checked before approval."); return; }
    setBusy(item.uid); setError(""); setMessage("");
    try {
      const result = await reviewCreatorKyc({ uid: item.uid, decision, identityVerified: identityChecks[item.uid] === true, reason });
      setMessage("KYC case " + result.status + " for " + item.legalName + ".");
      setReasons((old) => ({ ...old, [item.uid]: "" })); await refresh();
    } catch (cause) { setError(cause instanceof Error ? cause.message : "Unable to review KYC case."); }
    finally { setBusy(""); }
  };
  const date = (value: number | null) => value == null ? "—" : new Intl.DateTimeFormat("en-IN", { dateStyle: "medium", timeStyle: "short" }).format(new Date(value));
  const filteredCases = cases.filter((item) => {
    const term = search.trim().toLowerCase();
    const matchesStatus = statusFilter === "all" || item.status === statusFilter;
    const matchesSearch = !term || [item.uid, item.legalName, item.status].some((value) => value.toLowerCase().includes(term));
    return matchesStatus && matchesSearch;
  });
  const exportCsv = () => {
    const cell = (value: unknown) => '"' + String(value ?? "").replace(/"/g, '""') + '"';
    const rows = [
      ["Creator UID", "Legal Name", "KYC Status", "Identity Verified", "Age 18+ Verified", "Submitted At", "Reviewed At"],
      ...filteredCases.map((item) => [item.uid, item.legalName, item.status, item.identityVerified ? "Yes" : "No", item.ageVerified ? "Yes" : "No", date(item.submittedAt), date(item.reviewedAt)])
    ];
    const csv = "\uFEFF" + rows.map((row) => row.map(cell).join(",")).join("\r\n");
    const url = URL.createObjectURL(new Blob([csv], { type: "text/csv;charset=utf-8" }));
    const anchor = document.createElement("a");
    anchor.href = url; anchor.download = "ppa-connect-kyc-review.csv"; anchor.click();
    URL.revokeObjectURL(url);
  };

  return <section className="panel-card operations-panel">
    <div className="panel-heading"><div><h3>Creator identity verification</h3><p>Government identity evidence and 18+ check. Legal name need not match Live display name.</p></div><button className="audit-refresh" type="button" onClick={() => void refresh()} disabled={loading} aria-label="Refresh KYC cases"><RefreshCw size={15} /></button></div>
    <div className="finance-safety-note"><ShieldCheck size={16} /> Only KYC and Super Admin can open private documents using short-lived links. Finance cannot access identity documents.</div>
    {error && <p className="admin-feedback error" role="alert">{error}</p>}{message && <p className="admin-feedback success" role="status">{message}</p>}
    <div className="audit-toolbar">
      <label className="audit-search"><Search size={15} /><input value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Search creator UID or legal name…" /></label>
      <select value={statusFilter} onChange={(event) => setStatusFilter(event.target.value)} aria-label="Filter KYC status">
        <option value="all">All statuses</option><option value="pending">Pending</option><option value="more_info">More info</option><option value="approved">Approved</option><option value="rejected">Rejected</option>
      </select>
      <button type="button" className="audit-export" onClick={exportCsv} disabled={filteredCases.length === 0}><Download size={15} /> Export CSV</button>
      <span className="audit-count">{filteredCases.length} of {cases.length} cases</span>
    </div>
    {loading ? <p className="audit-empty">Loading KYC cases…</p> : cases.length === 0 ? <p className="audit-empty"><BadgeCheck size={17} /> No submitted KYC cases found.</p> : filteredCases.length === 0 ? <p className="audit-empty">No KYC cases match these filters.</p> :
      <div className="kyc-case-list">{filteredCases.map((item) => {
        const pending = ["pending", "more_info"].includes(item.status);
        return <article className="kyc-case-card" key={item.uid}>
          <div className="kyc-case-top"><div><h4>{item.legalName}</h4><small>UID: {item.uid}</small></div><span className={"finance-status " + item.status}>{item.status.replace("_", " ")}</span></div>
          <div className="kyc-facts"><span>DOB: <b>{item.dateOfBirth || "—"}</b></span><span>Age: <b>{item.age ?? "Invalid"}</b></span><span>Submitted: <b>{date(item.submittedAt)}</b></span></div>
          <div className="kyc-documents"><b>Identity evidence</b>{item.documents.map((doc) => <button key={doc.storagePath} type="button" onClick={() => void openDocument(item, doc.storagePath)} disabled={busy === item.uid}><ExternalLink size={13} /> {doc.label} <span>Open securely</span></button>)}</div>
          {pending ? <div className="kyc-review-form">
            <label className="kyc-check"><input type="checkbox" checked={identityChecks[item.uid] === true} onChange={(event) => setIdentityChecks((old) => ({ ...old, [item.uid]: event.target.checked }))} /> I checked the government identity document and verified the legal identity.</label>
            <label htmlFor={"kyc-reason-" + item.uid}>Review reason (10–500 characters)</label>
            <textarea id={"kyc-reason-" + item.uid} rows={2} maxLength={500} value={reasons[item.uid] || ""} onChange={(event) => setReasons((old) => ({ ...old, [item.uid]: event.target.value }))} placeholder="Record what was verified or what needs correction." />
            <div className="finance-review-actions"><button type="button" className="finance-reject" disabled={busy === item.uid} onClick={() => void review(item, "reject")}>Reject</button><button type="button" className="finance-more-info" disabled={busy === item.uid} onClick={() => void review(item, "more_info")}>Request update</button><button type="button" className="finance-approve" disabled={busy === item.uid} onClick={() => void review(item, "approve")}>Approve 18+ KYC</button></div>
          </div> : <div className="finance-reviewed"><span>Reviewed by {item.reviewerEmail || item.reviewerUid || "—"} · {date(item.reviewedAt)}</span><p>{item.reviewReason}</p></div>}
        </article>;
      })}</div>}
  </section>;
}
