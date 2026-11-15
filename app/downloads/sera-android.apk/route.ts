import { NextRequest, NextResponse } from "next/server";
import { androidAssetUrl, isAndroidAbi, readAndroidManifest } from "@/lib/native-release-distribution";

export const dynamic = "force-dynamic";
const REPO = "Mahiruni/Sera";

/** First-party stable download URL for older SERA Android clients. */
export async function GET(request: NextRequest) {
  const version = request.nextUrl.searchParams.get("version") || "";
  if (!/^\d+\.\d+\.\d+$/.test(version))
    return new NextResponse("Invalid version", { status: 400 });
  const abi = request.nextUrl.searchParams.get("abi") || "universal";
  if (abi !== "universal" && !isAndroidAbi(abi)) return new NextResponse("Invalid ABI", { status: 400 });
  const manifest = await readAndroidManifest(version);
  if (manifest) return NextResponse.redirect(androidAssetUrl(version, abi), {status: 302, headers: {"Cache-Control":"no-store"}});
  if (abi !== "universal") return new NextResponse("Release unavailable", {status: 404});
  const tag = `android-v${version}`;
  const asset = `SERA-${version}.apk`;
  const url = `https://github.com/${REPO}/releases/download/${tag}/${asset}`;
  // A fixed repository and validated version prevent open redirects.
  return NextResponse.redirect(url, { status: 302, headers: { "Cache-Control": "no-store" } });
}
