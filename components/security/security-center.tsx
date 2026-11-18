"use client";

import Link from "next/link";
import { useActionState } from "react";
import {
  ArrowLeft, ArrowRight, BadgeCheck, CheckCircle2, ChevronRight,
  CircleHelp, Fingerprint, KeyRound, Laptop2, LockKeyhole,
  LogOut, MonitorSmartphone, ShieldCheck, ShieldEllipsis,
  Smartphone, UserRoundCheck, LoaderCircle,
} from "lucide-react";
import { useSera } from "@/components/store";
import { signOutOtherSessions, type SecurityActionState } from "@/lib/security/actions";
import { signOut } from "@/lib/auth/actions";
import styles from "./security-center.module.css";

type Props = {
  email: string;
  emailVerified: boolean;
  authenticators: string[];
  mfaVerified: boolean;
  mfaAvailable: boolean;
};

const COPY = {
  en: {
    back: "Account settings", eyebrow: "YOUR ACCOUNT · SERA SECURITY",
    title: "Security & sign-in", description: "Your account. Your protection. Your control.",
    overview: "Protection overview", protected: "Email verified", verify: "Email not verified",
    primary: "Account access", identity: "Verified email", password: "Password & recovery",
    passwordDesc: "Reset your password through a verified email link.", reset: "Reset password",
    factors: "Two-step verification", factorsDesc: "Review your authenticator-app protection.",
    on: "Authenticator configured", off: "Not configured", unknown: "Could not check status",
    active: "Verified this session", inactive: "Second step needed in this session",
    noEnrollment: "Adding and removing factors is not available here until Sera's Android and web protections are synchronized.",
    devices: "Devices & sessions", others: "Sign out other sessions",
    othersDesc: "Invalidate other devices' refresh sessions without signing out here.",
    current: "This browser", currentDesc: "You are signed in on this device.",
    caution: "Existing access tokens may work until they expire.",
    working: "Signing out other sessions…", doOthers: "Sign out other devices",
    local: "App lock & biometrics", localDesc: "Fingerprint, face unlock, PIN and pattern are local device protections, not replacements for account sign-in.",
    localNote: "Manage device security in Android system settings. Sera's Android app includes optional, verified device-backed app lock; manage it in the Android Security Center.",
    passkeys: "Passkeys", passkeysDesc: "Account passkey enrollment is not available in this release.",
    activity: "Security activity", activityDesc: "An account security activity timeline is not yet available.",
    signout: "Sign out of this session", help: "Lost access?",
    helpDesc: "Recover account access using your verified email.",
    notAvailable: "Not available yet", continue: "Continue", configured: "Configured",
    emailCopy: "Your verified email is used for account notices and recovery.",
  },
  am: {
    back: "የመለያ ቅንብሮች", eyebrow: "የእርስዎ መለያ · Sera ደህንነት",
    title: "ደህንነት እና መግቢያ", description: "የእርስዎ መለያ። የእርስዎ ጥበቃ።",
    overview: "የጥበቃ ሁኔታ", protected: "ኢሜይል ተረጋግጧል", verify: "ኢሜይል አልተረጋገጠም",
    primary: "የመለያ መግቢያ", identity: "የተረጋገጠ ኢሜይል", password: "የይለፍ ቃል እና መልሶ ማግኘት",
    passwordDesc: "በተረጋገጠ ኢሜይል የይለፍ ቃልዎን ይቀይሩ።", reset: "የይለፍ ቃል ይቀይሩ",
    factors: "ባለሁለት ደረጃ ማረጋገጫ", factorsDesc: "የማረጋገጫ መተግበሪያዎን ሁኔታ ይመልከቱ።",
    on: "ማረጋገጫ ተዋቅሯል", off: "አልተዋቀረም", unknown: "ሁኔታውን ማየት አልተቻለም",
    active: "በዚህ ጊዜ ተረጋግጧል", inactive: "ሁለተኛ ማረጋገጫ ያስፈልጋል",
    noEnrollment: "የAndroid እና የድር ጥበቃ እስኪጣጣም ድረስ ማረጋገጫ መጨመር ወይም ማስወገድ አይገኝም።",
    devices: "መሣሪያዎች እና ክፍለ ጊዜዎች", others: "ከሌሎች መሣሪያዎች ይውጡ",
    othersDesc: "ከዚህ መሣሪያ ሳይወጡ የሌሎችን ክፍለ ጊዜ ያቋርጡ።",
    current: "ይህ አሳሽ", currentDesc: "በዚህ መሣሪያ ገብተዋል።",
    caution: "ያሉ የመዳረሻ ቶከኖች እስኪያበቁ ሊሠሩ ይችላሉ።",
    working: "ሌሎችን ክፍለ ጊዜዎች በማቋረጥ ላይ…", doOthers: "ከሌሎች መሣሪያዎች ይውጡ",
    local: "የመተግበሪያ መቆለፊያ", localDesc: "የጣት አሻራ፣ ፊት፣ PIN እና ንድፍ የመሣሪያ ጥበቃ ናቸው።",
    localNote: "የመሣሪያ ደህንነትን በAndroid ቅንብሮች ያስተዳድሩ። የSera መቆለፊያ በAndroid መተግበሪያ የደህንነት ቅንብሮች ውስጥ ይተዳደራል።",
    passkeys: "የመግቢያ ቁልፎች", passkeysDesc: "በዚህ ስሪት ውስጥ አይገኙም።",
    activity: "የደህንነት እንቅስቃሴ", activityDesc: "የደህንነት ታሪክ ገና አይገኝም።",
    signout: "ከዚህ ክፍለ ጊዜ ይውጡ", help: "መግቢያ ጠፋብዎት?",
    helpDesc: "በተረጋገጠ ኢሜይልዎ መለያዎን ያግኙ።",
    notAvailable: "ገና አይገኝም", continue: "ይቀጥሉ", configured: "ተዋቅሯል",
    emailCopy: "የተረጋገጠ ኢሜይልዎ ለደህንነት መልዕክቶች ይጠቅማል።",
  },
  om: {
    back: "Qindaa'ina herregaa", eyebrow: "HERREGA KEE · NAGEENYA SERA",
    title: "Nageenya fi seensa", description: "Herrega kee. Eegumsa kee. To'annoo kee.",
    overview: "Haala eegumsaa", protected: "Imeeliin mirkanaa'eera", verify: "Imeeliin hin mirkanoofne",
    primary: "Seensa herregaa", identity: "Imeelii mirkanaa'e", password: "Jecha icciitii fi deebisuu",
    passwordDesc: "Geessituu imeelii mirkanaa'een jecha icciitii jijjiiri.", reset: "Jecha icciitii jijjiiri",
    factors: "Mirkaneessa sadarkaa lamaa", factorsDesc: "Haala appii mirkaneessaa ilaali.",
    on: "Mirkaneessaan qophaa'eera", off: "Hin qophoofne", unknown: "Haala ilaaluu hin dandeenye",
    active: "Seensi kun mirkanaa'eera", inactive: "Mirkaneessi lammaffaa barbaachisa",
    noEnrollment: "Eegumsi Android fi weebii hanga wal simu, mala haarawa dabaluun ykn haquun hin danda'amu.",
    devices: "Meeshaalee fi seensota", others: "Seensota biroo keessaa ba'i",
    othersDesc: "Asitti osoo hin ba'in seensota meeshaalee biroo cufi.",
    current: "Biraawzara kana", currentDesc: "Meeshaa kana irratti seentee jirta.",
    caution: "Mallattoon seensaa duraanii hanga yeroon isaa dhumutti hojjechuu danda'a.",
    working: "Seensota biroo cufaa jira…", doOthers: "Meeshaalee biroo keessaa ba'i",
    local: "Qulfii appii", localDesc: "Mallattoon qubaa, fuula, PIN fi sararri eegumsa meeshaati; bakka seensa herregaa hin bu'an.",
    localNote: "Eegumsa meeshaa kee qindaa'ina Android keessatti to'adhu. Qulfii Sera appii Android keessaa qindeessi.",
    passkeys: "Furtuuwwan seensaa", passkeysDesc: "Fooyya'iinsa kana keessatti hin jiru.",
    activity: "Sochii nageenyaa", activityDesc: "Seenaa sochii nageenyaa amma hin jiru.",
    signout: "Seensa kana keessaa ba'i", help: "Seensa dhabdee?",
    helpDesc: "Imeelii mirkanaa'een herrega kee deebifadhu.",
    notAvailable: "Amma hin jiru", continue: "Itti fufi", configured: "Qophaa'eera",
    emailCopy: "Imeeliin kee mirkanaa'e odeeffannoo nageenyaaf tajaajila.",
  },
} as const;

