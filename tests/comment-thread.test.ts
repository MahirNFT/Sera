import test from "node:test";
import assert from "node:assert/strict";
import {isThreadRow,orderedThreadRows,type ThreadRow} from "../lib/social/comment-thread";
test("mixed comments use stable newest-first ordering",()=>{
 const base={author_id:"a",parent_id:null,body:"",mine:false};
 const rows:ThreadRow[]=[{...base,id:"1",kind:"text",created_at:"2026-01-01T00:00:00Z"},{...base,id:"2",kind:"gif",created_at:"2026-01-02T00:00:00Z"},{...base,id:"3",kind:"image",created_at:"2026-01-02T00:00:00Z"}];
 assert.deepEqual(orderedThreadRows(rows).map(x=>x.id),["3","2","1"]);
 assert.ok(rows.every(isThreadRow));assert.equal(isThreadRow({...rows[0],kind:"video"}),false);
});
