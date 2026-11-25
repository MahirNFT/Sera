import {createHash} from "node:crypto";
import {commentMediaReady} from "@/lib/social/comment-media-ready";
import {commentMediaMember} from "@/lib/social/comment-media-member";
import {moderationWriter} from "@/lib/moderation/writer";
import {uuid} from "@/lib/social/validation";
export const runtime="nodejs";
export const dynamic="force-dynamic";
const headers={"Cache-Control":"private, no-store","X-Content-Type-Options":"nosniff","Vary":"Authorization, Cookie","Cross-Origin-Resource-Policy":"same-origin"};
const missing=()=>new Response(null,{status:404,headers});
export async function GET(request:Request,{params}:{params:Promise<{id:string}>}){
 if(!commentMediaReady())return missing();
 const {id}=await params;if(!uuid(id))return missing();
 const member=await commentMediaMember(request),writer=moderationWriter();if(!member||!writer)return missing();
 const {data:row,error}=await member.db.rpc("sera_comment_media_access",{p_id:id});
 if(error||!row||!["image/webp","image/gif"].includes(row.mime)||typeof row.path!=="string"||!Number.isInteger(row.bytes)||row.bytes<1||row.bytes>2000000)return missing();
 const [owner,name,...rest]=row.path.split("/");
 if(!uuid(owner)||rest.length||name!==id+(row.mime==="image/gif"?".gif":".webp"))return missing();
 const {data:blob,error:readError}=await writer.storage.from("sera-comment-media-private").download(row.path);
 if(readError||!blob||blob.size!==row.bytes)return missing();
 const bytes=Buffer.from(await blob.arrayBuffer());
 if(createHash("sha256").update(bytes).digest("hex")!==row.sha256)return missing();
 // Recheck immediately before delivery to reduce approval/removal/audience races.
 const fresh=await member.db.rpc("sera_comment_media_access",{p_id:id});
 if(fresh.error||fresh.data?.sha256!==row.sha256||fresh.data?.path!==row.path)return missing();
 return new Response(new Uint8Array(bytes),{headers:{...headers,"Content-Type":row.mime,"Content-Length":String(bytes.length)}});
}
