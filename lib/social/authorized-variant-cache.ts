import {validWebpVariant} from "./private-media-variant-policy";

type Entry={data:Uint8Array;expires:number};
/** Process-local, bounded derivative cache. Call only AFTER caller's storage RLS check
 * and original download; keys must include the original content digest. Never cache auth. */
export class AuthorizedVariantCache {
 private readonly entries=new Map<string,Entry>();
 private readonly pending=new Map<string,Promise<Uint8Array|null>>();
 private bytes=0;
 constructor(private readonly maxBytes=16*1024*1024,private readonly maxEntries=128,private readonly ttlMs=300000,private readonly maxPending=8,private readonly now=Date.now){}
 private remove(key:string){const e=this.entries.get(key);if(e){this.bytes-=e.data.byteLength;this.entries.delete(key);}}
 async getOrCreate(key:string,make:()=>Promise<Uint8Array|null>):Promise<Uint8Array|null>{
   const e=this.entries.get(key);
   if(e&&e.expires>this.now()){this.entries.delete(key);this.entries.set(key,e);return e.data;}
   this.remove(key);
   const active=this.pending.get(key);if(active)return active;
   // Under overload the caller can serve its already-authorized original rather than queue CPU work.
   if(this.pending.size>=this.maxPending)return null;
   const task=Promise.resolve().then(make).then(data=>{
     if(!data||!validWebpVariant(data))return null;
     if(data.byteLength<=this.maxBytes&&this.maxEntries>0){
       this.entries.set(key,{data,expires:this.now()+this.ttlMs});this.bytes+=data.byteLength;
       while(this.bytes>this.maxBytes||this.entries.size>this.maxEntries){
         const oldest=this.entries.keys().next().value;if(oldest===undefined)break;this.remove(oldest);
       }
     }
     return data;
   }).finally(()=>{this.pending.delete(key);});
   this.pending.set(key,task);return task;
 }
}
export const authorizedVariants=new AuthorizedVariantCache();
