// Signed, non-overwriting TUS transport. Checkpoints are retained only in memory.
export const VIDEO_CHUNK_BYTES = 6 * 1024 * 1024;
export type VideoCheckpoint = { url: string; size: number; path: string };
export type TransferInput = {
  endpoint: string; file: Blob; path: string; signature: string;
  checkpoint?: VideoCheckpoint; onCheckpoint: (c: VideoCheckpoint) => void;
  onProgress: (sent: number, total: number) => void;
  fetcher?: typeof fetch; signal?: AbortSignal;
};
export function videoTusEndpoint(projectUrl: string): string {
  const u = new URL(projectUrl);
  if (u.protocol !== "https:" || !/^[a-z0-9]+\.supabase\.co$/.test(u.hostname))
    throw new Error("Invalid video storage host.");
  return "https://" + u.hostname.replace(".supabase.co", ".storage.supabase.co") + "/storage/v1/upload/resumable";
}
function safeUploadUrl(value: string, endpoint: string): string {
  const u = new URL(value, endpoint), base = new URL(endpoint);
  if (u.origin !== base.origin || !u.pathname.startsWith(base.pathname + "/") || u.username || u.password || u.hash)
    throw new Error("Invalid upload checkpoint.");
  return u.toString();
}
function offsetOf(response: Response, size: number): number {
  const raw = response.headers.get("Upload-Offset");
  if (raw === null || !/^\d+$/.test(raw)) throw new Error("Missing upload offset.");
  const value = Number(raw);
  if (!Number.isSafeInteger(value) || value < 0 || value > size) throw new Error("Invalid upload offset.");
  return value;
}
export async function transferVideo(input: TransferInput): Promise<void> {
  const request = input.fetcher ?? fetch;
  const {file, endpoint, path, signature, signal} = input;
  if (file.size < 1 || file.size > 40_000_000 || !/^[a-f0-9-]{36}\/[a-f0-9-]{36}\.mp4$/i.test(path))
    throw new Error("Invalid video transfer.");
  const headers = {"Tus-Resumable":"1.0.0","x-signature":signature};
  let url: string;
  if (input.checkpoint) {
    if (input.checkpoint.path !== path || input.checkpoint.size !== file.size) throw new Error("Checkpoint does not match file.");
    url = safeUploadUrl(input.checkpoint.url, endpoint);
  } else {
    const metadata = [["bucketName","sera-video-media"],["objectName",path],["contentType","video/mp4"],["cacheControl","3600"]]
      .map(([k,v])=>k+" "+btoa(v)).join(",");
    const created = await request(endpoint,{method:"POST",headers:{...headers,"Upload-Length":String(file.size),"Upload-Metadata":metadata},signal,redirect:"error"});
    if (created.status !== 201) throw new Error("Could not create resumable upload.");
    const location = created.headers.get("Location");
    if (!location) throw new Error("Upload checkpoint missing.");
    url = safeUploadUrl(location,endpoint);
    input.onCheckpoint({url,size:file.size,path});
  }
  // HEAD is authoritative even after a lost PATCH response.
  const head = await request(url,{method:"HEAD",headers,signal,redirect:"error"});
  if (!head.ok || head.headers.get("Upload-Length")!==String(file.size)) throw new Error("Upload checkpoint expired or unavailable.");
  let offset=offsetOf(head,file.size);
  input.onProgress(offset,file.size);
  while(offset<file.size) {
    const end=Math.min(offset+VIDEO_CHUNK_BYTES,file.size);
    const response=await request(url,{method:"PATCH",headers:{...headers,"Content-Type":"application/offset+octet-stream","Upload-Offset":String(offset)},body:file.slice(offset,end),signal,redirect:"error"});
    if(response.status!==204)throw new Error("Transfer interrupted. Resume to retry.");
    const next=offsetOf(response,file.size);
    if(next!==end)throw new Error("Unexpected upload offset. Resume to verify.");
    offset=next;
    input.onProgress(offset,file.size);
  }
}
