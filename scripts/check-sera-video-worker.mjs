// Bounded host acceptance. No network access, secrets or production writes.
// Run on the actual existing private worker host, before enabling any uploads.
import {execFileSync} from "node:child_process";
import {mkdtempSync,rmSync,statSync} from "node:fs";
import {tmpdir} from "node:os";
import {join} from "node:path";
const run=(bin,args,timeout=15000)=>execFileSync(bin,args,{encoding:"utf8",timeout,maxBuffer:128*1024,stdio:["ignore","pipe","pipe"]});
if(Number(process.versions.node.split(".")[0])<22)throw Error("Node 22+ required");
const ffmpeg=process.env.FFMPEG_BIN||"ffmpeg",ffprobe=process.env.FFPROBE_BIN||"ffprobe";
const temp=mkdtempSync(join(tmpdir(),"sera-worker-acceptance-"));
try{
 const source=join(temp,"source.mp4"),output=join(temp,"output.mp4");
 const start=Date.now();
 run(ffmpeg,["-hide_banner","-nostdin","-loglevel","error","-y","-f","lavfi","-i","testsrc2=size=960x540:rate=24:duration=2","-f","lavfi","-i","sine=frequency=440:duration=2","-c:v","libx264","-preset","ultrafast","-crf","23","-pix_fmt","yuv420p","-c:a","aac","-b:a","128k",source],60000);
 run(ffmpeg,["-hide_banner","-nostdin","-loglevel","error","-y","-protocol_whitelist","file,pipe","-f","mov","-i",source,"-map","0:v:0","-map","0:a:0?","-vf","scale=720:1280:force_original_aspect_ratio=decrease:force_divisible_by=2","-c:v","libx264","-threads","2","-preset","veryfast","-crf","29","-pix_fmt","yuv420p","-c:a","aac","-b:a","96k","-movflags","+faststart","-map_metadata","-1","-map_chapters","-1","-max_muxing_queue_size","1024",output],120000);
 const info=JSON.parse(run(ffprobe,["-v","error","-protocol_whitelist","file,pipe","-f","mov","-show_streams","-show_format","-of","json",output]));
 const video=info.streams.find(s=>s.codec_type==="video"),audio=info.streams.find(s=>s.codec_type==="audio");
 const duration=Number(info.format.duration),sourceBytes=statSync(source).size,outputBytes=statSync(output).size;
 if(video?.codec_name!=="h264"||video.pix_fmt!=="yuv420p"||video.width>720||video.height>1280||audio?.codec_name!=="aac"||!Number.isFinite(duration)||Math.abs(duration-2)>0.5||outputBytes<=0||outputBytes>=sourceBytes)throw Error("Host encoder acceptance failed");
 console.log(JSON.stringify({status:"PASS_OFFLINE_ENCODER",node:process.versions.node,sourceBytes,outputBytes,elapsedMs:Date.now()-start,width:video.width,height:video.height,duration}));
 console.log("This is NOT a production worker heartbeat, storage round trip, moderation or publication approval.");
}finally{rmSync(temp,{recursive:true,force:true});}
