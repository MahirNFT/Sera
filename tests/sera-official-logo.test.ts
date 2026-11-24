import { readFileSync } from "node:fs";
import { test } from "node:test";
import assert from "node:assert/strict";
const read=(path:string)=>readFileSync(path,"utf8");
const canonical=read("public/sera-signature-symbol.svg");
const paths=[...canonical.matchAll(/<path fill="([^"]+)" d="([^"]+)"/g)].map(m=>[m[1],m[2]]);
test("official Sera marks retain supplied shape and exact colors",()=>{
  assert.deepEqual(paths.map(p=>p[0]),["#414B60","#8292AD"]);
  assert.match(canonical,/<rect x="148" y="10" width="24" height="24" rx="5" fill="#8292AD"/);
  for(const file of ["mark-light.svg","mark-dark.svg","primary-light.svg","primary-dark.svg"]){
    const svg=read("public/sera-signature/"+file);
    for(const [color,path] of paths) assert.ok(svg.includes('fill="'+color+'" d="'+path+'"'),file);
    assert.match(svg,/<rect x="148" y="10" width="24" height="24" rx="5" fill="#8292AD"/);
  }
  assert.match(read("components/shell.tsx"),/sera-header-wordmark[^\n]*sera-signature-symbol\.svg/);
  assert.match(read("lib/emails/render.ts"),/sera-signature-email\.png/);
  const png=readFileSync("public/sera-signature-email.png");
  assert.equal(png.subarray(0,8).toString("hex"),"89504e470d0a1a0a");
});
