"use client";
import {useState} from "react";
import {isThreadRow,type ThreadRow} from "@/lib/social/comment-thread";
import {CommentAttachment} from "./CommentAttachment";
import {CommentMediaComposer} from "./CommentMediaComposer";
import {DiscussionTextComposer,discussionAction} from "./DiscussionTextComposer";
export function MoreCommentReplies({postId,videoId,parentId,initialOffset=50,mediaRoot=false}:{postId?:string;videoId?:string;parentId:string;initialOffset?:number;mediaRoot?:boolean}){
 const [rows,setRows]=useState<ThreadRow[]>([]),[offset,setOffset]=useState(initialOffset),[busy,setBusy]=useState(false),[more,setMore]=useState(true),[error,setError]=useState("");
 async function load(reset=false){
  if(busy)return;setBusy(true);setError("");
  try{
   const q=new URLSearchParams(postId?{post_id:postId}:{video_id:videoId||""});q.set("parent_id",parentId);q.set("offset",String(reset?0:offset));
   const result=await fetch("/api/comments/media/thread?"+q,{cache:"no-store"});const data=await result.json();
   if(!result.ok||!Array.isArray(data.rows)||!data.rows.every(isThreadRow))throw Error();
   setRows(old=>[...new Map([...(reset?[]:old),...data.rows].map((x:ThreadRow)=>[x.id,x])).values()]);
   setOffset(o=>(reset?0:o)+data.rows.length);setMore(data.more===true);
  }catch{setError("Could not load replies. Try again.");}finally{setBusy(false);}
 }
 return <div>
  {rows.slice().reverse().map(row=><article key={row.id} className="social-comment">
   <a href={"/members/"+row.author_id}>{row.mine?"You":"Sera member"}</a>
   <p>{row.body}</p><time dateTime={row.created_at}>{new Date(row.created_at).toLocaleDateString()}</time>
   {row.kind==="text"&&(mediaRoot||videoId)&&<button type="button" disabled={busy} onClick={async()=>{if(row.mine&&!window.confirm("Remove reply?"))return;setBusy(true);try{await discussionAction({action:(mediaRoot?"media_text_":"video_text_")+(row.mine?"remove":"report"),reply_id:row.id});if(row.mine)setRows(old=>old.filter(x=>x.id!==row.id));else setError("Report recorded.");}catch{setError("Action unavailable.");}finally{setBusy(false);}}}>{row.mine?"Remove":"Report"}</button>}
   {row.kind!=="text"&&<CommentAttachment id={row.id} kind={row.kind} mine={row.mine} onChanged={()=>setRows(old=>old.filter(x=>x.id!==row.id))}/>}
  </article>)}
  {more&&<button type="button" onClick={()=>void load()} disabled={busy}>{busy?"Loading…":"Load older replies"}</button>}
  {error&&<p role="alert">{error}</p>}
  {(mediaRoot||videoId)&&<><DiscussionTextComposer postId={postId} videoId={videoId} parentId={parentId} mediaRoot={mediaRoot} onChanged={()=>void load(true)}/><CommentMediaComposer postId={postId} videoId={videoId} parentId={parentId}/></>}
 </div>;
}
