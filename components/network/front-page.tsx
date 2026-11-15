"use client";

import Image from "next/image";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { ArrowUpRight, BriefcaseBusiness, CircleHelp, Compass, Info, Languages, LogIn, Menu, UsersRound, X } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { useSera } from "@/components/store";

type MarketingLocale = "en" | "am" | "om";
type Feature = { number: string; label: string; title: string; body: string };
type JourneyStep = { number: string; title: string; body: string };
type MarketingCopy = {
  primaryNavigation: string;
  menuLabel: string;
  closeMenu: string;
  menuHeading: string;
  menuDescription: string;
  menuSupport: string;
  menuHowItWorks: string;
  menuHelp: string;
  languageLabel: string;
  navPlatform: string;
  navOpportunities: string;
  navTeams: string;
  navAbout: string;
  signIn: string;
  createAccount: string;
  heroOrbitWords: [string, string, string];
  heroImageAlt: string;
  heroTitle: string;
  heroAccent: string;
  heroBody: string;
  primaryCta: string;
  secondaryCta: string;
  memberNote: string;
  asideEyebrow: string;
  asideTitle: string;
  asideBody: string;
  principles: string[];
  sectionEyebrow: string;
  sectionTitle: string;
  sectionBody: string;
  features: Feature[];
  journeyEyebrow: string;
  journeyTitle: string;
  journeyBody: string;
  steps: JourneyStep[];
  teamsEyebrow: string;
  teamsTitle: string;
  teamsBody: string;
  teamsCta: string;
  footerBody: string;
  footerExplore: string;
  footerAbout: string;
  footerTeams: string;
  footerPrivacy: string;
  footerTerms: string;
  footerLanguages: string;
  footerTagline: string;
};

