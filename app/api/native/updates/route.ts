import { NextResponse } from "next/server";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

const channel = "https://okegwojigrtxadvgxpwm.supabase.co/functions/v1/sera-android-releases";
const host = "okegwojigrtxadvgxpwm.supabase.co";
const bucketPrefix = "/storage/v1/object/public/sera-android-releases/";
const headers = {
  "Cache-Control": "private, no-store, max-age=0",
  "Vary": "X-Sera-ABI",
  "X-Content-Type-Options": "nosniff",
};
const unavailable = () => NextResponse.json({ available: false }, { headers });
type PublishedUpdate = {
  available?: boolean;
  versionName?: string;
  versionCode?: number;
  apkUrl?: string;
  sha256?: string;
  notes?: string;
  highlights?: string[];
};

/** Only signed APKs promoted to the stable Sera Storage channel may be advertised. */
export async function GET(request: Request) {
  try {
    const abi = request.headers.get("x-sera-abi") === "arm64-v8a" ? "arm64-v8a" : "";
    const res = await fetch(channel, {
      headers: abi ? { "X-Sera-ABI": abi } : {},
      cache: "no-store",
      signal: AbortSignal.timeout(8000),
    });
    if (!res.ok) return unavailable();
    const release = await res.json() as PublishedUpdate;
    if (release.available !== true) return unavailable();
    const { versionName, versionCode, apkUrl, sha256 } = release;
    if (!versionName || !/^1\.0\.\d{1,5}$/.test(versionName) ||
        !Number.isSafeInteger(versionCode) || (versionCode ?? 0) <= 170 ||
        typeof apkUrl !== "string" ||
        typeof sha256 !== "string" || !/^[a-f0-9]{64}$/.test(sha256)) {
      return unavailable();
    }
    const url = new URL(apkUrl);
    const allowed = [
      bucketPrefix + versionName + "/SERA-" + versionName + ".apk",
      ...(abi ? [bucketPrefix + versionName + "/SERA-" + versionName + "-arm64-v8a.apk"] : []),
    ];
    if (url.protocol !== "https:" || url.hostname !== host ||
        url.port || url.username || url.password || url.search || url.hash ||
        !allowed.includes(url.pathname)) return unavailable();
    const highlights = (Array.isArray(release.highlights)
      ? release.highlights : String(release.notes ?? "").split("\n"))
      .filter((value): value is string => typeof value === "string")
      .map(value => value.trim().slice(0, 48))
      .filter(Boolean)
      .slice(0, 8);
    return NextResponse.json({
      available: true, versionCode, versionName,
      apkUrl, sha256, notes: highlights.join(" · "), highlights,
    }, { headers });
  } catch {
    return unavailable();
  }
}
