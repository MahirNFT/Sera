"use client";
import { useEffect, useRef, useState } from "react";
import { SeraInstallControl } from "./sera-install-control";
import { IdentityBadge } from "@/components/identity/badge";
import { signOut } from "@/lib/auth/actions";
import { MemberAvatar } from "./activity/avatar";
import { ActivityBell, InboxBadge } from "./activity/bell";
import Link from "next/link";
import { usePathname } from "next/navigation";
import {
  Home,
  Search,
  Compass,
  Bookmark,
  LayoutDashboard,
  UserRound,
  X,
  ArrowUpRight,
  Check,
  LogOut,
  Sparkles,
  BriefcaseBusiness,
  FileText,
  MessagesSquare,
  Plus,
  GitPullRequest,
  BadgeInfo,
  CircleHelp,
  ShieldCheck,
  ChevronDown,
  Star,
  Menu,
  Settings,
  UsersRound,
  Pencil,
  Clapperboard,
  ArrowLeft,
} from "lucide-react";
import { useSera } from "./store";
import { LanguageSelector, TranslationNotice } from "./language-selector";
import { Brand } from "./ui";
import { SiteFooter } from "./footer";
import { publicNavigationGroups, memberNavigationGroups, navIsActive, feedAutoHideEnabled, nextFeedChrome } from "@/lib/navigation";
import type { Key } from "@/lib/i18n";
export function Shell({
  children,
  authenticated = false,
  verified = false,
  profileName="SERA member",profilePhoto=null,profileId="",profileHeadline="",identityVerified=false,
}: {
  children: React.ReactNode;
  authenticated?: boolean;
  verified?: boolean;
  profileName?:string;profilePhoto?:string|null;profileId?:string;profileHeadline?:string;identityVerified?:boolean;
}) {
  const { lang, locale, t, notice, storageError } = useSera();
  const pathname = usePathname();
  const privateWorkspace =
    authenticated &&
    [
      "/discover",
      "/videos",
      "/feed",
      "/posts",
      "/members",
      "/dashboard",
      "/employer",
      "/applications",
      "/saved",
      "/settings",
      "/messages",
      "/network/messages",
      "/notifications",
      "/connections",
      "/workspace",
      "/profile",
      "/jobs",
      "/matches",
      "/moderation",
      "/admin/moderation",
    ].some((route) => pathname === route || pathname.startsWith(route + "/"));
  const publicMarketingHome =
    ["/", "/am", "/om"].includes(pathname) && !verified;
  const authEntryPage = ["/sign-in", "/sign-up"].includes(pathname);
  const authBackLabel =
    locale === "am"
      ? "ወደ ድረ-ገጹ ተመለስ"
      : locale === "om"
        ? "Gara marsariitichaatti deebi'i"
        : "Back to website";
  const [open, setOpen] = useState(false);
  const [profileOpen,setProfileOpen]=useState(false);
  const profileMenu=useRef<HTMLDivElement>(null);
  const profileTrigger=useRef<HTMLButtonElement>(null);
  const profileHref=profileId?"/members/"+profileId:"/settings";
  useEffect(()=>{if(!profileOpen)return;const dismiss=(e:PointerEvent)=>{if(!profileMenu.current?.contains(e.target as Node))setProfileOpen(false)};const key=(e:KeyboardEvent)=>{if(e.key==="Escape"){setProfileOpen(false);profileTrigger.current?.focus();}};document.addEventListener("pointerdown",dismiss);document.addEventListener("keydown",key);return()=>{document.removeEventListener("pointerdown",dismiss);document.removeEventListener("keydown",key)}},[profileOpen]);
  const dialog = useRef<HTMLDialogElement>(null);
  const trigger = useRef<HTMLButtonElement>(null);
  useEffect(() => {
    const el = dialog.current;
    if (!el) return;
    if (open) {
      el.showModal();
      const prev = document.body.style.overflow;
      document.body.style.overflow = "hidden";
      return () => {
        document.body.style.overflow = prev;
      };
    }
    if (el.open) el.close();
  }, [open, authEntryPage]);
  useEffect(() => {
    const root = document.documentElement;
    delete root.dataset.navHidden;
    if (!feedAutoHideEnabled(pathname, authenticated, open||profileOpen)) return;

    let chrome = {anchor:Math.max(0,window.scrollY),hidden:false};
    function onScroll() {
      // Clamp elastic overscroll before deciding which way the reader is moving.
      const next=nextFeedChrome(chrome,window.scrollY,root.scrollHeight-root.clientHeight);
      if(next.hidden!==chrome.hidden)root.toggleAttribute("data-nav-hidden",next.hidden);
      chrome=next;
    }
    window.addEventListener("scroll", onScroll, { passive: true });
    return () => {
      window.removeEventListener("scroll", onScroll);
      delete root.dataset.navHidden;
    };
  }, [pathname, open, profileOpen, authenticated]);
  const close = () => {
    setOpen(false);
    trigger.current?.focus();
  };
  const groups = authenticated ? memberNavigationGroups() : publicNavigationGroups();
  const icons: Record<string, typeof Home> = {
    home: Home,
    network:UsersRound,
    settings:Settings,
    discover: Compass,
    saved: Bookmark,
    matches: Sparkles,
    workspace: LayoutDashboard,
    profile: UserRound,
    applications: FileText,
    messages: MessagesSquare,
    employer: BriefcaseBusiness,
    post: Plus,
    pipeline: GitPullRequest,
    featured: Star,
    about: BadgeInfo,
    help: CircleHelp,
    privacy: ShieldCheck,
  };
  return (
    <>
      <a href="#main-content" className="skip-link">
        {t("skipContent")}
      </a>
      {!publicMarketingHome && (
        <>
      <header className={`site-header sera-app-header${authEntryPage ? " sera-auth-entry-header" : ""}`} lang={authEntryPage ? locale : lang} dir="ltr">
        {authEntryPage ? (
          <Link href="/" className="sera-auth-back-link">
            <ArrowLeft size={17} aria-hidden="true" />
            <span>{authBackLabel}</span>
          </Link>
        ) : (
          <button
            ref={trigger}
            type="button"
            className="header-control hamburger"
            aria-label={t("menu")}
            aria-expanded={open}
            aria-controls="navigation-drawer"
            onClick={() => {setProfileOpen(false);setOpen(true);}}
          >
            <Menu size={24}/>
          </button>
        )}
        {authEntryPage ? (
          <Link href="/" className="sera-header-wordmark sera-auth-mark-link" aria-label="Sera home">
            <img className="sera-signature-brand-symbol" src="/sera-signature-symbol.svg" alt="" width={24} height={28}/>
          </Link>
        ) : (
          <Link href={authenticated ? "/feed" : "/"} className="sera-header-wordmark" aria-label="Sera home"><img className="sera-signature-brand-symbol" src="/sera-signature-symbol.svg" alt="" width={24} height={28}/><span>Sera</span></Link>
        )}
        {authEntryPage ? (
          <span className="sera-auth-header-balance" aria-hidden="true" />
        ) : (
          <div className="header-account-controls">
            {authenticated && <Link className="header-control" href="/discover#discover-filter" aria-label="Search" title="Search"><Search size={22}/></Link>}
            {verified && <ActivityBell />}
            {verified && <InboxBadge />}
            {!verified && <div className="sera-guest-header-links"><Link className="sera-guest-signin" href="/sign-in">{lang === "am" ? "ግባ" : "Sign in"}</Link><Link className="sera-guest-signup" href="/sign-up">{lang === "am" ? "መለያ ፍጠር" : "Create account"}</Link></div>}
            {authenticated&&<div className="sera-profile-menu" ref={profileMenu}><button ref={profileTrigger} className="header-control sera-profile-trigger" aria-label="Profile menu" aria-expanded={profileOpen} aria-controls="sera-profile-popover" onClick={()=>setProfileOpen(v=>!v)}><MemberAvatar name={profileName} photo={profilePhoto} size={32}/></button>{profileOpen&&<div id="sera-profile-popover" className="sera-profile-popover" aria-label="Account actions"><div className="sera-profile-popover-name"><MemberAvatar name={profileName} photo={profilePhoto} size={44}/><div><strong>{profileName}{identityVerified&&<IdentityBadge/>}</strong>{profileHeadline&&<small>{profileHeadline}</small>}</div></div><Link href={profileHref} onClick={()=>setProfileOpen(false)}><UserRound size={19}/> View profile</Link><Link href="/settings?edit=1" onClick={()=>setProfileOpen(false)}><Pencil size={19}/> Edit profile</Link><Link href="/settings" onClick={()=>setProfileOpen(false)}><Settings size={19}/> Settings & privacy</Link><SignOutControl userId={profileId}/></div>}</div>}
          </div>
        )}
      </header>
      {!authEntryPage && <dialog
        lang={lang}
        dir="ltr"
        ref={dialog}
        id="navigation-drawer"
        className="drawer sera-refined-drawer"
        aria-labelledby="drawer-title"
        onKeyDown={(event) => {
          if (event.key !== "Tab") return;
          const items = event.currentTarget.querySelectorAll<HTMLElement>(
            'a[href],button:not([disabled]),select:not([disabled]),summary,[tabindex="0"]',
          );
          const visible = Array.from(items).filter(
            (item) => item.getClientRects().length > 0,
          );
          const first = visible[0];
          const last = visible[visible.length - 1];
          if (event.shiftKey && document.activeElement === first) {
            event.preventDefault();
            last?.focus();
          } else if (!event.shiftKey && document.activeElement === last) {
            event.preventDefault();
            first?.focus();
          }
        }}
        onCancel={close}
        onClose={() => {
          setOpen(false);
          trigger.current?.focus();
        }}
        onClick={(e) => {
          if (e.target === e.currentTarget) close();
        }}
      >
        <div className="drawer-inner">
          <div className="drawer-top">
            <Brand small />
            <button
              className="icon-button"
              onClick={close}
              aria-label={t("close")}
              autoFocus
            >
              <X size={21} />
            </button>
          </div>
          {authenticated&&<Link className="sera-drawer-profile" href={profileHref} onClick={close}><MemberAvatar name={profileName} photo={profilePhoto} size={48}/><span>{profileName}{identityVerified&&<IdentityBadge/>}<small>{profileHeadline||"View professional identity"}</small></span><ArrowUpRight size={16}/></Link>}
          <p className="sr-only" id="drawer-title">
            {t("navigation")}
          </p>
          <nav className="grouped-navigation" aria-label={t("navigation")}>
            {authenticated?groups.map(group=><section className="sera-drawer-section" key={group.id}><h3>{t(group.title)}</h3><div className="drawer-group-links">{group.items.map(item=>{const Icon=icons[item.icon];return <Link key={item.href} href={item.href} onClick={close} aria-current={navIsActive(pathname,item.href)?"page":undefined} className={navIsActive(pathname,item.href)?"active":""}><Icon size={19}/><span>{t(item.key)}</span></Link>;})}{group.id==="primary"&&<Link href="/videos" onClick={close} aria-current={navIsActive(pathname,"/videos")?"page":undefined}><Clapperboard size={19}/><span>{locale==="am"?"ቪዲዮዎች":locale==="om"?"Viidiyoo":"Videos"}</span></Link>}{group.id==="preferences"&&<LanguageSelector compact onNavigate={close}/>}</div></section>):groups.map((group) => {
              const active = group.items.some((item) =>
                navIsActive(pathname, item.href),
              );
              const defaultOpen =
                active ||
                (group.id === "explore" &&
                  !groups.some((g) =>
                    g.items.some((item) => navIsActive(pathname, item.href)),
                  ));
              return (
                <details
                  className="drawer-group"
                  key={`${group.id}-${pathname}`}
                  name="sera-navigation"
                  open={defaultOpen}
                >
                  <summary>
                    {t(group.title)}
                    <ChevronDown size={15} />
                  </summary>
                  <div className="drawer-group-links">
                    {group.id === "preferences" && (
                      <LanguageSelector compact onNavigate={close} />
                    )}
                    {group.items.map((item) => {
                      const Icon = icons[item.icon];
                      return (
                        <Link
                          key={item.href}
                          href={item.href}
                          onClick={close}
                          aria-current={
                            navIsActive(pathname, item.href)
                              ? "page"
                              : undefined
                          }
                          className={
                            navIsActive(pathname, item.href) ? "active" : ""
                          }
                        >
                          <Icon size={17} />
                          <span>{t(item.key)}</span>
                          
                        </Link>
                      );
                    })}
                  </div>
                </details>
              );
            })}
          </nav>
          <SeraInstallControl locale={locale} placement="drawer"/>
          {authenticated&&open&&<SignOutControl userId={profileId}/>}
          {!authenticated&&<div className="drawer-actions sera-public-drawer-actions">
            <Link className="sera-public-drawer-signin" href="/sign-in" onClick={close}>{lang === "am" ? "ግባ" : "Sign in"}</Link>
            <Link className="sera-public-drawer-signup" href="/sign-up" onClick={close}>{lang === "am" ? "መለያ ፍጠር" : "Create account"}</Link>
          </div>}
          <p className="drawer-foot">
            {authenticated
              ? lang === "am"
                ? "የእርስዎ የግል መገለጫ እና የሥራ ቦታ።"
                : "Your private account, profile and workspaces."
              : lang === "am"
                ? "ሙያዊ የሥራ ቦታዎንና የአባል ባህሪያትን ለመጠቀም ይግቡ።"
                : "Sign in to access your professional workspace and member features."}
          </p>
        </div>
      </dialog>}
        </>
      )}
      {publicMarketingHome ? (
        <>{children}<SeraInstallControl locale={locale} placement="landing"/></>
      ) : (
        <main id="main-content" className="sera-main" tabIndex={-1}>
          <TranslationNotice />
          {authEntryPage&&<SeraInstallControl locale={locale} placement="entry"/>}
          {children}
        </main>
      )}
      {verified&&privateWorkspace&&!pathname.startsWith("/network/messages")&&!pathname.startsWith("/messages")&&<nav className="sera-mobile-dock" aria-label="Main navigation">{[{href:"/feed",label:"Home",Icon:Home},{href:"/connections",label:"Network",Icon:UsersRound},{href:"/videos",label:"Videos",Icon:Clapperboard},{href:"/jobs",label:"Jobs",Icon:BriefcaseBusiness},{href:"/network/messages",label:"Messages",Icon:MessagesSquare}].map(({href,label,Icon})=><Link key={href} href={href} aria-label={label} aria-current={navIsActive(pathname,href)?"page":undefined}><Icon size={23} strokeWidth={1.8}/></Link>)}</nav>}
      {!privateWorkspace && !publicMarketingHome && <SiteFooter />}
      <div className="toast" role="status" aria-live="polite">
        {notice && (
          <>
            <Check size={17} />
            {notice}
          </>
        )}
      </div>
      {storageError && (
        <div className="storage-warning" role="alert">
          Browser storage is unavailable or contains invalid data. Changes may
          not persist.
        </div>
      )}
    </>
  );
}

function SignOutControl({userId}:{userId:string}){const [confirm,setConfirm]=useState(false);return confirm?<form className="sera-signout-confirm" action={async()=>{if(userId)await import("@/lib/network/message-outbox").then(m=>m.clearChatHistory(userId)).catch(()=>{});await signOut();}}><p>Sign out of SERA?</p><div><button type="button" onClick={()=>setConfirm(false)}>Cancel</button><button type="submit" className="sera-signout-danger">Sign out</button></div></form>:<button type="button" className="sera-signout-control" onClick={()=>setConfirm(true)}><LogOut size={19}/> Sign out</button>;}
