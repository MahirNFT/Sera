"use client";
import {useEffect,useState,useSyncExternalStore} from "react";
import {Download,Share,PlusSquare} from "lucide-react";
type InstallEvent=Event&{prompt:()=>Promise<void>;userChoice:Promise<{outcome:"accepted"|"dismissed"}>};
const copy={
 en:{title:"Install Sera",note:"Open Sera like an app, directly from your home screen.",ios:"Open Share, choose Add to Home Screen, enable Open as Web App if shown, then tap Add.",other:"Open your browser menu and choose Install app or Add to Home screen. On Mac Safari use File → Add to Dock.",close:"Close"},
 am:{title:"Sera ን ጫን",note:"Sera ን ከመነሻ ማያ ገጽዎ ይክፈቱ።",ios:"Share ን ይጫኑ፣ Add to Home Screen ይምረጡ፣ Open as Web App ካለ ያብሩ፣ Add ይጫኑ።",other:"የአሳሽዎን ምናሌ ከፍተው Install app ወይም Add to Home screen ይምረጡ።",close:"ዝጋ"},
 om:{title:"Sera fe'i",note:"Sera kallattiin iskiriinii jalqabaa irraa bani.",ios:"Share tuqi, Add to Home Screen filadhu, Open as Web App yoo mul'ate bani, Add tuqi.",other:"Menuu biraawzarii bani; Install app ykn Add to Home screen filadhu.",close:"Cufi"}
};
const serverFalse=()=>false;
function readStandalone(){return window.matchMedia("(display-mode: standalone)").matches||(navigator as Navigator&{standalone?:boolean}).standalone===true;}
function subscribeStandalone(notify:()=>void){
 const media=window.matchMedia("(display-mode: standalone)");
 media.addEventListener("change",notify);
 window.addEventListener("pageshow",notify);
 return()=>{media.removeEventListener("change",notify);window.removeEventListener("pageshow",notify);};
}
function readIos(){return /iPhone|iPad|iPod/.test(navigator.userAgent)||(navigator.platform==="MacIntel"&&navigator.maxTouchPoints>1);}
const subscribePlatform=()=>()=>{};
export function SeraInstallControl({locale,placement}:{locale:string;placement:"drawer"|"landing"|"entry"}){
 const [event,setEvent]=useState<InstallEvent|null>(null);
 const [installationAccepted,setInstallationAccepted]=useState(false);
 const standalone=useSyncExternalStore(subscribeStandalone,readStandalone,serverFalse);
 const installed=standalone||installationAccepted;
 const [guide,setGuide]=useState(false);
 const ios=useSyncExternalStore(subscribePlatform,readIos,serverFalse);
 const t=copy[locale as keyof typeof copy]||copy.en;
 useEffect(()=>{
  const capture=(e:Event)=>{e.preventDefault();setEvent(e as InstallEvent);};
  const done=()=>{setInstallationAccepted(true);setEvent(null);setGuide(false);};
  window.addEventListener("beforeinstallprompt",capture);window.addEventListener("appinstalled",done);
  if(window.isSecureContext&&"serviceWorker" in navigator)void navigator.serviceWorker.register("/sera-firebase-sw.js",{scope:"/"}).catch(()=>{});
  return()=>{window.removeEventListener("beforeinstallprompt",capture);window.removeEventListener("appinstalled",done);};
 },[]);
 async function install(){if(event){try{await event.prompt();const choice=await event.userChoice;if(choice.outcome==="accepted")setGuide(false);}catch{setGuide(true);}finally{setEvent(null);}}else setGuide(v=>!v);}
 if(installed)return null;
 return <section className={"sera-pwa-install sera-pwa-"+placement} aria-label={t.title}><div><strong>{t.title}</strong><small>{t.note}</small></div><button type="button" onClick={()=>void install()} aria-expanded={guide}><Download size={20}/>{t.title}</button>{guide&&<div className="sera-pwa-guide" role="status">{ios?<Share size={20}/>:<PlusSquare size={20}/>}<p>{ios?t.ios:t.other}</p><button type="button" onClick={()=>setGuide(false)}>{t.close}</button></div>}</section>;
}
