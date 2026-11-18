"use server";

import { revalidatePath } from "next/cache";
import { serverClient, currentUser } from "@/lib/supabase/server";

export type SecurityActionState = { success?: boolean; message?: string };

/**
 * Revoke all other refresh-token sessions through Supabase Auth.
 * Existing short-lived access tokens can remain valid until expiry; never
 * represent this action as instant access-token revocation.
 */
export async function signOutOtherSessions(
  _previous: SecurityActionState,
  _form: FormData,
): Promise<SecurityActionState> {
  const user = await currentUser();
  if (!user?.email_confirmed_at) {
    return { message: "Sign in and verify your email to manage sessions." };
  }

  const client = await serverClient();
  const { data: assurance, error: assuranceError } =
    await client.auth.mfa.getAuthenticatorAssuranceLevel();
  if (assuranceError) {
    return { message: "We could not verify your security session. Try again." };
  }
  if (assurance?.nextLevel === "aal2" && assurance.currentLevel !== "aal2") {
    return { message: "Complete your second verification step before managing sessions." };
  }

  const { error } = await client.auth.signOut({ scope: "others" });
  if (error) {
    return { message: "Other sessions could not be signed out. Try again." };
  }
  revalidatePath("/settings/security");
  return {
    success: true,
    message: "Other sessions have been signed out. Their existing access tokens may remain valid until they expire.",
  };
}
