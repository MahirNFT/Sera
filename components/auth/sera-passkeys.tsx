"use client";

import { useState } from "react";
import { createBrowserClient } from "@supabase/ssr";
import { KeyRound, LoaderCircle } from "lucide-react";
import { safeDestination } from "@/lib/auth/validation";

/**
 * Beta rollout only. Sera must first enable and verify Supabase Auth Passkeys,
 * RP ID, and HTTPS origin in the project's Authentication settings.
 * Supabase performs all WebAuthn challenge issuance/verification.
 */
function passkeyClient() {
  const url = process.env.NEXT_PUBLIC_SUPABASE_URL;
  const key = process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY;
  if (!url || !key) throw new Error("unconfigured");
  return createBrowserClient(url, key, {
    auth: { experimental: { passkey: true } },
  });
}

const wording = {
  en: {
    signin: "Sign in with passkey",
    register: "Add a passkey",
    working: "Waiting for your device…",
    error: "Passkey verification did not complete. Try again or use another sign-in method.",
    success: "Passkey added. You can use it for your next sign-in.",
  },
  am: {
    signin: "በPasskey ይግቡ",
    register: "Passkey ጨምር",
    working: "ስልክዎን በመጠባበቅ ላይ…",
    error: "የPasskey ማረጋገጫ አልተጠናቀቀም። እንደገና ይሞክሩ ወይም በሌላ ዘዴ ይግቡ።",
    success: "Passkey ተጨምሯል። በሚቀጥለው መግቢያ መጠቀም ይችላሉ።",
  },
  om: {
    signin: "Passkey'n seeni",
    register: "Passkey dabali",
    working: "Meeshaa kee eegaa jira…",
    error: "Mirkaneessi Passkey hin xumuramne. Irra deebi’ii yaali ykn mala biraatiin seeni.",
    success: "Passkey dabalameera. Seensa itti aanutti fayyadamuu dandeessa.",
  },
};

export function SeraPasskeyAction({
  kind,
  lang = "en",
  destination,
}: {
  kind: "signin" | "register";
  lang?: string;
  destination?: string;
}) {
  const [busy, setBusy] = useState(false);
  const [feedback, setFeedback] = useState("");
  const [successful, setSuccessful] = useState(false);
  const copy = wording[lang === "am" ? "am" : lang === "om" ? "om" : "en"];

  async function begin() {
    if (busy) return;
    setBusy(true);
    setSuccessful(false);
    setFeedback("");
    try {
      if (!window.isSecureContext || !window.PublicKeyCredential) {
        throw new Error("unavailable");
      }
      const supabase = passkeyClient();
      if (kind === "register") {
        // Supabase rejects guests, unconfirmed identities and invalid sessions.
        const { data: identity, error: identityError } = await supabase.auth.getUser();
        if (identityError || !identity.user?.email_confirmed_at) {
          throw new Error("verify");
        }
        const { error } = await supabase.auth.registerPasskey();
        if (error) throw error;
        setSuccessful(true);
        setFeedback(copy.success);
      } else {
        const { data, error } = await supabase.auth.signInWithPasskey();
        if (error || !data.session || !data.user) throw error ?? new Error("signin");
        // createBrowserClient syncs the session with the SSR cookies; never
        // redirect to a user-provided external destination.
        window.location.assign(safeDestination(destination));
      }
    } catch {
      // Do not reveal account identifiers, challenge contents or browser internals.
      setFeedback(copy.error);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div>
      <button
        className={kind === "signin" ? "ax-sbtn ax-passkey" : "button secondary"}
        type="button"
        disabled={busy}
        onClick={() => void begin()}
      >
        {busy ? <LoaderCircle size={18} aria-hidden="true" /> : <KeyRound size={18} aria-hidden="true" />}
        {" "}{busy ? copy.working : copy[kind]}
      </button>
      {feedback && (
        <p role={successful ? "status" : "alert"} className={kind === "signin" ? "ax-alert" : ""}>
          {feedback}
        </p>
      )}
    </div>
  );
}
