import { notFound, redirect } from "next/navigation";
import { currentUser } from "@/lib/supabase/server";
import { NetworkFrontPage } from "@/components/network/front-page";
import { locales, isLocale } from "@/lib/locales";
import { pageMetadata, amharicReviewed } from "@/lib/seo";
export function generateStaticParams() {
  return locales
    .filter((l) => l.code !== "en")
    .map((l) => ({ locale: l.code }));
}
export const dynamicParams = true;
export async function generateMetadata({
  params,
}: {
  params: Promise<{ locale: string }>;
}) {
  const { locale } = await params;
  if (!isLocale(locale)) return {title:"Professional profile | Sera",robots:{index:false,follow:false}};
  if(locale==="en") notFound();
  return locale === "am"
    ? pageMetadata(
        "/am",
        "Sera — የሙያ ታሪክዎን የሚያሳዩበት ቦታ",
        "ሙያዊ መገለጫዎን ይገንቡ፣ ሃሳቦችንና ፕሮጀክቶችን ያጋሩ፣ ሰዎችን እና የሥራ ዕድሎችን በSera ያግኙ።",
        amharicReviewed,
      )
    : pageMetadata(
        `/${locale}`,
        "Sera — Bakka hojii kee guutuu agarsiistu",
        "Eenyummaa hojii kee ijaari, yaadotaa fi pirojektoota qoodi, namootaa fi carraawwan hojii Sera irratti argadhu.",
      );
}
export default async function Page({
  params,
}: {
  params: Promise<{ locale: string }>;
}) {
  const { locale } = await params;
  if (!isLocale(locale) || locale === "en") notFound();
  const user = await currentUser();
  if (user?.email_confirmed_at) redirect("/feed");
  return <NetworkFrontPage locale={locale === "am" ? "am" : "om"} />;
}
