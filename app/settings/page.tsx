import { SettingsText } from "@/components/account/settings-text";
import Link from "next/link";
import {canReviewIdentity} from "@/lib/identity/access";
import {PortfolioEditor} from "@/components/account/portfolio-editor";
import {UsernameEditor} from "@/components/account/username-editor";
import "../profile-identity.css";
import { ProfessionalProfile } from "@/components/account/profile";
import { accountAssets } from "@/lib/account/assets";
import { requiredProfile } from "@/lib/auth/profile";
import { pageMetadata } from "@/lib/seo";
import { signOut } from "@/lib/auth/actions";
import { serverClient } from "@/lib/supabase/server";
import { saveProfileVisibility } from "@/lib/account/visibility";
import { updatePublicPortfolio } from "@/lib/account/public-portfolio";
export const metadata = pageMetadata(
  "/settings",
  "Account settings",
  "Manage your private profile, language and account session.",
);
export default async function Page({searchParams}:{searchParams:Promise<{edit?:string}>}) {
  const edit=(await searchParams).edit==="1";
  const { profile, user } = await requiredProfile();
  let assets = null;
  let filesUnavailable = false;
  try {
    assets = await accountAssets(user.id);
  } catch {
    filesUnavailable = true;
  }
  const db = await serverClient();
  const { data: visibilitySettings } = await db.from("professional_profile_visibility").select("visibility").eq("user_id", user.id).maybeSingle();
  const { data: publicPortfolio } = await db.from("professional_public_portfolios").select("published").eq("user_id",user.id).maybeSingle();
  return (
    <div className="container page account-foundation">
      {profile ? (
        <ProfessionalProfile
          key={edit?"edit":"view"}
          initialEditing={edit}
          profile={profile}
          email={user.email || ""}
          assets={assets}
          filesUnavailable={filesUnavailable}
        />
      ) : (
        <p role="alert"><SettingsText id={0}/></p>
      )}
      <section className="account-security panel"><h2><SettingsText id={1}/></h2><p><SettingsText id={2}/></p><Link className="button secondary" href="/settings/verification"><SettingsText id={3}/></Link>{canReviewIdentity(user)&&<Link className="button secondary" href="/admin/verification"><SettingsText id={4}/></Link>}</section><section className="account-security panel"><h2><SettingsText id={5}/></h2><p><SettingsText id={6}/></p><Link className="button secondary" href="/settings/bin"><SettingsText id={7}/></Link></section>
      <section className="account-security panel"><h2><SettingsText id={8}/></h2><p><SettingsText id={9}/></p><Link className="button secondary" href="/settings/messaging"><SettingsText id={10}/></Link></section>
      <UsernameEditor />
      <PortfolioEditor userId={user.id}/>
      <section className="account-security panel" aria-labelledby="profile-privacy-title">
        <h2 id="profile-privacy-title"><SettingsText id={11}/></h2>
        <p><SettingsText id={25}/></p>
        <form action={saveProfileVisibility} className="sera-visibility-form">
          <label htmlFor="professional-visibility"><SettingsText id={12}/></label>
          <select id="professional-visibility" name="visibility" defaultValue={visibilitySettings?.visibility || "members"}>
            <option value="members"><SettingsText id={13}/></option>
            <option value="connections"><SettingsText id={14}/></option>
            <option value="public"><SettingsText id={15}/></option>
          </select>
          <button className="button" type="submit"><SettingsText id={16}/></button>
        </form>
      </section>
      <section className="account-security panel" aria-labelledby="portfolio-publishing-title">
        <h2 id="portfolio-publishing-title"><SettingsText id={17}/></h2>
        <p><SettingsText id={26}/></p>
        <p><strong><SettingsText id={27}/></strong> {publicPortfolio?.published ? <SettingsText id={28}/> : <SettingsText id={29}/>}</p>
        <div className="sera-visibility-form">
          <form action={updatePublicPortfolio}><input type="hidden" name="intent" value={publicPortfolio?.published ? "unpublish" : "publish"} /><button className="button" type="submit" disabled={!publicPortfolio?.published && visibilitySettings?.visibility !== "public"}>{publicPortfolio?.published ? <SettingsText id={30}/> : <SettingsText id={31}/>}</button></form>
          {publicPortfolio?.published && <Link className="inline-link" href={`/portfolio/${user.id}`}><SettingsText id={18}/></Link>}
        </div>
        {visibilitySettings?.visibility !== "public" && !publicPortfolio?.published && <p><SettingsText id={32}/></p>}
      </section>
      <section className="account-security panel" aria-labelledby="account-safety-title">
        <h2 id="account-safety-title"><SettingsText id={19}/></h2>
        <p><SettingsText id={20}/></p>
        <Link className="inline-link" href="/settings/safety"><SettingsText id={21}/></Link>
      </section>
      <div className="account-security panel">
        <h2><SettingsText id={22}/></h2>
        <p>
          <SettingsText id={33}/>
        </p>
        <Link className="inline-link" href="/forgot-password">
          <SettingsText id={23}/>
        </Link>
        <form action={signOut}>
          <button className="button secondary"><SettingsText id={24}/></button>
        </form>
      </div>
    </div>
  );
}
