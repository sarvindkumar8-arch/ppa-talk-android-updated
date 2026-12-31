import { useEffect, useState } from "react";
import { AlertTriangle, BadgeCheck, CalendarDays, Download, ExternalLink, Megaphone, PauseCircle, Plus, RefreshCw, Search, ShieldCheck } from "lucide-react";
import { createAdminAdCampaign, loadAdminAdCampaigns, setAdminAdCampaignStatus, type AdminAdCampaign } from "./adminApi";
import { useAdminSession } from "./useAdminSession";

const dateTime = (value: number | null) => value ? new Date(value).toLocaleString("en-IN") : "—";
const statusTone = (status: string) => status === "approved" ? "good" : status === "paused" ? "danger" : "pending";
const localDate = () => {
  const now = new Date();
  const year = now.getFullYear();
  const month = String(now.getMonth() + 1).padStart(2, "0");
  const day = String(now.getDate()).padStart(2, "0");
  return `${year}-${month}-${day}`;
};
const scheduleState = (item: AdminAdCampaign, today: string) => {
  if (item.status === "paused") return "Paused";
  if (item.status !== "approved") return "Awaiting approval";
  if (item.startDate > today) return "Scheduled";
  if (item.endDate < today) return "Date range ended";
  return "Within date range";
};
const scheduleTone = (state: string) => state === "Within date range" ? "good" : state === "Date range ended" ? "danger" : "pending";

