"use client";
import { useEffect, useRef, useState } from "react";
import Link from "next/link";
import { transferVideo, videoTusEndpoint, type VideoCheckpoint } from "@/lib/video/resumable";
import { Clapperboard, UploadCloud, ShieldCheck, ArrowLeft } from "lucide-react";
import { VIDEO_BUCKET, VIDEO_MAX_BYTES, VIDEO_MAX_SECONDS, VIDEO_MIME, VIDEO_CAPTION_MAX } from "@/lib/video/validation";

export function VideoUpload() {
  const [file, setFile] = useState<File | null>(null);
  const [preview, setPreview] = useState("");
  const [duration, setDuration] = useState(0);
  const [caption, setCaption] = useState("");
  const [status, setStatus] = useState("");
  const [busy, setBusy] = useState(false);
  const [success, setSuccess] = useState(false);
  const [trackedVideoId, setTrackedVideoId] = useState<string | null>(null);
  const input = useRef<HTMLInputElement>(null);
  const claimRef = useRef<{id:string;path:string;token:string}|null>(null);
  const checkpoint = useRef<VideoCheckpoint|undefined>(undefined);
  const [progress,setProgress] = useState<number|null>(null);
  useEffect(() => () => { if (preview) URL.revokeObjectURL(preview); }, [preview]);
  useEffect(() => {
    if (!trackedVideoId) return;
    let cancelled = false;
    let timer: ReturnType<typeof setTimeout>;
    let attempts = 0;
    const poll = async () => {
      if (cancelled) return;
      attempts += 1;
      try {
        const response = await fetch("/api/videos/status?id=" + encodeURIComponent(trackedVideoId), {
          cache: "no-store",
        });
        if (!cancelled && response.ok) {
          const data = await response.json() as {
            status?: string; originalBytes?: number | null; processedBytes?: number | null;
          };
          if (data.status === "transcoding") setStatus("Compressing your video securely…");
          if (data.status === "processing") setStatus("Your video is queued for compression.");
          if (data.status === "processing_failed") {
            setStatus("Video processing could not complete. Your upload is still private.");
            return;
          }
          if (data.status === "pending_review" || data.status === "published") {
            const savedPercent = data.originalBytes && data.processedBytes != null
              ? Math.max(0, Math.round((1 - data.processedBytes / data.originalBytes) * 100))
              : 0;
            const compressionSummary = savedPercent > 0
              ? " Compressed " + savedPercent + "% smaller."
              : " Video format prepared.";
            setStatus(data.status === "published"
              ? "Your video has been published." + compressionSummary
              : "Video processing complete." + compressionSummary + " Awaiting moderation review.");
            return;
          }
        }
      } catch {
        // A transient status request failure must not cancel server-side compression.
      }
      if (cancelled) return;
      if (attempts >= 40) {
        setStatus("Your video remains private while processing continues. Please check again later.");
        return;
      }
      timer = setTimeout(() => { void poll(); }, 6000);
    };
    timer = setTimeout(() => { void poll(); }, 1500);
    return () => { cancelled = true; clearTimeout(timer); };
  }, [trackedVideoId]);
  const pick = (candidate?: File) => {
    claimRef.current=null; checkpoint.current=undefined; setProgress(null);
    setTrackedVideoId(null); setSuccess(false); setStatus(""); setDuration(0); setFile(null); setPreview("");
    if (!candidate) return;
    if (candidate.type !== VIDEO_MIME || candidate.size < 1 || candidate.size > VIDEO_MAX_BYTES) {
      setStatus("Please select an MP4 video up to 40 MB."); return;
    }
    setFile(candidate);
    setPreview(URL.createObjectURL(candidate));
  };
  async function upload(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!file || !Number.isInteger(duration) || duration < 1 || duration > VIDEO_MAX_SECONDS || busy) {
      setStatus("Choose an MP4 video up to 2 minutes long."); return;
    }
    const url = process.env.NEXT_PUBLIC_SUPABASE_URL;
    if (!url) { setStatus("Video storage is not yet configured."); return; }
    setBusy(true); setStatus("Preparing your secure upload…");
    try {
      let claim=claimRef.current;
      if (!claim) {
        const reserve = await fetch("/api/videos", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ action: "reserve", size: file.size, mime: file.type }) });
        const response = await reserve.json() as { id?: string; path?: string; token?: string; error?: string };
        if (!reserve.ok || !response.path || !response.token || !response.id) throw new Error(response.error || "Could not prepare upload.");
        claim={id:response.id,path:response.path,token:response.token};
        claimRef.current=claim;
      }
      setStatus("Uploading your video securely… Keep this screen open.");
      await transferVideo({endpoint:videoTusEndpoint(url),file,path:claim.path,signature:claim.token,
        checkpoint:checkpoint.current,onCheckpoint:c=>{checkpoint.current=c},
        onProgress:(sent,total)=>setProgress(Math.floor(sent*100/total))});
      setStatus("Queuing your video for compression…");
      const finish = await fetch("/api/videos", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ action: "finish", id: claim.id, path: claim.path, mime: file.type, size: file.size, duration, caption }) });
      const submitted = await finish.json() as { error?: string };
      if (!finish.ok) throw new Error(submitted.error || "Video submission failed.");
      claimRef.current=null;checkpoint.current=undefined;setProgress(null);
      setSuccess(true); setFile(null); setPreview(""); setCaption(""); if (input.current) input.current.value = "";
      setStatus("Upload received. Sera will compress it first, then submit it for moderation. It stays private until approved.");
      setTrackedVideoId(claim.id);
    } catch (error) { setStatus(error instanceof Error ? error.message : "Video upload failed. Please retry."); }
    finally { setBusy(false); }
  }
  return <div className="sera-video-upload-page">
    <Link className="sera-video-upload-back" href="/videos"><ArrowLeft size={17}/> Back to videos</Link>
    <div className="sera-video-upload-title"><span className="sera-video-eyebrow">SERA CREATOR STUDIO · EARLY ACCESS</span><h1>Every story starts here<span>.</span></h1><p>Show the community what you are building, learning or creating.</p></div>
    <form className="sera-video-upload-form" onSubmit={e=>void upload(e)}>
      <div className="sera-video-upload-preview">
        {preview ? <video controls playsInline muted src={preview} onLoadedMetadata={e=>{const n=Math.ceil(e.currentTarget.duration);setDuration(Number.isFinite(n)?n:0);if(!Number.isFinite(n)||n>VIDEO_MAX_SECONDS)setStatus("Please choose a video no longer than 2 minutes.");}} /> : <div className="sera-video-upload-placeholder"><Clapperboard size={40}/><strong>Your next Sera video</strong><span>Portrait video recommended · MP4 · Up to 2 min</span></div>}
      </div>
      <div className="sera-video-upload-fields">
        <label className="sera-video-file-label"><UploadCloud size={20}/><span>{file ? "Replace video" : "Choose video"}</span><input ref={input} type="file" accept=".mp4,video/mp4" disabled={busy} onChange={e=>pick(e.target.files?.[0])}/></label>
        <small>Maximum 40 MB per video. Wi-Fi recommended for large uploads. Interrupted transfers can resume while this page remains open. Keep this page open; background uploads are not yet supported.</small>
        <label className="sera-video-caption-label">Caption<textarea value={caption} maxLength={VIDEO_CAPTION_MAX} onChange={e=>setCaption(e.target.value)} placeholder="Tell your story, share an idea or showcase your skills…" rows={5} disabled={busy}/><small>{caption.length} / {VIDEO_CAPTION_MAX}</small></label>
        <div className="sera-video-review-note"><ShieldCheck size={21}/><div><strong>Safe, private by default</strong><p>Videos are compressed in private storage before moderation review. They never become public automatically. Profiles, messages and jobs remain unchanged.</p></div></div>
        <button className="sera-video-upload-submit" type="submit" disabled={!file||busy||duration<1||duration>VIDEO_MAX_SECONDS}>{busy?"Uploading…":progress!==null?"Resume upload":"Upload video securely"}</button>
        {progress!==null&&<progress value={progress} max={100} aria-label="Confirmed upload progress">{progress}%</progress>}
        <p role="status" aria-live="polite" className={success?"sera-video-success":"sera-video-form-status"}>{status}</p>
        {success&&<Link href="/videos">Return to Sera Video</Link>}
      </div>
    </form>
  </div>;
}
