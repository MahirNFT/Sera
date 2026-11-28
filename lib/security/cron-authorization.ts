import { createHash, timingSafeEqual } from "node:crypto";

/** Fixed-size digest comparison; never log credentials or authorize absent secrets. */
export function hasCronAuthorization(header: string | null, secret: string | undefined): boolean {
  if (!secret || !secret.trim() || !header || header.length > 8192) return false;
  const digest = (value: string) => createHash("sha256").update(value, "utf8").digest();
  return timingSafeEqual(digest(header), digest(`Bearer ${secret}`));
}
