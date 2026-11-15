const ROOT = "https://okegwojigrtxadvgxpwm.supabase.co/storage/v1/object/public/sera-android-releases";
const ABI = ["arm64-v8a", "armeabi-v7a", "x86", "x86_64"] as const;
type Abi = typeof ABI[number];
type Asset = { sha256: string; size: number };
export type AndroidManifest = { versionName: string; versionCode: number; assets: Record<string, Asset>; highlights: string[] };
export function isAndroidVersion(value: string) { return /^\d+\.\d+\.\d+$/.test(value); }
export function isAndroidAbi(value: string): value is Abi { return (ABI as readonly string[]).includes(value); }
export function parseAndroidManifest(raw: unknown): AndroidManifest | null {
  if (!raw || typeof raw !== "object") return null;
  const x = raw as Partial<AndroidManifest>;
  if (typeof x.versionName !== "string" || !isAndroidVersion(x.versionName) || !Number.isSafeInteger(x.versionCode) || (x.versionCode ?? 0) < 2 || !x.assets || typeof x.assets !== "object") return null;
  const assets: Record<string, Asset> = {};
  for (const key of ["universal", ...ABI]) {
    const a = x.assets[key];
    if (!a || typeof a.sha256 !== "string" || !/^[a-f0-9]{64}$/.test(a.sha256) || !Number.isSafeInteger(a.size) || a.size <= 0 || a.size > 50_000_000) return null;
    assets[key] = {sha256: a.sha256, size: a.size};
  }
  const highlights = Array.isArray(x.highlights) ? x.highlights.filter((s): s is string => typeof s === "string" && s.length <= 48 && s.split(/\s+/).length <= 4 && /^[a-zA-Z0-9 &-]+$/.test(s)).slice(0, 8) : [];
  return {versionName: x.versionName, versionCode: x.versionCode!, assets, highlights};
}
export async function readAndroidManifest(version?: string): Promise<AndroidManifest | null> {
  if (version && !isAndroidVersion(version)) return null;
  try {
    const res = await fetch(ROOT + (version ? "/releases/" + version + "/manifest.json" : "/latest.json"), { cache: "no-store", signal: AbortSignal.timeout(7000), redirect: "error" });
    if (!res.ok) return null;
    const manifest = parseAndroidManifest(await res.json());
    return manifest && (!version || manifest.versionName === version) ? manifest : null;
  } catch { return null; }
}
export function androidAssetUrl(version: string, abi: string) {
  if (!isAndroidVersion(version) || (abi !== "universal" && !isAndroidAbi(abi))) throw new Error("Invalid Android asset");
  return ROOT + "/releases/" + version + "/SERA-" + version + (abi === "universal" ? "" : "-" + abi) + ".apk";
}
export function firstPartyAndroidUpdate(manifest: AndroidManifest, abi: string) {
  const selected = isAndroidAbi(abi) ? abi : "universal";
  const highlights = manifest.highlights.length ? manifest.highlights : ["Signed Sera update"];
  return { available: true, versionCode: manifest.versionCode, versionName: manifest.versionName,
    apkUrl: "https://sera.hisabtech.com/downloads/sera-android.apk?version=" + manifest.versionName + (selected === "universal" ? "" : "&abi=" + selected),
    sha256: manifest.assets[selected].sha256, notes: highlights.join(" · "), highlights };
}
