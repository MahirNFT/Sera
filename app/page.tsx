import { currentUser } from "@/lib/supabase/server";
import { redirect } from "next/navigation";
import { headers } from "next/headers";
import { NetworkFrontPage } from "@/components/network/front-page";
import { publicMetadata } from "@/lib/seo";
export const metadata = publicMetadata("/");
export default async function Page() {
  const [user, requestHeaders] = await Promise.all([
    currentUser(),
    headers(),
  ]);
  if (user?.email_confirmed_at) redirect("/feed");
  const language = requestHeaders.get("x-sera-language");
  const locale = language === "am" || language === "om" ? language : "en";
  return <NetworkFrontPage locale={locale} />;
}
