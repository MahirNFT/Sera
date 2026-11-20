import { requiredProfile } from "@/lib/auth/profile";
import { VideoUpload } from "@/components/video/VideoUpload";
import "../video.css";
export const metadata = { title: "Create video | Sera", robots: { index: false, follow: false } };
export default async function VideoCreatePage() {
  await requiredProfile("/videos/create");
  return <VideoUpload />;
}