const copy: Record<MarketingLocale, MarketingCopy> = {
  en: {
    primaryNavigation: "Sera navigation",
    menuLabel: "Open navigation menu",
    closeMenu: "Close navigation menu",
    menuHeading: "Explore Sera",
    menuDescription: "Explore what Sera brings together for your professional life.",
    menuSupport: "Support",
    menuHowItWorks: "How it works",
    menuHelp: "Help center",
    languageLabel: "Choose language",
    navPlatform: "Platform",
    navOpportunities: "Opportunities",
    navTeams: "For teams",
    navAbout: "About Sera",
    signIn: "Sign in",
    createAccount: "Create account",
    heroOrbitWords: ["Your work", "Your people", "Your next chapter"],
    heroImageAlt: "An Ethiopian professional smiling as she uses her phone.",
    heroTitle: "A career is more than",
    heroAccent: "a title.",
    heroBody:
      "Sera brings your professional story, ideas, projects, people and opportunities into one place—so your next step can start with what makes you, you.",
    primaryCta: "Create your account",
    secondaryCta: "Explore opportunities",
    memberNote:
      "Messages, calls and member tools are part of the signed-in Sera experience.",
    asideEyebrow: "A PROFESSIONAL NETWORK FOR THE FULL STORY",
    asideTitle: "Connect. Create. Grow.",
    asideBody:
      "Be known for the work you do, the ideas you share and the person behind them.",
    principles: ["Professional identity", "Ideas & projects", "People & opportunities", "Member conversations"],
    sectionEyebrow: "01 / WHAT YOU CAN DO",
    sectionTitle: "Every part of your professional life belongs here.",
    sectionBody:
      "Build a clear identity, share what you know and find people and opportunities that help you move forward.",
    features: [
      {
        number: "01",
        label: "YOUR STORY",
        title: "A professional identity that grows with you.",
        body: "Bring your experience, skills, education, CV and selected work into one profile.",
      },
      {
        number: "02",
        label: "YOUR IDEAS",
        title: "Make room for the work behind the title.",
        body: "Share ideas, projects, images, quotes and knowledge with your professional community.",
      },
      {
        number: "03",
        label: "YOUR NEXT MOVE",
        title: "Find people and possibilities worth exploring.",
        body: "Discover professionals, projects and employer-posted opportunities in one connected network.",
      },
      {
        number: "04",
        label: "MEMBER FEATURE",
        title: "Take a connection into conversation.",
        body: "Signed-in members can continue with direct messages, file sharing and in-app calls.",
      },
    ],
    journeyEyebrow: "02 / HOW IT COMES TOGETHER",
    journeyTitle: "Your next chapter is yours to shape.",
    journeyBody:
      "Start with your story. Let the right people, ideas and opportunities meet you there.",
    steps: [
      {
        number: "01",
        title: "Build your profile",
        body: "Make your experience and strengths easy to understand.",
      },
      {
        number: "02",
        title: "Share what you know",
        body: "Publish the ideas and work you want people to see.",
      },
      {
        number: "03",
        title: "Discover what fits",
        body: "Explore people, projects and open opportunities.",
      },
      {
        number: "04",
        title: "Keep the connection moving",
        body: "Continue with member messaging and calling features.",
      },
    ],
    teamsEyebrow: "FOR EMPLOYERS AND TEAMS",
    teamsTitle: "Bring good people and meaningful work together.",
    teamsBody:
      "Introduce opportunities, connect with professionals and continue hiring conversations from your Sera account.",
    teamsCta: "Explore Sera for teams",
    footerBody:
      "A place for professional stories, ideas, projects, connections and opportunity.",
    footerExplore: "Find opportunities",
    footerAbout: "About Sera",
    footerTeams: "For teams",
    footerPrivacy: "Privacy",
    footerTerms: "Terms",
    footerLanguages: "English · አማርኛ · Afaan Oromoo",
    footerTagline: "Connect. Create. Grow.",
  },
  am: {
    primaryNavigation: "የSera ማውጫ",
    menuLabel: "የማውጫ ምናሌን ክፈት",
    closeMenu: "የማውጫ ምናሌን ዝጋ",
    menuHeading: "Seraን ያስሱ",
    menuDescription: "ለሙያ ሕይወትዎ Sera የሚያቀርበውን ያስሱ።",
    menuSupport: "ድጋፍ",
    menuHowItWorks: "እንዴት እንደሚሰራ",
    menuHelp: "የእገዛ ማዕከል",
    languageLabel: "ቋንቋ ይምረጡ",
    navPlatform: "መድረኩ",
    navOpportunities: "ዕድሎች",
    navTeams: "ለቡድኖች",
    navAbout: "ስለ Sera",
    signIn: "ግባ",
    createAccount: "መለያ ፍጠር",
    heroOrbitWords: ["ሥራዎ", "ሰዎችዎ", "ቀጣዩ ምዕራፍዎ"],
    heroImageAlt: "በሙያዊ ልብስ ስልኳን እየተጠቀመች ፈገግ የምትል ኢትዮጵያዊት ባለሙያ።",
    heroTitle: "ሙያዎ ከሥራ መደብ",
    heroAccent: "በላይ ነው።",
    heroBody:
      "Sera የሙያ ታሪክዎን፣ ሃሳቦችዎን፣ ፕሮጀክቶችዎን፣ ሰዎችን እና ዕድሎችን በአንድ ቦታ ያገናኛል፤ ቀጣዩ እርምጃዎ ልዩ የሚያደርግዎትን ነገር እንዲጀምር።",
    primaryCta: "መለያ ይፍጠሩ",
    secondaryCta: "ዕድሎችን ያስሱ",
    memberNote: "መልዕክቶች፣ ጥሪዎች እና የአባል መሳሪያዎች ከገቡ በኋላ ይገኛሉ።",
    asideEyebrow: "ሙያዊ ታሪክዎን ሙሉ በሙሉ የሚያቀርብ መድረክ",
    asideTitle: "ይገናኙ። ይፍጠሩ። ያድጉ።",
    asideBody: "በሚሠሩት ሥራ፣ በሚያጋሩት ሃሳብ እና ከእነሱ ጀርባ ባለው ሰው ይታወቁ።",
    principles: ["ሙያዊ መገለጫ", "ሃሳቦችና ፕሮጀክቶች", "ሰዎችና ዕድሎች", "የአባላት ውይይት"],
    sectionEyebrow: "01 / በSera ምን ያደርጋሉ",
    sectionTitle: "የሙያ ሕይወትዎ ሁሉም ክፍሎች እዚህ ይገናኛሉ።",
    sectionBody: "ሙያዊ መለያዎን ይገንቡ፣ የሚያውቁትን ያጋሩ፣ ወደፊት እንዲራመዱ የሚረዱ ሰዎችንና ዕድሎችን ያግኙ።",
    features: [
      {
        number: "01",
        label: "የሙያ ታሪክዎ",
        title: "ከእርስዎ ጋር የሚያድግ ሙያዊ መገለጫ።",
        body: "ልምድዎን፣ ችሎታዎን፣ ትምህርትዎን፣ CVዎን እና ሥራዎን በአንድ መገለጫ ያቅርቡ።",
      },
      {
        number: "02",
        label: "ሃሳቦችዎ",
        title: "ከሥራ መደብዎ በላይ ያለውን ያሳዩ።",
        body: "ሃሳቦችን፣ ፕሮጀክቶችን፣ ምስሎችን፣ ጥቅሶችን እና እውቀትን ከሙያዊ ማህበረሰብዎ ጋር ያጋሩ።",
      },
      {
        number: "03",
        label: "ቀጣዩ እርምጃዎ",
        title: "ሊያስሱ የሚገቡ ሰዎችንና ዕድሎችን ያግኙ።",
        body: "ባለሙያዎችን፣ ፕሮጀክቶችን እና በቀጣሪዎች የተለጠፉ የሥራ ዕድሎችን በአንድ መድረክ ያግኙ።",
      },
      {
        number: "04",
        label: "ለገቡ አባላት",
        title: "ግንኙነትን ወደ ውይይት ያሳድጉ።",
        body: "የገቡ አባላት በቀጥታ መልዕክት፣ በፋይል ማጋራት እና በውስጥ ጥሪ መቀጠል ይችላሉ።",
      },
    ],
    journeyEyebrow: "02 / እንዴት እንደሚገናኙ",
    journeyTitle: "ቀጣዩ ምዕራፍዎን እርስዎ ይቅረጹ።",
    journeyBody: "በሙያ ታሪክዎ ይጀምሩ። ተስማሚ ሰዎች፣ ሃሳቦች እና ዕድሎች እዚያ ይገናኙዎት።",
    steps: [
      { number: "01", title: "መገለጫዎን ይገንቡ", body: "ልምድዎንና ብቃትዎን በግልጽ ያቅርቡ።" },
      { number: "02", title: "የሚያውቁትን ያጋሩ", body: "ሰዎች እንዲያዩት የሚፈልጉትን ሃሳብና ሥራ ያትሙ።" },
      { number: "03", title: "የሚስማማውን ያግኙ", body: "ሰዎችን፣ ፕሮጀክቶችን እና ክፍት ዕድሎችን ያስሱ።" },
      { number: "04", title: "ግንኙነትን ይቀጥሉ", body: "በአባላት መልዕክት እና ጥሪ ባህሪያት ይቀጥሉ።" },
    ],
    teamsEyebrow: "ለቀጣሪዎችና ቡድኖች",
    teamsTitle: "ተስማሚ ሰዎችን ከትርጉም ያለው ሥራ ጋር ያገናኙ።",
    teamsBody: "ዕድሎችን ያቅርቡ፣ ከባለሙያዎች ጋር ይገናኙ እና የቅጥር ውይይቶችዎን በSera መለያዎ ይቀጥሉ።",
    teamsCta: "Seraን ለቡድኖች ያስሱ",
    footerBody: "የሙያ ታሪኮች፣ ሃሳቦች፣ ፕሮጀክቶች፣ ግንኙነቶች እና ዕድሎች የሚገናኙበት ቦታ።",
    footerExplore: "ዕድሎችን ያግኙ",
    footerAbout: "ስለ Sera",
    footerTeams: "ለቡድኖች",
    footerPrivacy: "ግላዊነት",
    footerTerms: "ውሎች",
    footerLanguages: "English · አማርኛ · Afaan Oromoo",
    footerTagline: "ይገናኙ። ይፍጠሩ። ያድጉ።",
  },
  om: {
    primaryNavigation: "Baafata Sera",
    menuLabel: "Baafata navigeshinii bani",
    closeMenu: "Baafata navigeshinii cufi",
    menuHeading: "Sera sakatta’i",
    menuDescription: "Wanta Sera jireenya ogummaa keetiif walitti fidu sakatta’i.",
    menuSupport: "Deeggarsa",
    menuHowItWorks: "Akkamitti hojjetu",
    menuHelp: "Gargaarsa",
    languageLabel: "Afaan filadhu",
    navPlatform: "Sera irratti",
    navOpportunities: "Carraawwan",
    navTeams: "Gareewwaniif",
    navAbout: "Waa'ee Sera",
    signIn: "Seeni",
    createAccount: "Herrega bani",
    heroOrbitWords: ["Hojiin kee", "Namoota kee", "Carraa itti aanu"],
    heroImageAlt: "Ogeettii Itoophiyaa uffata ogummaa uffatte bilbila ishee fayyadamaa seeqxu.",
    heroTitle: "Ogummaan kee maqaa hojii",
    heroAccent: "tokkoo caala.",
    heroBody:
      "Sera seenaa hojii kee, yaadota, pirojektoota, namoota fi carraawwan bakka tokkotti walitti fida; tarkaanfiin itti aanu wanta addaa si taasisu irraa akka jalqabuuf.",
    primaryCta: "Herrega kee bani",
    secondaryCta: "Carraawwan sakatta'i",
    memberNote: "Ergaawwan, bilbiloonni fi meeshaaleen miseensotaa Sera seenuun argamu.",
    asideEyebrow: "WALITTI DHUFEENYA OGGUMMAA SEENAA GUUTUU KEETIIF",
    asideTitle: "Wal qunnamaa. Uumaa. Guddadhaa.",
    asideBody: "Hojiin ati hojjettu, yaadni ati qooddu fi namni isaan duuba jiru si haa beeksisu.",
    principles: ["Eenyummaa ogummaa", "Yaadotaa fi pirojektoota", "Namootaa fi carraawwan", "Haasawa miseensotaa"],
    sectionEyebrow: "01 / SERA IRRATTI MAAL GOCHUU DANDEESSA",
    sectionTitle: "Kutaan jireenya hojii kee hundi bakka tokkotti walitti dhufa.",
    sectionBody: "Eenyummaa hojii kee ijaari, waan beektu qoodi, namootaa fi carraawwan gara fuulduraatti si geessan argadhu.",
    features: [
      {
        number: "01",
        label: "SEENAA KEE",
        title: "Eenyummaa hojii si waliin guddatu.",
        body: "Muuxannoo, dandeettii, barnoota, CV fi hojii filattee piroofaayilii tokko keessatti qindeessi.",
      },
      {
        number: "02",
        label: "YAADOTA KEE",
        title: "Waan maqaa hojii kee duuba jiru agarsiisi.",
        body: "Yaadota, pirojektoota, suuraalee, caqasoota fi beekumsa hawaasa ogummaa keetiif qoodi.",
      },
      {
        number: "03",
        label: "TARKAANFII ITTI AANU",
        title: "Namootaa fi carraawwan sakatta'uun siif malu argadhu.",
        body: "Ogeessota, pirojektoota fi carraawwan hojii dhaabbileen maxxansan bakka tokkotti sakatta'i.",
      },
      {
        number: "04",
        label: "MISEENSOTA SEENANIIF",
        title: "Walitti dhufeenya gara haasa'atti geessi.",
        body: "Miseensonni seenan ergaa dhuunfaa, faayila qooduu fi bilbila appii keessatti itti fufuu danda'u.",
      },
    ],
    journeyEyebrow: "02 / AKKAMITTI WALITTI DHUFA",
    journeyTitle: "Tarkaanfii itti aanu kee ofii keetiin qopheessi.",
    journeyBody: "Seenaa hojii keetiin jalqabi. Namoonni, yaadotni fi carraawwan sirrii achitti si haa qunnaman.",
    steps: [
      { number: "01", title: "Piroofaayilii kee ijaari", body: "Muuxannoo fi ciminoota kee ifa godhi." },
      { number: "02", title: "Waan beektu qoodi", body: "Yaadotaa fi hojii namoonni akka argan barbaaddu maxxansi." },
      { number: "03", title: "Waan siif malu argadhu", body: "Namoota, pirojektoota fi carraawwan banaa sakatta'i." },
      { number: "04", title: "Walitti dhufeenya itti fufi", body: "Ergaa fi bilbila miseensotaaf qophaa'een itti fufi." },
    ],
    teamsEyebrow: "QACARTOOTAA FI GAREEWWANIIF",
    teamsTitle: "Namoota gaarii hojii hiika qabu waliin wal qunnamsiisi.",
    teamsBody: "Carraawwan beeksisi, ogeessota qunnami, haasawa qacarrii herrega Sera keetiin itti fufi.",
    teamsCta: "Sera gareewwaniif sakatta'i",
    footerBody: "Seenaawwan hojii, yaadota, pirojektoota, walitti dhufeenyaa fi carraawwan bakka itti walitti dhufan.",
    footerExplore: "Carraawwan argadhu",
    footerAbout: "Waa'ee Sera",
    footerTeams: "Gareewwaniif",
    footerPrivacy: "Iccitii dhuunfaa",
    footerTerms: "Haala itti fayyadamaa",
    footerLanguages: "English · አማርኛ · Afaan Oromoo",
    footerTagline: "Wal qunnamaa. Uumaa. Guddadhaa.",
  },
};

