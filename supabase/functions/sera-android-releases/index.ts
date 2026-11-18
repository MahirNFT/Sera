import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2.119.0";
import { createRemoteJWKSet, jwtVerify } from "npm:jose@5.9.6";

/**
 * Sera public Android binaries are distributed independently of the PRIVATE
 * source repository. A GitHub OIDC identity from the actual signed-release
 * workflow is required for every write; no permanent upload credential in CI.
 */
const ORIGIN = "https://token.actions.githubusercontent.com";
const AUDIENCE = "sera-android-release-upload";
const PROJECT = "okegwojigrtxadvgxpwm";
const REPO = "MahirfxCapital/Sera";
const REPO_ID = "1449254410";
const WORKFLOW = REPO + "/.github/workflows/sera-native-release.yml@";
const BRANCH_MAIN = "refs/heads/main";
const BRANCH_CANDIDATE = "refs/heads/feature/sera-signature-identity-2";
const BUCKET = "sera-android-releases";
const PROJECT_URL = "https://" + PROJECT + ".supabase.co";
const JWKS = createRemoteJWKSet(new URL(ORIGIN + "/.well-known/jwks"));
const commonHeaders = {
  "Content-Type": "application/json",
  "Cache-Control": "no-store",
  "X-Content-Type-Options": "nosniff"
};
type Asset = { name: string; sha256: string; size: number; url?: string };
type ReleaseBody = {
  action: string;
  versionName?: string;
  versionCode?: number;
  sourceSha?: string;
  type?: string;
  assets?: Asset[];
  notes?: string;
};
function response(payload: unknown, status = 200) {
  return new Response(JSON.stringify(payload), { status, headers: commonHeaders });
}
function versionValid(name: unknown, code: unknown): name is string {
  return typeof name === "string" &&
    /^1\.0\.[0-9]{1,5}$/.test(name) &&
    typeof code === "number" && Number.isSafeInteger(code) &&
    code > 170 && code <= 1000000;
}
function expectedName(version: string, type: string) {
  if (type === "universal") return "SERA-" + version + ".apk";
  if (type === "arm64-v8a") return "SERA-" + version + "-arm64-v8a.apk";
  return null;
}
function publicUrl(version: string, filename: string) {
  return PROJECT_URL + "/storage/v1/object/public/" + BUCKET +
    "/" + version + "/" + filename;
}
async function authorizedRef(req: Request, sourceSha: string): Promise<string> {
  const match = /^Bearer ([A-Za-z0-9._-]+)$/.exec(req.headers.get("authorization") || "");
  if (!match) throw Error("Missing Github OIDC");
  const { payload } = await jwtVerify(match[1], JWKS, {
    issuer: ORIGIN, audience: AUDIENCE, algorithms: ["RS256"]
  });
  const ref = String(payload.ref || "");
  const claimSha = String(payload.sha || "");
  if (String(payload.repository_id) !== REPO_ID ||
      payload.repository !== REPO ||
      payload.event_name !== "push" ||
      payload.repository_visibility !== "private" ||
      ![BRANCH_MAIN, BRANCH_CANDIDATE].includes(ref) ||
      payload.workflow_ref !== WORKFLOW + ref ||
      !/^[a-f0-9]{40}$/.test(sourceSha) ||
      claimSha !== sourceSha) {
    throw Error("Unauthorized GitHub release job");
  }
  return ref;
}
async function sha256(buffer: ArrayBuffer): Promise<string> {
  const bytes = new Uint8Array(await crypto.subtle.digest("SHA-256", buffer));
  return Array.from(bytes, b => b.toString(16).padStart(2, "0")).join("");
}
Deno.serve(async (request: Request) => {
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!serviceKey) return response({ error: "Distribution unavailable" }, 503);
  const client = createClient(PROJECT_URL, serviceKey, {
    auth: { persistSession: false, autoRefreshToken: false }
  });

  if (request.method === "GET") {
    const { data, error } = await client.from("sera_android_releases")
      .select("version_code, version_name, assets, notes")
      .eq("channel", "stable").order("version_code", { ascending: false })
      .limit(1).maybeSingle();
    if (error || !data) return response({ available: false });
    const assets = data.assets as Record<string, Asset>;
    const variant = request.headers.get("x-sera-abi") === "arm64-v8a"
      ? assets["arm64-v8a"] : undefined;
    const chosen = variant || assets.universal;
    if (!chosen) return response({ available: false });
    return response({
      available: true, versionCode: data.version_code,
      versionName: data.version_name,
      apkUrl: chosen.url, sha256: chosen.sha256,
      notes: data.notes, highlights: data.notes.split("\n").filter(Boolean).slice(0, 8)
    });
  }
  if (request.method !== "POST") return response({ error: "Method not allowed" }, 405);

  let body: ReleaseBody;
  try {
    const raw = await request.text();
    if (raw.length > 8000) return response({ error: "Request too large" }, 413);
    body = JSON.parse(raw) as ReleaseBody;
  } catch { return response({ error: "Malformed JSON" }, 400); }
  if (!versionValid(body.versionName, body.versionCode) ||
      typeof body.sourceSha !== "string")
    return response({ error: "Invalid version or commit" }, 400);
  const version = body.versionName;
  const versionCode = body.versionCode as number;
  let ref: string;
  try { ref = await authorizedRef(request, body.sourceSha); }
  catch { return response({ error: "Unauthorized release workflow" }, 403); }

  if (body.action === "sign-upload") {
    const name = expectedName(version, body.type || "");
    if (!name) return response({ error: "Invalid signed asset" }, 400);
    const path = version + "/" + name;
    const { data, error } = await client.storage.from(BUCKET)
      .createSignedUploadUrl(path);
    if (error || !data) return response({ error: "Cannot authorize upload" }, 503);
    return response({ uploadUrl: data.signedUrl, filename: name });
  }

  if (body.action !== "publish")
    return response({ error: "Unknown action" }, 400);
  if (!Array.isArray(body.assets) || body.assets.length !== 2)
    return response({ error: "Both signed APK assets are required" }, 400);
  const verified: Record<string, Asset> = {};
  for (const type of ["universal", "arm64-v8a"]) {
    const name = expectedName(version, type);
    const item = body.assets.find(a => a && a.name === name);
    if (!item || !/^[a-f0-9]{64}$/.test(item.sha256) ||
        !Number.isSafeInteger(item.size) || item.size < 1000000 ||
        item.size > 52428800)
      return response({ error: "Invalid APK digest or file size" }, 400);
    const url = publicUrl(version, item.name);
    try {
      const file = await fetch(url, { redirect: "error", cache: "no-store" });
      if (!file.ok) return response({ error: "APK upload missing" }, 409);
      const bytes = await file.arrayBuffer();
      const digest = await sha256(bytes);
      if (bytes.byteLength !== item.size || digest !== item.sha256)
        return response({ error: "Uploaded APK checksum mismatch" }, 409);
      verified[type] = { name: item.name, sha256: digest, size: bytes.byteLength, url };
    } catch { return response({ error: "Unable to verify signed APK bytes" }, 503); }
  }
  const channel = ref === BRANCH_MAIN ? "stable" : "candidate";
  if (channel === "stable") {
    const { data, error } = await client.from("sera_android_releases")
      .select("version_code").eq("channel", "stable")
      .order("version_code", { ascending: false }).limit(1);
    if (error) return response({ error: "Unable to check version monotonicity" }, 503);
    if ((data?.[0]?.version_code ?? 0) >= versionCode)
      return response({ error: "Stable version must advance monotonically" }, 409);
  }
  const { error } = await client.from("sera_android_releases").insert({
    version_code: versionCode, version_name: version, source_sha: body.sourceSha,
    channel, assets: verified, notes: String(body.notes || "").slice(0, 700)
  });
  if (error) return response({ error: "Version already published or invalid" }, 409);
  return response({ published: true, channel, versionCode, versionName: version });
});
