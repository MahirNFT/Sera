export type ThreadKind="text"|"image"|"sticker"|"gif";
export type ThreadRow={id:string;author_id:string;parent_id:string|null;body:string;created_at:string;kind:ThreadKind;mine:boolean};
export function isThreadRow(v:unknown):v is ThreadRow{
 if(!v||typeof v!=="object")return false;
 const r=v as Partial<ThreadRow>;
 return typeof r.id==="string"&&typeof r.author_id==="string"&&typeof r.body==="string"&&typeof r.created_at==="string"&&typeof r.mine==="boolean"&&(r.parent_id===null||typeof r.parent_id==="string")&&["text","image","sticker","gif"].includes(r.kind??"");
}
export function orderedThreadRows(rows:ThreadRow[]):ThreadRow[]{
 return [...rows].sort((a,b)=>Date.parse(b.created_at)-Date.parse(a.created_at)||b.id.localeCompare(a.id)||a.kind.localeCompare(b.kind));
}
