import Link from "next/link";
import { requiredProfile } from "@/lib/auth/profile";
import { memberCards } from "@/lib/activity/members";
import { serverClient } from "@/lib/supabase/server";
import { VideoFeed, type VideoFeedItem } from "@/components/video/VideoFeed";
import { VIDEO_BUCKET } from "@/lib/video/validation";
import "./video.css";

export const metadata = { title: "Sera Video", robots: { index: false, follow: false } };
export const dynamic = "force-dynamic";
export default async function Videos() {
  const { user } = await requiredProfile("/videos");
  const db = await serverClient();
  const result = await db.from("sera_videos")
    .select("id,author_id,caption,storage_path,published_at")
    .eq("status", "published")
    .order("published_at", { ascending: false })
    .order("id", { ascending: false }).limit(20);
  const authors = result.data ? await memberCards(result.data.map(v => v.author_id)) : new Map();
  const items: VideoFeedItem[] = [];
  for (const video of result.data || []) {
    const signed = await db.storage.from(VIDEO_BUCKET).createSignedUrl(video.storage_path, 1800);
    if (signed.error || !signed.data?.signedUrl) continue;
    const author = authors.get(video.author_id);
    items.push({
      id: video.id, authorId: video.author_id, name: author?.name || "Sera creator",
      photo: author?.photo || null, caption: video.caption, src: signed.data.signedUrl,
      publishedAt: video.published_at || "",
    });
  }
  return <main className="sera-video-page">
    <header className="sera-video-heading"><div className="sera-video-eyebrow">SERA / CREATE · DISCOVER · CONNECT</div><h1>Stories in motion<span>.</span></h1><p>Discover work, talent, and ideas through video.</p>
    <div className="sera-video-heading-actions"><Link className="sera-video-create-cta" href="/videos/create">＋ Create video</Link><Link href="/feed" className="sera-video-back-link">Community feed</Link></div></header>
    {result.error ? <section className="sera-video-status" role="alert"><h2>Videos are being prepared</h2><p>The video library is not yet available. Your existing Sera feed is unaffected.</p><Link href="/feed">Return to community</Link></section>
    : <VideoFeed videos={items} userId={user.id} />}
  </main>;
}
