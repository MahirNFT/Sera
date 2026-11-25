/** Comment policy applies to regular posts, video posts and replies.
 * Images, GIFs and stickers require a dedicated validated media pipeline.
 * Until that pipeline is enabled, existing comment endpoints accept text only.
 * Video/audio/document attachments are never accepted by comment endpoints.
 */
export const COMMENT_CONTENT_KINDS = ["text","image","sticker","gif","emoji"] as const;
export const COMMENT_IMAGE_MIME_TYPES = ["image/jpeg","image/png","image/webp","image/gif"] as const;
export const COMMENT_ATTACHMENT_ERROR = "Comment attachments are unavailable. Video, audio and document attachments are not permitted.";
const nativeFields = new Set(["post_id","parent_id","body","action","comment_id"]);
export function validNativeTextCommentPayload(input:Record<string,unknown>):boolean {
 return Object.keys(input).every(key=>nativeFields.has(key)) &&
  (input.body===undefined||typeof input.body==="string");
}
const webFields = new Set(["post_id","parent_id","body","comment_id"]);
export function validWebTextCommentPayload(form:FormData):boolean {
 // Next.js adds internal $ACTION_ metadata for server actions.
 for(const [key,value] of form.entries()){
  if(typeof value!=="string")return false;
  if(!webFields.has(key)&&!key.startsWith("$ACTION_"))return false;
 }
 return true;
}
