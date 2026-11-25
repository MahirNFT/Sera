"use client";
import {useState} from "react";
type Item={id:string;owner_id:string;parent_id:string|null;body:string;kind:"image"|"gif"|"sticker";mine:boolean};
export function ApprovedCommentMedia({postId,videoId,parentId}:{postId?:string;videoId?:string;parentId?:string}){
 const [available,setAvailable]=useState<boolean|null>(null),[rows,setRows]=useState<Item[]>([]),[busy,setBusy]=useState(false),[offset,setOffset]=useState(0),[more,setMore]=useState(false),[message,setMessage]=useState("");
 async function load(next=0){
  if(busy)return;setBusy(true);setMessage("");
  try{
   const ready=await fetch("/api/comments/media",{cache:"no-store"});if(!ready.ok||!(await ready.json()).available){setAvailable(false);return;}
   const query=new URLSearchParams(postId?{post_id:postId}:{video_id:videoId||""});query.set("offset",String(next));if(parentId)query.set("parent_id",parentId);
   const res=await fetch("/api/comments/media/approved?"+query,{cache:"no-store"});if(!res.ok)throw Error();
   const page:Item[]=await res.json();setAvailable(true);setRows(prev=>next?[...new Map([...prev,...page].map(x=>[x.id,x])).values()]:page);setOffset(next);setMore(page.length===10&&next<1000);
  }catch{setMessage("Could not load media comments.");}finally{setBusy(false);}
 }
 async function act(id:string,action:"remove"|"report"){
  if(busy||action==="remove"&&!window.confirm("Remove this attachment?"))return;setBusy(true);
  try{const res=await fetch("/api/comments/media/approved",{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({id,action})});if(!res.ok)throw Error();if(action==="remove")setRows(v=>v.filter(x=>x.id!==id));setMessage(action==="report"?"Report recorded.":"Attachment removed.");}catch{setMessage("Action unavailable.");}finally{setBusy(false);}
 }
 if(available===false)return null;
 return <section aria-label="Media comments">
  <button type="button" disabled={busy} onClick={()=>void load()}> {available?"Refresh attachments":parentId?"View attached replies":"View attached comments"}</button>
  {available&&rows.filter(x=>parentId?x.parent_id===parentId:x.parent_id===null).map(row=><article key={row.id} style={{padding:8,maxWidth:"100%"}}>
   <a href={"/members/"+row.owner_id}>Sera member</a>{row.parent_id&&<small> · Reply</small>}
   {row.body&&<p>{row.body}</p>}
   {/* Authenticated same-origin proxy; do not expose the storage URL. */}
   {/* eslint-disable-next-line @next/next/no-img-element */}
   <img src={"/api/comments/media/approved/"+row.id} loading="lazy" alt={row.kind==="gif"?"Animated GIF comment":row.kind==="sticker"?"Sticker comment":"Image comment"} style={{display:"block",maxWidth:row.kind==="sticker"?160:320,width:"100%",maxHeight:320,objectFit:"contain"}}/>
   <button type="button" disabled={busy} onClick={()=>void act(row.id,row.mine?"remove":"report")}>{row.mine?"Remove":"Report"}</button>
  </article>)}
  {available&&more&&<button type="button" disabled={busy} onClick={()=>void load(offset+10)}>Load more</button>}
  {message&&<p role="status">{message}</p>}
 </section>;
}
