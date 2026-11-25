"use client";
import {useState} from "react";
export async function discussionAction(data:Record<string,unknown>){
 const res=await fetch("/api/comments/media/thread",{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify(data)});
 if(!res.ok)throw Error("Discussion action unavailable.");
}
export function DiscussionTextComposer({postId,videoId,parentId,mediaRoot,onChanged}:{postId?:string;videoId?:string;parentId?:string;mediaRoot?:boolean;onChanged:()=>void}){
 const [body,setBody]=useState(""),[busy,setBusy]=useState(false),[error,setError]=useState("");
 async function send(){
  if(busy||!body.trim())return;setBusy(true);setError("");
  try{await discussionAction({action:mediaRoot?"media_text_add":"video_text_add",post_id:postId??null,video_id:videoId??null,parent_id:parentId??null,body:body.trim()});setBody("");onChanged();}
  catch{setError("Unable to send reply. Try again.");}finally{setBusy(false);}
 }
 return <div className="sera-comment-field"><textarea aria-label="Write a comment" maxLength={1000} rows={2} value={body} onChange={e=>setBody(e.target.value)} disabled={busy} placeholder="Write a comment…"/>
 <button type="button" disabled={busy||!body.trim()} onClick={()=>void send()}>{busy?"Sending…":parentId?"Reply":"Post comment"}</button>{error&&<p role="alert">{error}</p>}</div>;
}
