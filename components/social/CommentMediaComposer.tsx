"use client";
import {useEffect,useRef,useState} from "react";
import {Image,Sticker,Smile,Send,X} from "lucide-react";
type Kind="image"|"sticker"|"gif";
const options:{kind:Kind;label:string;accept:string}[]=[
 {kind:"image",label:"Image",accept:"image/jpeg,image/png,image/webp"},
 {kind:"sticker",label:"Sticker",accept:"image/png,image/webp"},
 {kind:"gif",label:"GIF",accept:"image/gif"}
];
export function CommentMediaComposer({postId,videoId,parentId}:{postId?:string;videoId?:string;parentId?:string}){
 const [ready,setReady]=useState(false),[kind,setKind]=useState<Kind>("image"),[file,setFile]=useState<File|null>(null),[body,setBody]=useState(""),[busy,setBusy]=useState(false),[status,setStatus]=useState("");
 const input=useRef<HTMLInputElement>(null), selectedKind=useRef<Kind>("image");
 useEffect(()=>{const c=new AbortController();fetch("/api/comments/media",{cache:"no-store",signal:c.signal}).then(async r=>r.ok?await r.json():null).then(v=>{if(!c.signal.aborted)setReady(v?.available===true)}).catch(()=>{});return()=>c.abort()},[]);
 if(!ready)return null;
 const pick=(k:Kind)=>{selectedKind.current=k;setKind(k);setFile(null);setStatus("");if(input.current){input.current.accept=options.find(o=>o.kind===k)!.accept;input.current.value="";input.current.click();}};
 const submit=async()=>{
  if(!file||busy)return;
  setBusy(true);setStatus("");
  const data=new FormData();if(postId)data.set("post_id",postId);if(videoId)data.set("video_id",videoId);if(parentId)data.set("parent_id",parentId);
  data.set("body",body);data.set("kind",kind);data.set("media",file);
  try{const result=await fetch("/api/comments/media",{method:"POST",body:data});const json=await result.json();if(result.status!==202||json.status!=="pending_review")throw Error(json.error||"Submission failed.");setStatus("Submitted for review. Not yet published.");setFile(null);setBody("");}
  catch(e){setStatus(e instanceof Error?e.message:"Submission failed. Try again.");}finally{setBusy(false);}
 };
 return <div className="sera-comment-media-composer">
  <div role="group" aria-label="Comment attachments" style={{display:"flex",gap:8,flexWrap:"wrap"}}>
   <button type="button" disabled={busy} onClick={()=>pick("image")} aria-label="Attach image"><Image size={19}/> Image</button>
   <button type="button" disabled={busy} onClick={()=>pick("sticker")} aria-label="Attach sticker"><Sticker size={19}/> Sticker</button>
   <button type="button" disabled={busy} onClick={()=>pick("gif")} aria-label="Attach GIF">GIF</button>
  </div>
  <input ref={input} type="file" hidden accept={options.find(o=>o.kind===kind)?.accept} onChange={e=>{const f=e.target.files?.[0];const allowed=options.find(o=>o.kind===selectedKind.current)?.accept.split(",")||[];if(!f||f.size<1||f.size>2000000||!allowed.includes(f.type)){setFile(null);setStatus("Choose an allowed image, sticker or GIF under 2 MB.");}else{setFile(f);setStatus("");}}}/>
  {file&&<div><p>{file.name} <button type="button" disabled={busy} aria-label="Remove attachment" onClick={()=>setFile(null)}><X size={17}/></button></p>
   <textarea aria-label="Optional attachment caption" maxLength={1000} value={body} disabled={busy} onChange={e=>setBody(e.target.value)} placeholder="Add a caption…"/>
   <button type="button" disabled={busy||body.length>=1000} aria-label="Add emoji" onClick={()=>setBody(v=>(v+" ❤️").slice(0,1000))}><Smile size={18}/></button>
   <button type="button" disabled={busy} onClick={()=>void submit()}><Send size={18}/>{busy?"Submitting…":"Submit for review"}</button>
  </div>}
  {status&&<p role="status">{status}</p>}
 </div>;
}
