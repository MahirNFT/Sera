import { createPublicKey, verify } from "node:crypto";
const ISSUER = "https://token.actions.githubusercontent.com";
const AUDIENCE = "sera-android-release-storage";
const REPO = "Mahiruni/Sera";
const REPO_ID = "1449254410";
const BRANCHES = new Set(["refs/heads/main", "refs/heads/release/sera-stable-integration"]);
const WORKFLOWS = new Set(["sera-native-release.yml", "sera-native-distribute.yml"]);
export function isSeraReleaseIdentity(claims: Record<string, unknown>, now = Math.floor(Date.now()/1000)) {
  const ref = claims.ref;
  const wf = claims.workflow_ref;
  return claims.iss === ISSUER && claims.aud === AUDIENCE && claims.repository === REPO &&
    String(claims.repository_id) === REPO_ID && typeof ref === "string" && BRANCHES.has(ref) &&
    typeof wf === "string" && [...WORKFLOWS].some(name => wf === REPO + "/.github/workflows/" + name + "@" + ref) &&
    claims.sub === "repo:" + REPO + ":ref:" + ref &&
    (claims.event_name === "push" || claims.event_name === "workflow_dispatch") &&
    typeof claims.exp === "number" && claims.exp > now && claims.exp <= now + 900 &&
    typeof claims.nbf === "number" && claims.nbf <= now + 15 &&
    typeof claims.iat === "number" && claims.iat <= now + 15 && claims.iat >= now - 900;
}
export async function verifySeraReleaseToken(auth: string | null): Promise<boolean> {
  try {
    if (!auth?.startsWith("Bearer ") || auth.length > 16000) return false;
    const parts = auth.slice(7).split(".");
    if (parts.length !== 3) return false;
    const [h,p,s] = parts;
    const header = JSON.parse(Buffer.from(h,"base64url").toString("utf8"));
    const claims = JSON.parse(Buffer.from(p,"base64url").toString("utf8"));
    if (header.alg !== "RS256" || typeof header.kid !== "string" || !isSeraReleaseIdentity(claims)) return false;
    const res = await fetch(ISSUER + "/.well-known/jwks",{cache:"no-store",redirect:"error",signal:AbortSignal.timeout(5000)});
    if (!res.ok) return false;
    const keys = (await res.json()).keys;
    const key = Array.isArray(keys) ? keys.find((k) => k.kid === header.kid && k.kty === "RSA" && (!k.alg || k.alg === "RS256")) : null;
    if (!key) return false;
    return verify("RSA-SHA256",Buffer.from(h+"."+p),createPublicKey({key,format:"jwk"}),Buffer.from(s,"base64url"));
  } catch { return false; }
}
