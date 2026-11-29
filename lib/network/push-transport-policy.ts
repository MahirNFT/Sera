const ORIGIN = "https://sera.hisabtech.com";

/** Keep notification navigation on the Sera origin, including WHATWG backslash normalization. */
export function safePushDestination(value: string): string {
  if (!value.startsWith("/") || value.startsWith("//") || /[\\\u0000-\u001f\u007f]/.test(value)) return "/notifications";
  try {
    const url = new URL(value,ORIGIN);
    if(url.origin!==ORIGIN || /%(?:2f|5c|00|0a|0d)/i.test(url.pathname)) return "/notifications";
    return url.pathname+url.search+url.hash;
  } catch { return "/notifications"; }
}

/** Expired or malformed deadlines fail closed; calls remain short-lived. */
export function pushTtlSeconds(expiresAt: string | undefined, isMessage: boolean, now: number): number | null {
  if(expiresAt===undefined) return null;
  const seconds=Math.floor((Date.parse(expiresAt)-now)/1000);
  return Number.isFinite(seconds)&&seconds>0 ? Math.min(seconds,isMessage?1800:45) : 0;
}

type Token = {token:string;expiresAt:number};
/** Single-flight per credential identity, with stale results isolated during rotation. */
export function createTokenCache(now:()=>number=Date.now) {
  let cached:{identity:string;value:Token}|null=null;
  let pending:{identity:string;promise:Promise<Token>}|null=null;
  return {
    async get(identity:string,load:()=>Promise<Token>):Promise<string>{
      if(cached?.identity===identity && cached.value.expiresAt>now()+60000) return cached.value.token;
      if(pending?.identity===identity) return (await pending.promise).token;
      cached=null;
      const promise=Promise.resolve().then(load);
      const request={identity,promise};
      pending=request;
      try {
        const value=await promise;
        if(pending===request) cached={identity,value};
        return value.token;
      } finally {
        if(pending===request) pending=null;
      }
    }
  };
}
