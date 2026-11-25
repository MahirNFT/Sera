"use client";
import {useState} from "react";
import {useRouter} from "next/navigation";
export function CommentAttachment({id,kind,mine,onChanged}:{id:string;kind:"image"|"sticker"|"gif";mine:boolean;onChanged?:()=>void}){
 const router=useRouter(),[busy,setBusy]=useState(false),[removed,setRemoved]=useState(false),[message,setMessage]=useState("");
 async function act(){
  if(busy||mine&&!window.confirm("Remove this attachment?"))return;
  setBusy(true);setMessage("");
  try{const res=await fetch("/api/comments/media/approved",{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({id,action:mine?"remove":"report"})});
   if(!res.ok)throw Error();
   if(mine){setRemoved(true);onChanged?.();router.refresh();}else setMessage("Report recorded.");
  }catch{setMessage("Action unavailable.");}finally{setBusy(false);}
 }
 if(removed)return null;
 return <div>
  {/* eslint-disable-next-line @next/next/no-img-element */}
  <img src={"/api/comments/media/approved/"+id} loading="lazy" alt={kind==="gif"?"Animated GIF":kind==="sticker"?"Sticker":"Image comment"} style={{display:"block",maxWidth:kind==="sticker"?160:320,width:"100%",maxHeight:320,objectFit:"contain"}}/>
  <button type="button" disabled={busy} onClick={()=>void act()}>{mine?"Remove attachment":"Report attachment"}</button>
  {message&&<p role="status">{message}</p>}
 </div>;
}
