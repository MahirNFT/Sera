import { redirect } from "next/navigation";
import { currentUser } from "@/lib/supabase/server";
import LiveStudio from "./studio";
export default async function LivePage() {
  const user = await currentUser();
  if (!user?.email_confirmed_at) redirect("/");
  return <LiveStudio />;
}
