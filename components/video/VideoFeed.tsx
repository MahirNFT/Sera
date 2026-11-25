"use client";
import { useEffect, useRef, useState } from "react";
import Link from "next/link";
import { Volume2, VolumeX, Play, Pause, Share2, BriefcaseBusiness, Clapperboard } from "lucide-react";
import { MemberAvatar } from "@/components/activity/avatar";
import { VideoReactionButton } from "./VideoReactionButton";
import { CommentMediaComposer } from "@/components/social/CommentMediaComposer";
import { ApprovedCommentMedia } from "@/components/social/ApprovedCommentMedia";

export type VideoFeedItem = {
  id: string; authorId: string; name: string; photo: string | null;
  caption: string; src: string; publishedAt: string; cvTitle?: string | null;
};
export function VideoFeed({ videos }: { videos: VideoFeedItem[]; userId: string }) {
  const [active, setActive] = useState(0);
  const [muted, setMuted] = useState(true);
  const [paused, setPaused] = useState(false);
  const [message, setMessage] = useState("");
  const refs = useRef(new Map<number, HTMLVideoElement>());
  useEffect(() => {
    const observer = new IntersectionObserver((entries) => {
      let best: { index: number; ratio: number } | undefined;
      for (const entry of entries) {
        const index = Number((entry.target as HTMLElement).dataset.index);
        if (entry.intersectionRatio > (best?.ratio ?? 0.65)) best = { index, ratio: entry.intersectionRatio };
      }
      if (best) { setActive(best.index); setPaused(false); }
    }, { threshold: [0, 0.25, 0.65, 0.9] });
    refs.current.forEach(el => observer.observe(el));
    return () => observer.disconnect();
  }, [videos]);
  useEffect(() => {
    const sync = () => refs.current.forEach((el, index) => {
      if (index === active && !paused && document.visibilityState === "visible") {
        el.muted = muted;
        void el.play().catch(() => setPaused(true));
      } else el.pause();
    });
    sync();
    document.addEventListener("visibilitychange", sync);
    return () => document.removeEventListener("visibilitychange", sync);
  }, [active, muted, paused]);
  const share = async (video: VideoFeedItem) => {
    const url = location.origin + "/videos?clip=" + encodeURIComponent(video.id);
    try {
      if (navigator.share) await navigator.share({ title: "Sera Video", text: video.caption.slice(0, 120), url });
      else { await navigator.clipboard.writeText(url); setMessage("Video link copied"); }
    } catch { setMessage("Sharing cancelled or unavailable"); }
  };
  if (!videos.length) return <section className="sera-video-status"><Clapperboard size={36} aria-hidden="true"/><h2>The Sera stage is ready.</h2><p>Videos appear here after creator uploads have passed review. Be among the first to create.</p><Link className="sera-video-create-cta" href="/videos/create">Create your first video</Link></section>;
  return <><div className="sera-video-feed-intro"><strong>Latest videos</strong><span>{videos.length} available · Tap for playback controls</span></div><section className="sera-video-feed" aria-label="Latest community videos">
    {videos.map((video, index) => <article className="sera-video-scene" key={video.id} aria-label={"Video by " + video.name}>
      <div className="sera-video-stage">
        <video ref={el => { if (el) refs.current.set(index, el); else refs.current.delete(index); }}
          data-index={index} src={video.src} playsInline loop muted={muted}
          preload={index === 0 ? "metadata" : "none"}
          onClick={() => setPaused(v => !v)}
          onPlay={() => { if (index === active) setPaused(false); }}
          onError={() => { if (index === active) setMessage("This video could not load. Check your connection."); }}
          aria-label={"Video: " + video.caption} />
        <div className="sera-video-gradient" aria-hidden="true" />
        <div className="sera-video-chrome-top"><span className="sera-video-live-mark">Sera Video</span><span>{index+1} / {videos.length}</span></div>
        <div className="sera-video-rail">
          <VideoReactionButton id={video.id}/>
          <button type="button" onClick={() => setMuted(v => !v)} aria-label={muted ? "Unmute video" : "Mute video"}>{muted?<VolumeX/>:<Volume2/>}<span>Sound</span></button>
          <button type="button" onClick={() => setPaused(v => !v)} aria-label={paused && index === active ? "Play" : "Pause"}>{paused && index === active?<Play/>:<Pause/>}<span>{paused && index === active?"Play":"Pause"}</span></button>
          <button type="button" onClick={() => void share(video)} aria-label="Share video"><Share2/><span>Share</span></button>
          <Link href="/jobs" aria-label="Explore jobs"><BriefcaseBusiness/><span>Jobs</span></Link>
        </div>
        <div className="sera-video-caption">
          <Link className="sera-video-author" href={"/members/"+video.authorId}><MemberAvatar name={video.name} photo={video.photo} size={36}/><strong>{video.name}</strong></Link>
          {video.cvTitle&&<strong>Video CV · {video.cvTitle}</strong>}<p>{video.caption}</p><time dateTime={video.publishedAt}>{video.publishedAt ? new Date(video.publishedAt).toLocaleDateString() : ""}</time>
        </div>
      </div>
      <CommentMediaComposer videoId={video.id}/>
      <ApprovedCommentMedia videoId={video.id}/>
    </article>)}
  </section><p className="sera-video-help" role="status" aria-live="polite">{message}</p></>;
}
