"""Read-only anonymous smoke checks; no cookies, credentials or data mutations."""
import json
import urllib.request
import urllib.error
from concurrent.futures import ThreadPoolExecutor

ORIGINS=("https://sera.hisabtech.com","https://sera.yenedeen.workers.dev")
CHECKS=(
 ("/",200,"text/html", "sera"),
 ("/sign-in",200,"text/html",None),
 ("/manifest.webmanifest",200,"json",None),
 ("/sera-firebase-sw.js",200,"javascript",None),
 ("/api/network/push/config",401,None,None),
 ("/api/post-media/00000000-0000-4000-8000-000000000001",404,None,None),
)
class NoRedirect(urllib.request.HTTPRedirectHandler):
 def redirect_request(self,*args,**kwargs): return None
def check(item):
 origin,(path,wanted,mime,needle)=item
 try:
  req=urllib.request.Request(origin+path,headers={"User-Agent":"SeraProductionReadOnlyQA/1.0","Accept":"*/*"})
  opener=urllib.request.build_opener(NoRedirect)
  try: response=opener.open(req,timeout=15)
  except urllib.error.HTTPError as exc: response=exc
  with response as res:
   code=res.status
   ct=res.headers.get("Content-Type","").lower()
   body=res.read(200000)
   ok=code==wanted and (not mime or mime in ct) and (not needle or needle.encode() in body.lower())
   if path=="/manifest.webmanifest" and ok:
    try:
     manifest=json.loads(body)
     ok=bool(manifest.get("icons")) and manifest.get("display") in ("standalone","fullscreen","minimal-ui")
    except (ValueError,TypeError,AttributeError): ok=False
   if path=="/sera-firebase-sw.js" and ok: ok=b"sera-pwa-worker" in body
   return {"origin":origin,"path":path,"status":code,"expected":wanted,"mime":ct,"pass":ok}
 except Exception as exc: return {"origin":origin,"path":path,"error":type(exc).__name__,"pass":False}
if __name__=="__main__":
 with ThreadPoolExecutor(max_workers=3) as pool:
  results=list(pool.map(check,[(o,c) for o in ORIGINS for c in CHECKS]))
 for r in results: print(json.dumps(r))
 # Distinguish failed endpoint checks from deployment; this workflow never changes DNS.
 raise SystemExit(0 if all(r["pass"] for r in results) else 1)
