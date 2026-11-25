import sharp from "sharp";
export const COMMENT_MEDIA_MAX=2_000_000;
export type CommentMediaKind="image"|"sticker"|"gif";
export function isCommentMediaKind(value:unknown):value is CommentMediaKind{return value==="image"||value==="sticker"||value==="gif";}
export async function normalizeCommentMedia(input:Buffer,kind:CommentMediaKind,declared:string){
 if(!isCommentMediaKind(kind)||input.length<1||input.length>COMMENT_MEDIA_MAX)throw Error("Invalid attachment size or kind");
 const formats:Record<string,string>={"image/jpeg":"jpeg","image/png":"png","image/webp":"webp","image/gif":"gif"};
 const expected=formats[declared];if(!expected)throw Error("Unsupported attachment format");
 if(kind==="gif"?expected!=="gif":expected==="gif")throw Error("Attachment kind mismatch");
 if(kind==="sticker"&&!["png","webp"].includes(expected))throw Error("Unsupported sticker format");
 const source=sharp(input,{animated:true,limitInputPixels:16_000_000,failOn:"warning"});
 const meta=await source.metadata();
 if(meta.format!==expected||!meta.width||!meta.height)throw Error("File format mismatch");
 const pages=meta.pages??1, height=meta.pageHeight??meta.height;
 if(meta.width>4096||height>4096||pages>40||meta.width*height*pages>16_000_000)throw Error("Attachment decode limit");
 if(kind!=="gif"&&pages!==1)throw Error("Animated attachment must be a GIF");
 if(kind==="gif"&&(pages<2||height>1024||meta.width>1024||!meta.delay||meta.delay.length!==pages||meta.delay.some(d=>d<20||d>10000)||meta.delay.reduce((a,b)=>a+b,0)>20000))throw Error("GIF animation limit");
 const output=kind==="gif"?await source.resize({width:480,height:480,fit:"inside",withoutEnlargement:true}).gif({effort:3,reuse:false,loop:0}).toBuffer():
   await source.rotate().resize({width:kind==="sticker"?512:1024,height:kind==="sticker"?512:1024,fit:"inside",withoutEnlargement:true}).webp({quality:78}).toBuffer();
 if(output.length<1||output.length>COMMENT_MEDIA_MAX)throw Error("Processed attachment too large");
 return {bytes:output,mime:kind==="gif"?"image/gif":"image/webp",extension:kind==="gif"?"gif":"webp"};
}
