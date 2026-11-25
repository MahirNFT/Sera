import Link from "next/link";
import { requiredProfile } from "@/lib/auth/profile";
import { memberCards } from "@/lib/activity/members";
import { serverClient } from "@/lib/supabase/server";
import { VideoFeed, type VideoFeedItem } from "@/components/video/VideoFeed";
import { VIDEO_PROCESSED_BUCKET } from "@/lib/video/validation";
import "./video.css";

export const metadata = { title: "Sera Video", robots: { index: false, follow: false } };
export const dynamic = "force-dynamic";
export default async function Videos({ searchParams }: { searchParams: Promise<{ clip?: string; kind?: string }> }) {
  const { clip, kind } = await searchParams;
  const selectedClip = typeof clip === "string" && /^[0-9a-f]{8}-[0-9a-f-]{27}$/i.test(clip) ? clip : null;
  const { user } = await requiredProfile("/videos");
  const db = await serverClient();
  let query = db.from("sera_videos")
    .select("id,author_id,caption,processed_storage_path,published_at,video_cv_title")
    .eq("status", "published").not("processed_storage_path", "is", null);
  if (selectedClip) query = query.eq("id", selectedClip);
  if (kind === "cv") query = query.filter("video_cv_title", "not.is", "null");
  const result = await query
    .order("published_at", { ascending: false })
    .order("id", { ascending: false }).limit(20);
  const authors = result.data ? await memberCards(result.data.map(v => v.author_id)) : new Map();
  const items: VideoFeedItem[] = [];
  for (const video of result.data || []) {
    if (!video.processed_storage_path) continue;
    const signed = await db.storage.from(VIDEO_PROCESSED_BUCKET).createSignedUrl(video.processed_storage_path, 1800);
    if (signed.error || !signed.data?.signedUrl) continue;
    const author = authors.get(video.author_id);
    items.push({
      id: video.id, authorId: video.author_id, name: author?.name || "Sera creator",
      photo: author?.photo || null, caption: video.caption, src: signed.data.signedUrl,
      publishedAt: video.published_at || "", cvTitle: video.video_cv_title || null,
    });
  }
  return <div className="sera-video-page">
    <header className="sera-video-heading"><div className="sera-video-eyebrow">SERA / CREATE · DISCOVER · CONNECT</div><h1>Stories in motion<span>.</span></h1><p>Discover work, talent, and ideas through video.</p>
    <div className="sera-video-heading-actions"><Link className="sera-video-create-cta" href="/videos/create">＋ Create video</Link><Link href="/feed" className="sera-video-back-link">Community feed</Link><Link href={kind==="cv"?"/videos":"/videos?kind=cv"} className="sera-video-back-link">{kind==="cv"?"All videos":"Video CVs"}</Link></div></header>
    {result.error ? <section className="sera-video-status" role="alert"><h2>Videos are being prepared</h2><p>The video library is not yet available. Your existing Sera feed is unaffected.</p><Link href="/feed">Return to community</Link></section>
    : <VideoFeed videos={items} userId={user.id} />}
  </div>;
}
