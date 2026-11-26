import {webPushConfig} from "@/lib/network/web-push-config";
export const dynamic="force-dynamic";
export async function GET(){
 const config=webPushConfig();
 // One root registration for both PWA installation and existing Firebase push.
 const base='importScripts("/sera-pwa-worker.js","/sera-notification-worker.js");\n';
 const push=config?'try{importScripts("https://www.gstatic.com/firebasejs/13.0.0/firebase-app-compat.js","https://www.gstatic.com/firebasejs/13.0.0/firebase-messaging-compat.js");firebase.initializeApp('+JSON.stringify(config.config)+');firebase.messaging().onBackgroundMessage(payload=>self.seraHandlePush(payload.data));}catch(e){console.warn("Sera push unavailable",e);}' : '';
 return new Response(base+push,{headers:{"Content-Type":"application/javascript; charset=utf-8","Cache-Control":"no-store","Service-Worker-Allowed":"/"}});
}