function BrandLockup() {
  return (
    <Link href="/" className="sm-brand" aria-label="Sera home">
      <Image
        src="/sera-signature/primary-light.svg"
        alt="Sera"
        width={178}
        height={54}
        className="sm-brand-light"
      />
      <Image
        src="/sera-signature/primary-dark.svg"
        alt=""
        aria-hidden="true"
        width={178}
        height={54}
        className="sm-brand-dark"
      />
    </Link>
  );
}


function MobileComingSoon({ locale }: { locale: MarketingLocale }) {
  const t = {
    en: { title: "Your next chapter, in your pocket.", body: "Connect, discover opportunities and take your professional world wherever you go.", soon: "Coming soon", label: "SERA MOBILE" },
    am: { title: "ቀጣዩ ምዕራፍዎ በእጅዎ።", body: "ይገናኙ፣ ዕድሎችን ያግኙ፣ ሙያዊ ዓለምዎን ወደ ሄዱበት ይዘው ይሂዱ።", soon: "በቅርቡ", label: "SERA ሞባይል" },
    om: { title: "Boqonnaan kee itti aanu, harka kee keessa.", body: "Wal qunnami, carraawwan argadhu, addunyaa ogummaa kee bakka deemtu hundatti fudhadhu.", soon: "Yeroo dhihootti", label: "SERA MOBILE" },
  }[locale];
  return (
    <section aria-labelledby="sera-mobile-title" className="sm-mobile-release">
      <div className="sm-mobile-copy">
        <p className="sm-mobile-kicker">{t.label} · {t.soon}</p>
        <h2 id="sera-mobile-title">{t.title}</h2>
        <p className="sm-mobile-description">{t.body}</p>
        <div className="sm-mobile-platforms">
          {["Android", "iOS"].map((platform) => (
            <div className="sm-mobile-platform" key={platform}>
              {platform === "Android" ? <svg viewBox="0 0 32 32" width="29" height="29" fill="currentColor" aria-hidden="true"><path d="M7 12a9 9 0 0 1 4-7L8 1l1-1 4 4a12 12 0 0 1 6 0l4-4 1 1-3 4a9 9 0 0 1 4 7H7Zm0 2h18v12a2 2 0 0 1-2 2h-2v4h-4v-4h-2v4h-4v-4H9a2 2 0 0 1-2-2V14ZM2 14h4v12H2zm24 0h4v12h-4z"/><circle cx="12" cy="9" r="1" fill="#e6f5f1"/><circle cx="20" cy="9" r="1" fill="#e6f5f1"/></svg> : <svg viewBox="0 0 24 24" width="29" height="29" fill="currentColor" aria-hidden="true"><path d="M17.1 12.3c0-2.1 1.7-3.1 1.8-3.2-1-1.5-2.6-1.7-3.2-1.7-1.4-.2-2.7.8-3.4.8-.7 0-1.8-.8-3-.8-1.5 0-3 1-3.8 2.3-1.6 2.8-.4 7 1.2 9.2.8 1.1 1.7 2.3 2.9 2.2 1.1 0 1.6-.7 3-.7s1.8.7 3 .7c1.2 0 2-1.1 2.8-2.2.9-1.3 1.3-2.5 1.3-2.6-.1 0-2.6-1-2.6-4zM14.8 5.8c.6-.8 1.1-1.9 1-3-.9 0-2.1.6-2.8 1.4-.6.7-1.2 1.8-1 2.9 1 .1 2.1-.5 2.8-1.3z"/></svg>}
              <span><strong>{platform}</strong><small>{t.soon}</small></span>
            </div>
          ))}
        </div>
      </div>
      <div className="sm-mobile-art" aria-hidden="true">
        <div className="sm-mobile-phone sm-mobile-phone-back"><div className="sm-mobile-screen"><span className="sm-mobile-notch"/><strong>Sera</strong><div className="sm-mobile-avatar"/><div className="sm-mobile-line"/><div className="sm-mobile-line short"/><div className="sm-mobile-tile"/></div></div>
        <div className="sm-mobile-phone sm-mobile-phone-front"><div className="sm-mobile-screen"><span className="sm-mobile-notch"/><strong>Sera</strong><div className="sm-mobile-tile"/><div className="sm-mobile-line"/><div className="sm-mobile-line short"/><div className="sm-mobile-tile small"/></div></div>
      </div>
      <style>{`
        .sm-mobile-release{margin:clamp(24px,5vw,64px) 0;display:flex;flex-wrap:wrap;align-items:center;gap:24px;padding:clamp(24px,5vw,56px);border-radius:28px;background:linear-gradient(125deg,#edf9f6,#d5eee8);color:#123e38;overflow:hidden;border:1px solid #c7e5dd}
        .sm-mobile-copy{flex:1 1 280px;min-width:0;position:relative;z-index:1}.sm-mobile-kicker{font-size:12px;font-weight:750;letter-spacing:.12em;color:#17685d;margin:0 0 14px}.sm-mobile-copy h2{font-size:clamp(28px,4vw,48px);line-height:1.12;letter-spacing:-.035em;margin:0 0 16px;color:#123e38}.sm-mobile-description{font-size:16px;line-height:1.65;max-width:460px;color:#38635d;margin:0 0 24px}
        .sm-mobile-platforms{display:flex;flex-wrap:wrap;gap:10px}.sm-mobile-platform{display:flex;align-items:center;gap:10px;padding:12px 16px;border:1px solid #b6d9d0;background:#fff;border-radius:15px;color:#17685d}.sm-mobile-platform span{display:grid;gap:3px}.sm-mobile-platform strong{font-size:15px}.sm-mobile-platform small{font-size:11px;color:#52736e}
        .sm-mobile-art{flex:1 1 260px;min-width:0;height:270px;position:relative;display:flex;justify-content:center;align-items:center}.sm-mobile-phone{position:absolute;width:136px;height:244px;border:6px solid #183b38;border-radius:26px;background:#fff;box-shadow:0 18px 36px #174d4933;overflow:hidden}.sm-mobile-phone-back{transform:translateX(-45px) rotate(-12deg)}.sm-mobile-phone-front{transform:translateX(48px) rotate(9deg)}.sm-mobile-screen{height:100%;padding:24px 12px 12px;background:#f8fcfb;color:#17685d;position:relative}.sm-mobile-screen strong{font-size:20px}.sm-mobile-notch{position:absolute;top:5px;left:35%;width:30%;height:7px;background:#183b38;border-radius:8px}.sm-mobile-tile{height:65px;background:linear-gradient(145deg,#b7e4d9,#238b7b);border-radius:10px;margin:12px 0}.sm-mobile-tile.small{height:36px}.sm-mobile-line{height:6px;border-radius:8px;background:#c8dfda;margin:9px 0}.sm-mobile-line.short{width:65%}.sm-mobile-avatar{width:40px;height:40px;border-radius:50%;background:#8bcabb;margin:15px auto}
        @media(max-width:420px){.sm-mobile-release{padding:22px 16px;gap:12px}.sm-mobile-art{height:250px}.sm-mobile-platform{padding:10px 12px}}
      `}</style>
    </section>
  );
}