export default function AdsManagement() {
  const session = useAdminSession();
  const [items,setItems] = useState<AdminAdCampaign[]>([]);
  const [loading,setLoading] = useState(true);
  const [busy,setBusy] = useState(false);
  const [error,setError] = useState("");
  const [notice,setNotice] = useState("");
  const [name,setName] = useState("");
  const [advertiser,setAdvertiser] = useState("");
  const [placement,setPlacement] = useState<"feed"|"reels"|"live">("feed");
  const [destinationUrl,setDestinationUrl] = useState("");
  const [budget,setBudget] = useState("10000");
  const [startDate,setStartDate] = useState(new Date().toISOString().slice(0,10));
  const [endDate,setEndDate] = useState(new Date(Date.now()+30*86400000).toISOString().slice(0,10));
  const [search,setSearch] = useState("");
  const [statusFilter,setStatusFilter] = useState("all");
  const [placementFilter,setPlacementFilter] = useState("all");
  const canManage = session.role === "super_admin";\n  const today = localDate();

  const refresh = async () => {
    setLoading(true); setError("");
    try { setItems(await loadAdminAdCampaigns()); }
    catch(e) { setError(e instanceof Error ? e.message : "Could not load campaign registry."); }
    finally { setLoading(false); }
  };
  useEffect(()=>{void refresh();},[]);

  const create = async () => {
    setError(""); setNotice("");
    const amount=Number(budget);
    if(name.trim().length<3 || advertiser.trim().length<2 || !destinationUrl.startsWith("https://") || !Number.isSafeInteger(amount) || amount<1 || !startDate || !endDate || endDate<startDate) {
      setError("Campaign details check karein. HTTPS destination aur valid budget/date range required hai."); return;
    }
    setBusy(true);
    try {
      const result=await createAdminAdCampaign({name:name.trim(),advertiser:advertiser.trim(),placement,destinationUrl:destinationUrl.trim(),budgetRupees:amount,startDate,endDate});
      setNotice("Campaign draft created: "+result.campaignId);
      setName("");setAdvertiser("");setDestinationUrl("");
      await refresh();
    } catch(e) {setError(e instanceof Error?e.message:"Campaign draft create nahi hua.");}
    finally {setBusy(false);}
  };

  const filteredItems = items.filter(item => {
    const q=search.trim().toLowerCase();
    const matchesSearch=!q || [item.id,item.name,item.advertiser,item.placement,item.status,scheduleState(item,today)].some(value=>String(value).toLowerCase().includes(q));
    return matchesSearch && (statusFilter==="all" || item.status===statusFilter) && (placementFilter==="all" || item.placement===placementFilter);
  });
  const exportCsv = () => {
    const cell=(value:unknown)=>"\"" + String(value ?? "").replace(/"/g,'""') + "\"";
    const rows=[["Campaign ID","Campaign Name","Advertiser","Placement","Status","Budget INR","Start Date","End Date","Destination URL","Created At"],
      ...filteredItems.map(item=>[item.id,item.name,item.advertiser,item.placement,item.status,item.budgetRupees,item.startDate,item.endDate,item.destinationUrl,dateTime(item.createdAt)])];
    const csv="\uFEFF"+rows.map(row=>row.map(cell).join(",")).join("\r\n");
    const url=URL.createObjectURL(new Blob([csv],{type:"text/csv;charset=utf-8;"}));
    const anchor=document.createElement("a");anchor.href=url;anchor.download="ppa-connect-ad-campaigns.csv";anchor.click();URL.revokeObjectURL(url);
  };

  const changeStatus = async (item:AdminAdCampaign,status:"approved"|"paused") => {
    const reason=window.prompt(status==="approved"?"Approval reason (minimum 10 characters):":"Pause reason (minimum 10 characters):");
    if(reason===null)return;
    if(reason.trim().length<10){setError("Reason kam se kam 10 characters ka hona chahiye.");return;}
    setBusy(true);setError("");setNotice("");
    try {await setAdminAdCampaignStatus({campaignId:item.id,status,reason:reason.trim()});setNotice("Campaign status updated: "+status);await refresh();}
    catch(e){setError(e instanceof Error?e.message:"Campaign status update failed.");}
    finally{setBusy(false);}
  };

  return <div className="ads-management">
    <div className="module-toolbar"><div><span className="eyebrow">GROWTH · AD OPERATIONS</span><h2>Ads & Campaigns</h2><p>Campaign registry, placement planning and approval workflow.</p></div><button className="secondary-button" onClick={()=>void refresh()} disabled={loading}><RefreshCw size={15}/> Refresh</button></div>
    <div className="module-error ads-integration-note"><AlertTriangle size={17}/><span><b>Integration status:</b> Android ad serving and impression/click tracking are not present in the current app source. Approved campaigns are recorded here only; they will not appear to users until a separate ad-serving integration is implemented.</span></div>
    {error&&<div className="module-error"><AlertTriangle size={15}/>{error}</div>}
    {notice&&<div className="notification-result"><BadgeCheck size={16}/>{notice}</div>}
    {canManage&&<section className="panel-card ads-create">
      <div className="panel-heading"><div><h3><Plus size={17}/> Create campaign draft</h3><p>Only Super Admin can create and review campaigns. New campaigns always start as Draft.</p></div><ShieldCheck size={18}/></div>
      <div className="ads-form-grid">
        <label>Campaign name<input value={name} onChange={e=>setName(e.target.value)} maxLength={100} placeholder="Campaign name"/></label>
        <label>Advertiser / brand<input value={advertiser} onChange={e=>setAdvertiser(e.target.value)} maxLength={80} placeholder="Advertiser name"/></label>
        <label>Placement<select value={placement} onChange={e=>setPlacement(e.target.value as "feed"|"reels"|"live")}><option value="feed">Feed</option><option value="reels">Reels</option><option value="live">Live Arena</option></select></label>
        <label>Budget (₹)<input type="number" min="1" step="1" value={budget} onChange={e=>setBudget(e.target.value)}/></label>
        <label className="ads-wide">Destination URL<input type="url" value={destinationUrl} onChange={e=>setDestinationUrl(e.target.value)} placeholder="https://advertiser.example/campaign"/></label>
        <label>Start date<input type="date" value={startDate} onChange={e=>setStartDate(e.target.value)}/></label>
        <label>End date<input type="date" value={endDate} min={startDate} onChange={e=>setEndDate(e.target.value)}/></label>
      </div>
      <button className="primary-button" onClick={()=>void create()} disabled={busy||loading}><Plus size={15}/> {busy?"Saving…":"Save campaign draft"}</button>
    </section>}
    <section className="panel-card ads-list">
      <div className="panel-heading"><div><h3><Megaphone size={17}/> Campaign registry</h3><p>Latest 100 campaigns · approval is not proof of ad delivery.</p></div><div className="ads-registry-actions"><span className="count-pill">{filteredItems.length} / {items.length} campaigns</span><button className="secondary-button" onClick={exportCsv} disabled={!filteredItems.length}><Download size={14}/> Export CSV</button></div></div><div className="ads-registry-filters"><label><Search size={14}/><input value={search} onChange={e=>setSearch(e.target.value)} placeholder="Search campaign, advertiser or ID"/></label><select value={statusFilter} onChange={e=>setStatusFilter(e.target.value)}><option value="all">All statuses</option><option value="draft">Draft</option><option value="approved">Approved</option><option value="paused">Paused</option></select><select value={placementFilter} onChange={e=>setPlacementFilter(e.target.value)}><option value="all">All placements</option><option value="feed">Feed</option><option value="reels">Reels</option><option value="live">Live Arena</option></select></div>
      {loading?<div className="module-loading"><RefreshCw size={17}/> Loading campaigns…</div>:!filteredItems.length?<div className="empty-state">{items.length?"No campaigns match these filters.":"No campaign drafts created yet."}</div>:filteredItems.map(item=><article className="ads-campaign-row" key={item.id}>
        <div className="ads-campaign-main"><div><b>{item.name}</b><small>{item.advertiser} · {item.placement.toUpperCase()}</small></div><span className={`payment-status ${statusTone(item.status)}`}>{item.status}</span></div>\n        <div className="ads-campaign-meta"><span>Schedule <b className={`payment-status ${scheduleTone(scheduleState(item,today))}`}>{scheduleState(item,today)}</b></span></div>
        <div className="ads-campaign-meta"><span>Budget <b>₹{item.budgetRupees.toLocaleString("en-IN")}</b></span><span><CalendarDays size={12}/> {item.startDate} → {item.endDate}</span><span>Created {dateTime(item.createdAt)}</span></div>
        <a href={item.destinationUrl} target="_blank" rel="noreferrer"><ExternalLink size={12}/> Open destination</a>
        {canManage&&<div className="ads-actions">{item.status!=="approved"&&<button className="secondary-button" disabled={busy} onClick={()=>void changeStatus(item,"approved")}><BadgeCheck size={14}/> Approve</button>}{item.status!=="paused"&&<button className="secondary-button" disabled={busy} onClick={()=>void changeStatus(item,"paused")}><PauseCircle size={14}/> Pause</button>}</div>}
      </article>)}
    </section>
    <p className="notification-footnote">No ad impressions, clicks, spend settlement or advertiser billing are reported here because those events are not yet generated by the Android client or backend.</p>
  </div>;
}
