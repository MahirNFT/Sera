export const VIDEO_BUCKET = "sera-video-media";
export const VIDEO_PROCESSED_BUCKET = "sera-video-processed";
export const VIDEO_MAX_BYTES = 40_000_000;
export const VIDEO_MAX_SECONDS = 120;
export const VIDEO_MIME = "video/mp4";
export const VIDEO_CAPTION_MAX = 2200;
export const videoPathPattern = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\/([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})\.mp4$/i;
export function validVideoInput(size: unknown, mime: unknown): boolean {
  return Number.isSafeInteger(size) && Number(size) >= 1 && Number(size) <= VIDEO_MAX_BYTES && mime === VIDEO_MIME;
}
export function validVideoPath(path: unknown, owner: string): path is string {
  return typeof path === "string" && path.startsWith(owner + "/") && videoPathPattern.test(path);
}
export function validDuration(seconds: unknown): seconds is number {
  return typeof seconds === "number" && Number.isFinite(seconds) && Number.isInteger(seconds) && seconds >= 1 && seconds <= VIDEO_MAX_SECONDS;
}
