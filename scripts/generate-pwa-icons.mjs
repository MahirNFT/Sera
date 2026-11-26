import sharp from "sharp";
import { readFile, mkdir } from "node:fs/promises";
const source=await readFile(new URL("../public/pwa/icon.svg",import.meta.url));
const dir=new URL("../public/pwa/",import.meta.url);
await mkdir(dir,{recursive:true});
for(const [name,size] of [["icon-192.png",192],["icon-512.png",512],["apple-touch-icon.png",180]])await sharp(source).resize(size,size).png().toFile(new URL(name,dir).pathname);
