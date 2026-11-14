"use client";
import { useEffect, useRef, useState } from "react";

export function SignatureSheetHandle({onClose,disabled=false}:{onClose:()=>void;disabled?:boolean}){
  const ref=useRef<HTMLButtonElement>(null);
  const drag=useRef<{id:number;y:number;height:number;moved:boolean}|null>(null);
  const suppressClick=useRef(false);
  const [expanded,setExpanded]=useState(false);
  useEffect(()=>{
    const sheet=ref.current?.parentElement;if(!sheet)return;
    const viewport=window.visualViewport;
    let frame:number|null=null;
    const resize=()=>{frame=null;const height=viewport?.height??window.innerHeight;sheet.style.setProperty("--sera-sheet-height",height+"px");sheet.style.setProperty("--sera-sheet-bottom",Math.max(0,window.innerHeight-height-(viewport?.offsetTop??0))+"px");};
    const schedule=()=>{if(frame===null)frame=requestAnimationFrame(resize);};
    resize();viewport?.addEventListener("resize",schedule);viewport?.addEventListener("scroll",schedule);window.addEventListener("resize",schedule);
    return()=>{if(frame!==null)cancelAnimationFrame(frame);viewport?.removeEventListener("resize",schedule);viewport?.removeEventListener("scroll",schedule);window.removeEventListener("resize",schedule);sheet.style.removeProperty("--sera-sheet-height");sheet.style.removeProperty("--sera-sheet-bottom");sheet.style.removeProperty("--sera-drag-height");sheet.removeAttribute("data-sheet-dragging");sheet.removeAttribute("data-sheet-interacted");};
  },[]);
  useEffect(()=>{const sheet=ref.current?.parentElement;if(!sheet)return;sheet.toggleAttribute("data-sheet-expanded",expanded);return()=>sheet.removeAttribute("data-sheet-expanded");},[expanded]);
  function finish(id:number,cancelled=false,y?:number){
    const current=drag.current;if(!current||current.id!==id)return;
    drag.current=null;
    const sheet=ref.current?.parentElement;
    sheet?.style.removeProperty("--sera-drag-height");sheet?.removeAttribute("data-sheet-dragging");
    suppressClick.current=current.moved||cancelled;
    if(cancelled||y===undefined)return;
    const delta=y-current.y;
    if(Math.abs(delta)<35)return;
    suppressClick.current=true;
    if(delta<0)setExpanded(true);else if(expanded)setExpanded(false);else if(delta>55)onClose();
  }
  return <button ref={ref} type="button" className="sera-signature-grip" aria-label={expanded?"Collapse sheet":"Expand sheet"} aria-expanded={expanded} disabled={disabled}
    onPointerDown={e=>{if(!e.isPrimary||e.button!==0)return;const sheet=e.currentTarget.parentElement;if(!sheet)return;suppressClick.current=false;drag.current={id:e.pointerId,y:e.clientY,height:sheet.getBoundingClientRect().height,moved:false};e.currentTarget.setPointerCapture(e.pointerId);}}
    onPointerMove={e=>{const current=drag.current;if(!current||current.id!==e.pointerId)return;const delta=e.clientY-current.y;if(!current.moved&&Math.abs(delta)<6)return;current.moved=true;const sheet=e.currentTarget.parentElement;if(!sheet||!window.matchMedia("(max-width: 700px)").matches)return;const max=Math.max(0,(window.visualViewport?.height??window.innerHeight)-8);const min=Math.min(180,max);sheet.setAttribute("data-sheet-dragging","true");sheet.setAttribute("data-sheet-interacted","true");sheet.style.setProperty("--sera-drag-height",Math.max(min,Math.min(max,current.height-delta))+"px");}}
    onPointerCancel={e=>finish(e.pointerId,true)}
    onLostPointerCapture={e=>finish(e.pointerId,true)}
    onPointerUp={e=>finish(e.pointerId,false,e.clientY)}
    onClick={e=>{if(suppressClick.current&&e.detail!==0){suppressClick.current=false;return;}suppressClick.current=false;setExpanded(v=>!v);}}><span aria-hidden="true"/></button>;
}