export function SecurityCenter({
  email, emailVerified, authenticators, mfaVerified, mfaAvailable,
}: Props) {
  const { locale } = useSera();
  const t = COPY[locale === "am" ? "am" : locale === "om" ? "om" : "en"];
  const [state, action, pending] = useActionState<SecurityActionState, FormData>(
    signOutOtherSessions, {},
  );
  return (
    <main className={styles.page}>
      <div className={styles.content}>
        <Link href="/settings" className={styles.back}><ArrowLeft size={17} aria-hidden="true" />{t.back}</Link>
        <header className={styles.hero}>
          <div className={styles.heroMark} aria-hidden="true"><ShieldCheck size={34} strokeWidth={1.65} /></div>
          <div><p className={styles.eyebrow}>{t.eyebrow}</p><h1>{t.title}</h1><p>{t.description}</p></div>
        </header>
        <div className={styles.status} role="status">
          <span className={styles.statusIcon}><BadgeCheck size={22} aria-hidden="true" /></span>
          <div><strong>{t.overview}</strong><p>{emailVerified ? t.protected : t.verify} · {mfaAvailable ? (authenticators.length ? t.on : t.off) : t.unknown}</p></div>
        </div>
        <div className={styles.columns}>
          <div className={styles.stack}>
            <section className={styles.panel} aria-labelledby="security-access-title">
              <div className={styles.sectionTitle}><LockKeyhole size={20} aria-hidden="true"/><h2 id="security-access-title">{t.primary}</h2></div>
              <div className={styles.infoRow}>
                <span className={styles.itemIcon}><UserRoundCheck size={20} aria-hidden="true"/></span>
                <div className={styles.itemText}><strong>{t.identity}</strong><small className={styles.breakEmail}>{email}</small><small>{t.emailCopy}</small></div>
                {emailVerified && <CheckCircle2 className={styles.checked} size={19} aria-label={t.protected}/>}
              </div>
              <Link href="/forgot-password" className={styles.actionRow}>
                <span className={styles.itemIcon}><KeyRound size={20} aria-hidden="true"/></span>
                <span className={styles.itemText}><strong>{t.password}</strong><small>{t.passwordDesc}</small></span>
                <ChevronRight size={20} aria-hidden="true"/>
              </Link>
              <div className={styles.infoRow}>
                <span className={styles.itemIcon}><ShieldEllipsis size={20} aria-hidden="true"/></span>
                <div className={styles.itemText}>
                  <strong>{t.factors}</strong><small>{t.factorsDesc}</small>
                  <small className={styles.detail}>{!mfaAvailable ? t.unknown : authenticators.length ? authenticators.join(", ") : t.off}</small>
                  {authenticators.length > 0 && <small>{mfaVerified ? t.active : t.inactive}</small>}
                </div>
              </div>
              <p className={styles.context}>{t.noEnrollment}</p>
            </section>
            <section className={styles.panel} aria-labelledby="security-devices-title">
              <div className={styles.sectionTitle}><MonitorSmartphone size={20} aria-hidden="true"/><h2 id="security-devices-title">{t.devices}</h2></div>
              <div className={styles.infoRow}>
                <span className={styles.itemIcon}><Laptop2 size={20} aria-hidden="true"/></span>
                <div className={styles.itemText}><strong>{t.current}</strong><small>{t.currentDesc}</small></div>
                <span className={styles.chip}>{t.configured}</span>
              </div>
              <div className={styles.deviceAction}>
                <h3>{t.others}</h3><p>{t.othersDesc}</p>
                <form action={action}>
                  <button type="submit" className={styles.secondary} disabled={pending}>
                    {pending ? <LoaderCircle className={styles.spin} size={17} aria-hidden="true"/> : <LogOut size={17} aria-hidden="true"/>}
                    {pending ? t.working : t.doOthers}
                  </button>
                </form>
                <small>{t.caution}</small>
                {state.message && <p className={state.success ? styles.success : styles.error} role={state.success ? "status" : "alert"}>{state.message}</p>}
              </div>
            </section>
          </div>
          <div className={styles.stack}>
            <section className={styles.panel} aria-labelledby="security-local-title">
              <div className={styles.sectionTitle}><Fingerprint size={20} aria-hidden="true"/><h2 id="security-local-title">{t.local}</h2></div>
              <div className={styles.softIcon}><Fingerprint size={32} strokeWidth={1.5} aria-hidden="true"/></div>
              <p>{t.localDesc}</p><p className={styles.context}>{t.localNote}</p>
              <div className={styles.mutedRow}><KeyRound size={18} aria-hidden="true"/><div><strong>{t.passkeys}</strong><small>{t.passkeysDesc}</small></div></div>
            </section>
            <section className={styles.panel} aria-labelledby="security-activity-title">
              <div className={styles.sectionTitle}><Smartphone size={20} aria-hidden="true"/><h2 id="security-activity-title">{t.activity}</h2></div>
              <p className={styles.context}>{t.activityDesc}</p>
            </section>
            <section className={styles.panel} aria-labelledby="security-recovery-title">
              <div className={styles.sectionTitle}><CircleHelp size={20} aria-hidden="true"/><h2 id="security-recovery-title">{t.help}</h2></div>
              <p>{t.helpDesc}</p>
              <Link href="/forgot-password" className={styles.secondary}>{t.reset}<ArrowRight size={17} aria-hidden="true"/></Link>
              <form action={signOut} className={styles.signOutForm}>
                <button type="submit" className={styles.textButton}><LogOut size={17} aria-hidden="true"/>{t.signout}</button>
              </form>
            </section>
          </div>
        </div>
      </div>
    </main>
  );
}
