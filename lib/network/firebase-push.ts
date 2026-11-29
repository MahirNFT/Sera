import "server-only";
import { createSign, createHash } from "node:crypto";
import { createTokenCache, safePushDestination, pushTtlSeconds } from "./push-transport-policy";
import {webPushConfig} from "@/lib/network/web-push-config";

/** FCM HTTP v1 sender. Secrets are server-side only; never use NEXT_PUBLIC_ keys. */
type ServiceAccount = { project_id: string; client_email: string; private_key: string };
type PushPayload = { title: string; body: string; url: string; kind: string; callId?:string; recipientId?:string; expiresAt?:string; mediaMode?:"voice"|"video"; messageId?:string; conversationId?:string };
type PushResult = { delivered: number; invalidTokens: string[]; failed: number };
const b64 = (value: string) => Buffer.from(value).toString("base64url");
const tokenCache = createTokenCache();

function credentials(): ServiceAccount | null {
  const raw = process.env.FIREBASE_SERVICE_ACCOUNT_JSON;
  if (!raw) return null;
  try {
    const value: unknown = JSON.parse(raw);
    if (!value || typeof value !== "object") return null;
    const c = value as Partial<ServiceAccount>;
    if (typeof c.project_id !== "string" || !c.project_id.trim() || typeof c.client_email !== "string" || !c.client_email.trim() || typeof c.private_key !== "string" || !c.private_key.trim()) return null;
    return c as ServiceAccount;
  } catch { return null; }
}

async function accessToken(account: ServiceAccount): Promise<string> {
  const identity = createHash("sha256").update(JSON.stringify([account.project_id,account.client_email,account.private_key])).digest("hex");
  return tokenCache.get(identity, async () => {
  const now = Math.floor(Date.now() / 1000);
  const header = b64(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claims = b64(JSON.stringify({
    iss: account.client_email,
    scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud: "https://oauth2.googleapis.com/token",
    iat: now, exp: now + 3600,
  }));
  const unsigned = header + "." + claims;
  const signer = createSign("RSA-SHA256");
  signer.update(unsigned);
  signer.end();
  const assertion = unsigned + "." + signer.sign(account.private_key).toString("base64url");
  const response = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion,
    }),
    signal: AbortSignal.timeout(10000),
    cache: "no-store",
  });
  if (!response.ok) throw new Error("FCM authentication failed");
  const result = await response.json() as { access_token?: string; expires_in?: number };
  if (typeof result.access_token !== "string" || !result.access_token) throw new Error("FCM authentication returned no token");
  const seconds = typeof result.expires_in === "number" && Number.isFinite(result.expires_in) && result.expires_in > 0 ? Math.min(result.expires_in,3600) : 0;
  return {token:result.access_token,expiresAt:Date.now()+seconds*1000};
  });
}

/** Only call from trusted server jobs after authorization and recipient selection. */
export async function sendProfessionalPush(tokens: string[], payload: PushPayload, nativeAndroid = false): Promise<PushResult> {
  const account = credentials();
  if (!account) throw new Error("Firebase service account is not configured");
  const token = await accessToken(account);
  const safeUrl = safePushDestination(payload.url);
  const result: PushResult = { delivered: 0, failed: 0, invalidTokens: [] };
  for (const deviceToken of [...new Set(tokens)].slice(0, 100)) {
    const ttl=pushTtlSeconds(payload.expiresAt,Boolean(payload.messageId),Date.now());
    if(ttl===0)break;
    try {
      const response = await fetch(
        "https://fcm.googleapis.com/v1/projects/" + encodeURIComponent(account.project_id) + "/messages:send",
        {
          method: "POST",
          headers: { Authorization: "Bearer " + token, "Content-Type": "application/json" },
          body: JSON.stringify({ message: {
            token: deviceToken,
            ...(nativeAndroid || ["message","space_message","missed_call"].includes(payload.kind)&&webPushConfig() ? {} : { notification: { title: payload.title.slice(0,100), body: payload.body.slice(0,200) } }),
            data: { url: safeUrl, kind: payload.kind.slice(0, 50), title: payload.title.slice(0, 100), body: payload.body.slice(0, 200), ...(payload.recipientId?{recipient_id:payload.recipientId}:{}), ...(payload.messageId&&payload.conversationId?{message_id:payload.messageId,conversation_id:payload.conversationId}:{}), ...(payload.callId?{call_id:payload.callId,expires_at:payload.expiresAt??""}:{}), ...(payload.mediaMode?{media_mode:payload.mediaMode}:{}) },
            android: { priority: "high", ...(ttl!==null?{ttl:`${ttl}s`}:{}) },
            ...(ttl!==null||payload.messageId||payload.kind==="voice_call"?{webpush:{...(ttl!==null?{headers:{TTL:String(ttl)}}:{}),...(payload.kind==="voice_call"?{fcm_options:{link:"https://sera.hisabtech.com"+safeUrl}}:{}),...(payload.messageId&&!(["message","space_message","missed_call"].includes(payload.kind)&&webPushConfig())?{notification:{tag:"sera-"+payload.kind+"-"+(payload.kind==="missed_call"?payload.messageId:payload.conversationId)}}:{})}}:{}),
          } }),
          signal: AbortSignal.timeout(10000), cache: "no-store",
        },
      );
      if (response.ok) { result.delivered++; continue; }
      const error = await response.json().catch(() => ({})) as { error?: { status?: string; details?: Array<{ errorCode?: string }> } };
      const invalid = error.error?.status === "UNREGISTERED" ||
        error.error?.details?.some((detail) => detail.errorCode === "UNREGISTERED");
      if (invalid) result.invalidTokens.push(deviceToken);
      else result.failed++;
    } catch { result.failed++; }
  }
  return result;
}
