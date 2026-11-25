"use client";
import {useState} from "react";
import {MessageCircle} from "lucide-react";
import {isThreadRow,type ThreadRow} from "@/lib/social/comment-thread";
import {CommentAttachment} from "@/components/social/CommentAttachment";
import {CommentMediaComposer} from "@/components/social/CommentMediaComposer";
import {MoreCommentReplies} from "@/components/social/MoreCommentReplies";
import {DiscussionTextComposer,discussionAction} from "@/components/social/DiscussionTextComposer";
export function VideoDiscussion({videoId}:{videoId:string}){
 const [open,setOpen]=useState(false),[rows,setRows]=useState<ThreadRow[]>([]),[busy,setBusy]=useState(false),[more,setMore]=useState(false),[offset,setOffset]=useState(0),[error,setError]=useState("");
 const [ready,setReady]=useState(false);
 async function load(reset=false){
  if(busy)return;setBusy(true);setError("");
  const start=reset?0:offset;
  try{
   const q=new URLSearchParams({video_id:videoId,offset:String(start)});
   const res=await fetch("/api/comments/media/thread?"+q,{cache:"no-store"});const data=await res.json();
   if(!res.ok||!Array.isArray(data.rows)||!data.rows.every(isThreadRow))throw Error();
   setReady(true);setRows(old=>[...new Map([...(reset?[]:old),...data.rows].map((x:ThreadRow)=>[x.id,x])).values()]);setOffset(start+data.rows.length);setMore(data.more===true);
  }catch{setError("Discussion is not available yet. Try again later.");}finally{setBusy(false);}
 }
 return <section aria-label="Video discussion">
  <button type="button" onClick={()=>{setOpen(!open);if(!open)void load(true);}} aria-expanded={open}><MessageCircle size={18}/> Comments</button>
  {open&&<div>
   {error&&<p role="status">{error}</p>}
   {ready&&<><DiscussionTextComposer videoId={videoId} onChanged={()=>void load(true)}/><CommentMediaComposer videoId={videoId}/></>}
   {rows.map(row=><article key={row.id} className="social-comment">
    <a href={"/members/"+row.author_id}>{row.mine?"You":"Sera member"}</a><p>{row.body}</p>
    {row.kind!=="text"?<CommentAttachment id={row.id} kind={row.kind} mine={row.mine} onChanged={()=>void load(true)}/>:<button type="button" disabled={busy} onClick={async()=>{if(row.mine&&!window.confirm("Remove comment?"))return;setBusy(true);try{await discussionAction({action:row.mine?"video_text_remove":"video_text_report",reply_id:row.id});if(row.mine)setRows(old=>old.filter(x=>x.id!==row.id));else setError("Report recorded.");}catch{setError("Action unavailable.");}finally{setBusy(false);}}}>{row.mine?"Remove":"Report"}</button>}
    <MoreCommentReplies videoId={videoId} parentId={row.id} initialOffset={0} mediaRoot={row.kind!=="text"}/>
   </article>)}
   {more&&<button type="button" disabled={busy} onClick={()=>void load()}>Load older comments</button>}
   {busy&&<p role="status">Loading…</p>}
  </div>}
 </section>;
}