export function NetworkFrontPage({ locale = "en" }: { locale?: MarketingLocale }) {
  const text = copy[locale];
  const router = useRouter();
  const { setLang } = useSera();
  const [menuOpen, setMenuOpen] = useState(false);
  const menuDialog = useRef<HTMLDialogElement>(null);
  const menuTrigger = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    const dialog = menuDialog.current;
    if (!dialog) return;

    if (menuOpen) {
      if (!dialog.open) dialog.showModal();
      const previousOverflow = document.body.style.overflow;
      document.body.style.overflow = "hidden";
      return () => {
        document.body.style.overflow = previousOverflow;
        if (dialog.open) dialog.close();
      };
    }

    if (dialog.open) dialog.close();
  }, [menuOpen]);

  const closeMenu = () => setMenuOpen(false);
  const menuItems = [
    { href: "#platform", label: text.navPlatform, icon: Compass, number: "01" },
    { href: "/jobs", label: text.navOpportunities, icon: BriefcaseBusiness, number: "02" },
    { href: "#teams", label: text.navTeams, icon: UsersRound, number: "03" },
    { href: "/about", label: text.navAbout, icon: Info, number: "04" },
  ];

  return (
    <div className="sera-marketing-page" lang={locale}>
      <header className="sm-header">
        <div className="sm-header-inner">
          <BrandLockup />
          <div className="sm-header-actions">
            <Link href="/sign-in" className="sm-sign-in">
              <LogIn className="sm-auth-icon" size={16} strokeWidth={2} aria-hidden="true" />
              <span>{text.signIn}</span>
            </Link>
            <div className="sm-language-picker">
              <Languages size={19} strokeWidth={1.9} aria-hidden="true" />
              <select
                id="sera-marketing-language"
                className="sm-language-select"
                aria-label={text.languageLabel}
                title={text.languageLabel}
                value={locale}
                onChange={(event) => {
                  const next = event.target.value as MarketingLocale;
                  setLang(next);
                  router.push(next === "en" ? "/" : "/" + next);
                }}
              >
                <option value="en">English</option>
                <option value="am">አማርኛ</option>
                <option value="om">Afaan Oromoo</option>
              </select>
            </div>
            <button
              ref={menuTrigger}
              type="button"
              className="sm-icon-button sm-menu-trigger"
              aria-label={text.menuLabel}
              aria-haspopup="dialog"
              aria-expanded={menuOpen}
              aria-controls="sera-site-menu"
              onClick={() => setMenuOpen(true)}
            >
              <Menu size={20} strokeWidth={1.9} aria-hidden="true" />
            </button>
          </div>
        </div>
      </header>

      <dialog
        ref={menuDialog}
        id="sera-site-menu"
        className="sm-menu-dialog"
        aria-labelledby="sera-menu-title"
        onCancel={() => setMenuOpen(false)}
        onClose={() => {
          setMenuOpen(false);
          menuTrigger.current?.focus();
        }}
        onClick={(event) => {
          if (event.target === menuDialog.current) setMenuOpen(false);
        }}
      >
        <div className="sm-menu-panel">
          <div className="sm-menu-heading">
            <div>
              <span className="sm-menu-kicker">SERA · PROFESSIONAL NETWORK</span>
              <h2 id="sera-menu-title">{text.menuHeading}</h2>
              <p>{text.menuDescription}</p>
            </div>
            <button
              type="button"
              className="sm-icon-button sm-menu-close"
              aria-label={text.closeMenu}
              onClick={closeMenu}
            >
              <X size={19} strokeWidth={1.9} aria-hidden="true" />
            </button>
          </div>
          <nav className="sm-menu-nav" aria-label={text.primaryNavigation}>
            {menuItems.map(({ href, label, icon: Icon, number }) => (
              <Link
                href={href}
                className="sm-menu-link"
                key={href}
                onClick={closeMenu}
              >
                <span className="sm-menu-number">{number}</span>
                <span className="sm-menu-icon">
                  <Icon size={19} strokeWidth={1.8} aria-hidden="true" />
                </span>
                <span className="sm-menu-label">{label}</span>
                <ArrowUpRight size={17} strokeWidth={1.8} aria-hidden="true" />
              </Link>
            ))}
          </nav>
          <div className="sm-menu-secondary">
            <span className="sm-menu-secondary-title">{text.menuSupport}</span>
            <Link href="/how-it-works" onClick={closeMenu}>
              {text.menuHowItWorks}<ArrowUpRight size={15} aria-hidden="true" />
            </Link>
            <Link href="/help" onClick={closeMenu}>
              <CircleHelp size={16} aria-hidden="true" />
              {text.menuHelp}<ArrowUpRight size={15} aria-hidden="true" />
            </Link>
          </div>
          <div className="sm-menu-legal">
            <Link href="/privacy" onClick={closeMenu}>{text.footerPrivacy}</Link>
            <span aria-hidden="true">·</span>
            <Link href="/terms" onClick={closeMenu}>{text.footerTerms}</Link>
          </div>
        </div>
      </dialog>

      <main id="main-content" className="sm-content" tabIndex={-1}>
        <section className="sm-hero" aria-labelledby="sm-hero-title">
          <div className="sm-hero-copy">
            <h1 id="sm-hero-title">
              {text.heroTitle} <span>{text.heroAccent}</span>
            </h1>
            <p className="sm-hero-description">{text.heroBody}</p>
            <div className="sm-hero-actions">
              <Link href="/sign-up" className="sm-button">
                {text.primaryCta}<span aria-hidden="true">↗</span>
              </Link>
              <Link href="/jobs" className="sm-link-action">
                {text.secondaryCta}<span aria-hidden="true">→</span>
              </Link>
            </div>
            <p className="sm-member-note">{text.memberNote}</p>
          </div>
          <figure className="sm-hero-visual">
            <div className="sm-hero-visual-glow" aria-hidden="true" />
            <Image
              className="sm-hero-portrait"
              src="/sera-signature/sera-hero-professional.webp"
              alt={text.heroImageAlt}
              fill
              preload
              sizes="(max-width: 680px) 100vw, (max-width: 950px) 42vw, 40vw"
            />
            <div className="sm-hero-orbits" aria-hidden="true">
              {text.heroOrbitWords.map((word, index) => (
                <span className={`sm-hero-orbit sm-hero-orbit-${index + 1}`} key={word}>
                  {word}
                </span>
              ))}
            </div>
          </figure>
          <p className="sm-hero-index">
            <span>01</span><span className="sm-index-line" />
            {locale === "am"
              ? "SERA · ሙያዊ መድረክ"
              : locale === "om"
                ? "SERA · WALITTI DHUFEENYA OGGUMMAA"
                : "SERA · PROFESSIONAL NETWORK"}
          </p>
        </section>

        <MobileComingSoon locale={locale} />

        <div className="sm-principles" aria-label={text.asideTitle}>
          {text.principles.map((principle) => <span key={principle}>{principle}</span>)}
        </div>

        <section className="sm-section sm-capabilities" id="platform" aria-labelledby="sm-capabilities-title">
          <div className="sm-section-heading">
            <div>
              <p className="sm-section-eyebrow">{text.sectionEyebrow}</p>
              <h2 id="sm-capabilities-title">{text.sectionTitle}</h2>
            </div>
            <p>{text.sectionBody}</p>
          </div>
          <div className="sm-feature-grid">
            {text.features.map((feature) => (
              <article className="sm-feature" key={feature.number}>
                <div className="sm-feature-top">
                  <span>{feature.number}</span>
                  <span className={feature.number === "04" ? "sm-feature-label sm-feature-member" : "sm-feature-label"}>
                    {feature.label}
                  </span>
                </div>
                <h3>{feature.title}</h3>
                <p>{feature.body}</p>
              </article>
            ))}
          </div>
        </section>

        <section className="sm-journey" aria-labelledby="sm-journey-title">
          <div className="sm-journey-heading">
            <p className="sm-section-eyebrow">{text.journeyEyebrow}</p>
            <h2 id="sm-journey-title">{text.journeyTitle}</h2>
            <p>{text.journeyBody}</p>
          </div>
          <ol className="sm-steps">
            {text.steps.map((step) => (
              <li key={step.number}>
                <span className="sm-step-number">{step.number}</span>
                <h3>{step.title}</h3>
                <p>{step.body}</p>
              </li>
            ))}
          </ol>
        </section>

        <section className="sm-teams" id="teams" aria-labelledby="sm-teams-title">
          <div>
            <p className="sm-section-eyebrow">{text.teamsEyebrow}</p>
            <h2 id="sm-teams-title">{text.teamsTitle}</h2>
            <p className="sm-teams-body">{text.teamsBody}</p>
          </div>
          <Link href="/employer" className="sm-button sm-button-outline">
            {text.teamsCta}<span aria-hidden="true">↗</span>
          </Link>
        </section>
      </main>

      <footer className="sm-footer">
        <div className="sm-footer-inner">
          <div className="sm-footer-brand">
            <BrandLockup />
            <p>{text.footerBody}</p>
            <span className="sm-footer-tagline">{text.footerTagline}</span>
          </div>
          <nav className="sm-footer-nav" aria-label={text.primaryNavigation}>
            <h2>{text.navPlatform}</h2>
            <Link href="/jobs">{text.footerExplore}</Link>
            <Link href="/employer">{text.footerTeams}</Link>
            <Link href="/about">{text.footerAbout}</Link>
          </nav>
          <nav className="sm-footer-nav" aria-label={text.footerAbout}>
            <h2>{text.navAbout}</h2>
            <Link href="/privacy">{text.footerPrivacy}</Link>
            <Link href="/terms">{text.footerTerms}</Link>
            <Link href="/sign-in">{text.signIn}</Link>
          </nav>
        </div>
        <div className="sm-footer-bottom">
          <span>© Sera</span>
          <span>{text.footerLanguages}</span>
          <span>{text.footerTagline}</span>
        </div>
      </footer>
    </div>
  );
}
