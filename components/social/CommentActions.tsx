"use client";
import {useEffect,useRef,useState} from "react";
import {MoreHorizontal,Pencil,Trash2} from "lucide-react";
import {editComment,deleteComment} from "@/lib/social/actions";
import {ActionForm,Submit} from "./forms";

export function CommentActions({postId,commentId,body,canEdit,canDelete}:{
 postId:string;commentId:string;body:string;canEdit:boolean;canDelete:boolean
}){
 const [open,setOpen]=useState(false);
 const [editing,setEditing]=useState(false);
 const ref=useRef<HTMLDivElement>(null);
 useEffect(()=>{
  if(!open)return;
  const dismiss=(event:PointerEvent)=>{if(ref.current&&!ref.current.contains(event.target as Node))setOpen(false)};
  const escape=(event:KeyboardEvent)=>{if(event.key==="Escape")setOpen(false)};
  document.addEventListener("pointerdown",dismiss);
  document.addEventListener("keydown",escape);
  return()=>{document.removeEventListener("pointerdown",dismiss);document.removeEventListener("keydown",escape)};
 },[open]);
 if(!canEdit&&!canDelete)return null;
 return <>
  <div className="sera-comment-options" ref={ref}>
   <button type="button" className="sera-comment-more" aria-label="Comment options" aria-haspopup="menu" aria-expanded={open} onClick={()=>setOpen(o=>!o)}><MoreHorizontal size={19}/></button>
   {open&&<div className="sera-comment-popover" role="menu" aria-label="Comment actions">
    {canEdit&&<button type="button" role="menuitem" onClick={()=>{setOpen(false);setEditing(true)}}><Pencil size={17}/>Edit comment</button>}
    {canDelete&&<ActionForm action={deleteComment} fields={{post_id:postId,comment_id:commentId}} confirm="Remove this comment and its replies?"><Submit className="sera-comment-delete"><Trash2 size={17}/>Delete comment</Submit></ActionForm>}
   </div>}
  </div>
  {editing&&<ActionForm action={editComment} fields={{post_id:postId,comment_id:commentId}}>
   <label className="sera-comment-edit-field">Edit your comment<textarea autoFocus name="body" maxLength={2000} required defaultValue={body} rows={3}/></label>
   <div className="sera-comment-edit-controls"><button type="button" onClick={()=>setEditing(false)}>Cancel</button><Submit>Save changes</Submit></div>
  </ActionForm>}
 </>;
}
