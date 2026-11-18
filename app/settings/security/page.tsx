import { requiredProfile } from "@/lib/auth/profile";
import { serverClient } from "@/lib/supabase/server";
import { pageMetadata } from "@/lib/seo";
import { SecurityCenter } from "@/components/security/security-center";

export const metadata = pageMetadata(
  "/settings/security",
  "Security & Sign-in",
  "Review and manage your Sera account protection.",
);

export default async function SecuritySettingsPage() {
  const { user } = await requiredProfile("/settings/security");
  const client = await serverClient();
  const [factors, assurance] = await Promise.all([
    client.auth.mfa.listFactors(),
    client.auth.mfa.getAuthenticatorAssuranceLevel(),
  ]);
  const factorNames = (factors.data?.totp ?? [])
    .filter((factor) => factor.status === "verified")
    .map((factor) => factor.friendly_name || "Authenticator app");

  return (
    <SecurityCenter
      email={user.email || ""}
      emailVerified={Boolean(user.email_confirmed_at)}
      authenticators={factorNames}
      mfaVerified={assurance.data?.currentLevel === "aal2"}
      mfaAvailable={!(factors.error || assurance.error)}
    />
  );
}
