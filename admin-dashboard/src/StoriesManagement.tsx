import { useEffect, useMemo, useState } from "react";
import { Search, RefreshCw, EyeOff, Eye, Image, Video, Clock3, Download } from "lucide-react";
import { loadModerationStories, moderateStory, type ModerationStory } from "./adminApi";
import { useAdminSession } from "./useAdminSession";

function stamp(value: number | null) { return value ? new Date(value).toLocaleString("en-IN", { dateStyle: "medium", timeStyle: "short" }) : "—"; }
function csvCell(value: unknown) { return '"' + String(value ?? "").replace(/"/g, '""') + '"'; }

export default function StoriesManagement() {
  const { role } = useAdminSession();
  const [stories,setStories]=useState<ModerationStory[]>([]);
  const [query,setQuery]=useState("");
  const [filter,setFilter]=useState<"all"|"active"|"hidden"|"expired">("all");
  const [mediaFilter,setMediaFilter]=useState<"all"|"image"|"video">("all");
  const [loading,setLoading]=useState(true);
  const [busy,setBusy]=useState("");
  const [error,setError]=useState("");
  const [notice,setNotice]=useState("");
  async function refresh(){setLoading(true);setError("");try{setStories(await loadModerationStories());}catch(e){setError(e instanceof Error?e.message:"Unable to load stories.");}finally{setLoading(false);}}
  useEffect(()=>{void refresh();},[]);
  const filtered=useMemo(()=>{const q=query.trim().toLowerCase();return stories.filter(s=>(filter==="all"||(filter==="hidden"?s.hidden:filter==="expired"?s.expired&&!s.hidden:!s.expired&&!s.hidden))&&(mediaFilter==="all"||s.mediaType.toLowerCase()===mediaFilter)&&(!q||[s.authorName,s.username,s.uid,s.id].some(v=>v.toLowerCase().includes(q))));},[stories,query,filter,mediaFilter]);
  function exportCsv(){
    const header=["Story ID","Creator","Username","User ID","Media Type","Visibility","Created At","Expires At","Expired","Moderation Reason"];
    const rows=filtered.map(s=>[s.id,s.authorName,s.username,s.uid,s.mediaType,s.hidden?"Hidden":s.expired?"Expired":"Active",stamp(s.createdAt),stamp(s.expiresAt),s.expired?"Yes":"No",s.reason]);
    const csv="\\uFEFF"+[header,...rows].map(row=>row.map(csvCell).join(",")).join("\\r\\n");
    const url=URL.createObjectURL(new Blob([csv],{type:"text/csv;charset=utf-8;"}));
    const link=document.createElement("a");link.href=url;link.download="ppa-connect-stories-moderation.csv";document.body.appendChild(link);link.click();link.remove();URL.revokeObjectURL(url);
  }
  async function act(story:ModerationStory){const operation=story.hidden?"restore":"hide";const reason=window.prompt(operation==="hide"?"Reason for hiding this story (minimum 10 characters):":"Reason for restoring this story (minimum 10 characters):");if(reason===null)return;if(reason.trim().length<10){setError("Please enter a reason with at least 10 characters.");return;}setBusy(story.id);setError("");setNotice("");try{await moderateStory({storyId:story.id,operation,reason:reason.trim()});setNotice(operation==="hide"?"Story hidden from viewers.":"Original story expiry restored.");await refresh();}catch(e){setError(e instanceof Error?e.message:"Story moderation failed.");}finally{setBusy("");}}
  const canModerate=role==="super_admin"||role==="moderation";
  return <section className="feed-management panel-card">
    <div className="feed-toolbar"><label className="feed-search"><Search size={16}/><input value={query} onChange={e=>setQuery(e.target.value)} placeholder="Search creator, user ID or story ID"/></label><div className="feed-toolbar-actions"><button className="secondary-button" onClick={exportCsv} disabled={filtered.length===0}><Download size={14}/> Export CSV</button><button className="secondary-button" onClick={()=>void refresh()} disabled={loading}><RefreshCw size={14}/> Refresh</button></div></div>
    <div className="feed-filters">{(["all","active","hidden","expired"] as const).map(v=><button key={v} className={filter===v?"selected":""} onClick={()=>setFilter(v)}>{v==="all"?"All":v==="active"?"Active":v==="hidden"?"Hidden":"Expired"}</button>)}<span>{filtered.length} of {stories.length} stories · latest 100</span></div>
    <div className="feed-filters">{(["all","image","video"] as const).map(v=><button key={v} className={mediaFilter===v?"selected":""} onClick={()=>setMediaFilter(v)}>{v==="all"?"All media":v==="image"?"Images":"Videos"}</button>)}</div>
    {error&&<div className="users-alert error">{error}</div>}{notice&&<div className="users-alert success">{notice}</div>}
    {loading?<div className="users-empty">Loading story moderation queue…</div>:filtered.length===0?<div className="users-empty">No stories match these filters.</div>:
      <div className="feed-post-list">{filtered.map(s=><article className="feed-post-row" key={s.id}><div className="feed-post-icon">{s.mediaType==="video"?<Video size={18}/>:<Image size={18}/>}</div><div className="feed-post-content"><div className="feed-post-heading"><b>{s.authorName}{s.username?" @"+s.username:""}</b><span>{stamp(s.createdAt)}</span></div><div className="feed-post-meta"><span>{s.mediaType||"story"}</span><span><Clock3 size={12}/> Expires {stamp(s.expiresAt)}</span><code>{s.id}</code><span>{s.hidden?"Hidden":s.expired?"Expired":"Active"}</span></div>{s.hidden&&<small className="feed-hidden-reason">Hidden: {s.reason||"No reason recorded"}</small>}</div><div className="feed-post-action">{canModerate&&(s.hidden||(!s.expired&&s.expiresAt!==null))&&<button className={s.hidden?"user-action positive":"user-action danger"} disabled={busy===s.id} onClick={()=>void act(s)}>{s.hidden?<><Eye size={14}/> Restore</>:<><EyeOff size={14}/> Hide</>}</button>}</div></article>)}</div>}
    <p className="users-footnote">Story moderation expires the story for viewers while preserving its original expiry for audit and restoration. Already-expired stories are not offered for restore. CSV export includes only the currently filtered records; media URLs are not exposed.</p>
  </section>;
}
