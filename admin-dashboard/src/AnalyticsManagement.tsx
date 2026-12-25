import { useEffect, useState } from "react";
import { Activity, AlertTriangle, BadgeCheck, BarChart3, CreditCard, Film, Gift, Radio, RefreshCw, ShieldCheck, Users, Wallet, FileText } from "lucide-react";
import { loadPlatformAnalytics, type AdminPlatformAnalytics } from "./adminApi";
import { useAdminSession } from "./useAdminSession";

const number = (v:number|null) => v === null ? "Restricted" : v.toLocaleString("en-IN");
const time = (v:number) => new Date(v).toLocaleString("en-IN",{dateStyle:"medium",timeStyle:"short"});

export default function AnalyticsManagement() {
  const session=useAdminSession();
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
    <div className="module-toolbar"><div><span className="eyebrow">INSIGHTS · PLATFORM METRICS</span><h2>Analytics</h2><p>Role-scoped totals from existing PPA CONNECT records.</p></div><button className="secondary-button" onClick={()=>void refresh()} disabled={loading}><RefreshCw size={15}/> Refresh</button></div>
    {error&&<div className="module-error"><AlertTriangle size={15}/>{error}</div>}
    {data&&<div className="analytics-meta"><span><BadgeCheck size={14}/> {data.role.replace("_"," ")} access</span><span>Updated {time(data.generatedAt)}</span></div>}
    {loading&&!data?<div className="module-loading"><RefreshCw size={17}/> Loading platform metrics…</div>:groups.map(group=><section className="panel-card analytics-group" key={group.title}>
      <div className="panel-heading"><div><h3><BarChart3 size={17}/>{group.title}</h3><p>{group.desc}</p></div></div>
      <div className="analytics-grid">{group.items.map(item=><article className="analytics-metric" key={item.label}><span className="analytics-metric-icon"><item.icon size={17}/></span><div><small>{item.label}</small><strong>{number(item.value??null)}</strong></div></article>)}</div>
    </section>)}
    <div className="module-error analytics-limitation"><AlertTriangle size={16}/><span><b>Data limitation:</b> Current source does not provide a complete event/telemetry pipeline for daily growth charts, retention, watch time, reach, ad impressions, clicks or conversion rates. This screen reports verified collection counts only; restricted role metrics are not queried.</span></div>
  </div>;
}
