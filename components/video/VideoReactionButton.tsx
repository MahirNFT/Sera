"use client";
import { useEffect,useRef,useState } from "react";
import { Heart } from "lucide-react";
import { tapVideoReaction,validVideoReaction,videoReactions,type VideoReaction } from "@/lib/video/reactions";
type Metrics={likes:number;my_reaction:VideoReaction|null};
export function VideoReactionButton({id}:{id:string}){
 const [metrics,setMetrics]=useState<Metrics|null>(null);
 const [open,setOpen]=useState(false);
 const [busy,setBusy]=useState(false);
 const [error,setError]=useState("");
 const timer=useRef<ReturnType<typeof setTimeout>|null>(null);
 const held=useRef(false);
 const started=useRef<{x:number;y:number}|null>(null);
 const root=useRef<HTMLDivElement>(null);
 const trigger=useRef<HTMLButtonElement>(null);
 const stop=()=>{if(timer.current!==null)clearTimeout(timer.current);timer.current=null;};
 useEffect(()=>{
  const controller=new AbortController();
  fetch("/api/videos/reactions?id="+encodeURIComponent(id),{cache:"no-store",signal:controller.signal})
   .then(async res=>{if(!res.ok)throw Error();return res.json() as Promise<Metrics>})
   .then(setMetrics).catch(()=>{if(!controller.signal.aborted)setError("Reactions unavailable");});
  return()=>{controller.abort();if(timer.current!==null)clearTimeout(timer.current);};
 },[id]);
 useEffect(()=>{
  if(!open)return;
  const outside=(event:PointerEvent)=>{if(!root.current?.contains(event.target as Node))setOpen(false);};
  const escape=(event:KeyboardEvent)=>{if(event.key==="Escape"){setOpen(false);trigger.current?.focus();}};
  document.addEventListener("pointerdown",outside);document.addEventListener("keydown",escape);
  return()=>{document.removeEventListener("pointerdown",outside);document.removeEventListener("keydown",escape);};
 },[open]);
 const choose=async(reaction:VideoReaction|null)=>{
  if(busy)return;
  setOpen(false);setBusy(true);setError("");
  try{
   const res=await fetch("/api/videos/reactions",{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({id,reaction})});
   if(!res.ok)throw Error();
   setMetrics(await res.json() as Metrics);
  }catch{setError("Not saved. Tap to retry.");}finally{setBusy(false);}
 };
 const selected=validVideoReaction(metrics?.my_reaction)?metrics.my_reaction:null;
 const current=videoReactions.find(r=>r.key===selected);
 return <div className="sera-video-reaction" ref={root}>
  <button ref={trigger} type="button" aria-label={current?current.label+"; tap to remove, hold to change":"Like; hold to choose reaction"}
   aria-pressed={!!selected} aria-expanded={open} disabled={busy}
   onPointerDown={e=>{if(e.button!==0||busy)return;held.current=false;started.current={x:e.clientX,y:e.clientY};stop();timer.current=setTimeout(()=>{held.current=true;setOpen(true);},450);}}
   onPointerMove={e=>{const p=started.current;if(p&&Math.hypot(e.clientX-p.x,e.clientY-p.y)>12){stop();held.current=true;}}}
   onPointerUp={stop} onPointerCancel={()=>{stop();started.current=null;held.current=true;}} onPointerLeave={stop}
   onContextMenu={e=>{e.preventDefault();stop();held.current=true;setOpen(true);}}
   onKeyDown={e=>{if(e.key==="ArrowUp"||e.key==="ContextMenu"||(e.shiftKey&&e.key==="F10")){e.preventDefault();setOpen(true);}}}
   onClick={e=>{if(e.detail>0&&held.current){held.current=false;return;}void choose(tapVideoReaction(selected));}}>
   {current?<span className="sera-video-reaction-emoji">{current.emoji}</span>:<Heart/>}
   <span>{metrics?.likes??"Like"}</span>
  </button>
  {open&&<div className="sera-video-reaction-picker" role="group" aria-label="Choose reaction">
   {videoReactions.map(r=><button key={r.key} type="button" aria-label={r.label} aria-pressed={selected===r.key} onClick={()=>void choose(r.key)}><span className="sera-video-reaction-emoji">{r.emoji}</span><span>{r.label}</span></button>)}
  </div>}
  {error&&<span className="sera-video-reaction-error" role="status">{error}</span>}
 </div>;
}
