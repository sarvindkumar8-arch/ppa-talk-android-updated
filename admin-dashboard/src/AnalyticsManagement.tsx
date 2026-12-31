import { useEffect, useState } from "react";
import { Activity, AlertTriangle, BadgeCheck, BarChart3, CreditCard, Download, Film, Gift, Radio, RefreshCw, ShieldCheck, Users, Wallet, FileText } from "lucide-react";
import { loadPlatformAnalytics, type AdminPlatformAnalytics } from "./adminApi";

const number = (v:number|null) => v === null ? "Restricted" : v.toLocaleString("en-IN");
const time = (v:number) => new Date(v).toLocaleString("en-IN",{dateStyle:"medium",timeStyle:"short"});

export default function AnalyticsManagement() {
  const [data,setData]=useState<AdminPlatformAnalytics|null>(null);
  const [loading,setLoading]=useState(true);
  const [error,setError]=useState("");
  async function refresh(){
    setLoading(true);setError("");
    try{setData(await loadPlatformAnalytics());}
    catch(e){setError(e instanceof Error?e.message:"Analytics load nahi ho saka.");}
    finally{setLoading(false);}
  }
  useEffect(()=>{void refresh();},[]);

  const exportSnapshot = () => {
    if (!data) return;
    const rows: [string, string][] = [
      ["Metric", "Value"],
      ["Role", data.role],
      ["Generated at", new Date(data.generatedAt).toISOString()],
      ["Registered users", number(data.totalUsers)],
      ["Feed posts", number(data.totalPosts)],
      ["Stories", number(data.totalStories)],
      ["Live rooms", number(data.liveRooms)],
      ["Open safety reports", number(data.openReports)],
      ["Gift transactions", number(data.giftTransactions)],
      ["Coin orders", number(data.coinOrders)],
      ["Marketplace orders", number(data.marketplaceOrders)],
      ["Withdrawal requests", number(data.withdrawalRequests)],
      ["Pending KYC", number(data.pendingKyc)],
      ["", ""],
      ["Last 7 days · daily activity", ""],
      ["Date (UTC)", "New users"],
      ...((data.dailyGrowth ?? []).map((day) => [day.date, String(day.users)] as [string, string])),
    ];
    if (data.dailyGrowth?.length) {
      rows.push(["Date (UTC)", "New posts"]);
      rows.push(...data.dailyGrowth.map((day) => [day.date, String(day.posts)] as [string, string]));
      rows.push(["Date (UTC)", "New stories"]);
      rows.push(...data.dailyGrowth.map((day) => [day.date, String(day.stories)] as [string, string]));
    }
    const quote = (value: string) => '"' + value.replace(/"/g, '""') + '"';
    const csv = rows.map((row) => row.map(quote).join(",")).join("\r\n");
    const url = URL.createObjectURL(new Blob(["\uFEFF" + csv], { type: "text/csv;charset=utf-8" }));
    const link = document.createElement("a");
    link.href = url;
    link.download = "ppa-connect-analytics-snapshot.csv";
    link.click();
    URL.revokeObjectURL(url);
  };
  const groups=[
    {title:"Community & engagement",desc:"Existing platform collection totals and active moderation counts.",items:[
      {label:"Registered users",value:data?.totalUsers,icon:Users},
      {label:"Feed posts",value:data?.totalPosts,icon:FileText},
      {label:"Stories",value:data?.totalStories,icon:Film},
      {label:"Live rooms now",value:data?.liveRooms,icon:Radio},
      {label:"Open safety reports",value:data?.openReports,icon:AlertTriangle}
    ]},
    {title:"Finance & creator economy",desc:"Recorded orders and gift transactions; these are counts, not revenue totals.",items:[
      {label:"Gift transactions",value:data?.giftTransactions,icon:Gift},
      {label:"Coin orders",value:data?.coinOrders,icon:Wallet},
      {label:"Marketplace orders",value:data?.marketplaceOrders,icon:CreditCard},
      {label:"Withdrawal requests",value:data?.withdrawalRequests,icon:Activity}
    ]},
    {title:"Identity verification",desc:"Pending creator KYC cases.",items:[
      {label:"Pending KYC",value:data?.pendingKyc,icon:ShieldCheck}
    ]}
  ];
  return <div className="analytics-management">
    <div className="module-toolbar"><div><span className="eyebrow">INSIGHTS · PLATFORM METRICS</span><h2>Analytics</h2><p>Role-scoped totals from existing PPA CONNECT records.</p></div><div className="toolbar-actions">{data&&<button className="secondary-button" onClick={exportSnapshot}><Download size={15}/> Export CSV</button>}<button className="secondary-button" onClick={()=>void refresh()} disabled={loading}><RefreshCw size={15}/> Refresh</button></div></div>
    {error&&<div className="module-error"><AlertTriangle size={15}/>{error}</div>}
    {data&&<div className="analytics-meta"><span><BadgeCheck size={14}/> {data.role.replace("_"," ")} access</span><span>Updated {time(data.generatedAt)}</span></div>}
    {loading&&!data?<div className="module-loading"><RefreshCw size={17}/> Loading platform metrics…</div>:groups.map(group=><section className="panel-card analytics-group" key={group.title}>
      <div className="panel-heading"><div><h3><BarChart3 size={17}/>{group.title}</h3><p>{group.desc}</p></div></div>
      <div className="analytics-grid">{group.items.map(item=><article className="analytics-metric" key={item.label}><span className="analytics-metric-icon"><item.icon size={17}/></span><div><small>{item.label}</small><strong>{number(item.value??null)}</strong></div></article>)}</div>
    </section>)}
    {data?.dailyGrowth?.length===7&&<section className="panel-card analytics-group">
      <div className="panel-heading"><div><h3><BarChart3 size={17}/> Last 7 days · daily activity</h3><p>UTC day totals from records with server-created timestamps. These are new records, not active-user or retention metrics.</p></div></div>
      <div className="analytics-grid">{data.dailyGrowth.map(day=><article className="analytics-metric" key={day.date}><div><small>{new Date(day.date+"T00:00:00Z").toLocaleDateString("en-IN",{day:"2-digit",month:"short",timeZone:"UTC"})}</small><strong>{day.users.toLocaleString("en-IN")} users</strong><small>{day.posts.toLocaleString("en-IN")} posts · {day.stories.toLocaleString("en-IN")} stories</small></div></article>)}</div>
    </section>}
    <div className="module-error analytics-limitation"><AlertTriangle size={16}/><span><b>Data limitation:</b> Daily new-record counts are now available for community roles. Retention, active users, watch time, reach, ad impressions, clicks and conversion still require dedicated Android/backend event instrumentation; they are not estimated here. Restricted role metrics are not queried.</span></div>
  </div>;
}
