"use client";
import { useEffect, useRef, useState } from "react";
import { Video, VideoOff, Mic, MicOff, Radio, ShieldCheck, Monitor, X } from "lucide-react";
import styles from "./studio.module.css";

export default function LiveStudio() {
  const video = useRef<HTMLVideoElement>(null);
  const media = useRef<MediaStream | null>(null);
  const generation = useRef(0);
  const [active, setActive] = useState(false);
  const [muted, setMuted] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [title, setTitle] = useState("");
  const [quality, setQuality] = useState("480");
  useEffect(() => () => { generation.current++; media.current?.getTracks().forEach(t => t.stop()); }, []);
  function stop() {
    generation.current++;
    media.current?.getTracks().forEach(t => t.stop());
    media.current = null;
    if (video.current) video.current.srcObject = null;
    setActive(false); setBusy(false); setMuted(false);
  }
  async function start() {
    const request = ++generation.current;
    setBusy(true); setError("");
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ video: { height: { ideal: Number(quality) }, facingMode: "user" }, audio: true });
      if (request !== generation.current) { stream.getTracks().forEach(t => t.stop()); return; }
      media.current = stream;
      if (video.current) video.current.srcObject = stream;
      setActive(true);
    } catch { if (request === generation.current) setError("Camera or microphone unavailable. Check permissions and try again."); }
    finally { if (request === generation.current) setBusy(false); }
  }
  function toggleMic() {
    const next = !muted;
    media.current?.getAudioTracks().forEach(t => { t.enabled = !next; });
    setMuted(next);
  }
  return <main className={styles.studio}>
    <header className={styles.header}><div><span className={styles.eyebrow}><Radio size={16}/> SERA LIVE STUDIO</span><h1>Your stage awaits.</h1><p>Share your expertise. Start a conversation.</p></div><span className={styles.private}><ShieldCheck size={16}/> Private rehearsal</span></header>
    <div className={styles.layout}>
      <section className={styles.stage} aria-label="Camera preview">
        <video ref={video} autoPlay muted playsInline className={styles.video}/>
        {!active && <div className={styles.placeholder}><Video size={42}/><h2>Ready when you are</h2><p>Enable your camera to preview your broadcast.</p></div>}
        <div className={styles.top}><span>PREVIEW</span><span>{quality}p target</span></div>
        <div className={styles.controls}>
          <button type="button" disabled={busy} onClick={active ? stop : start} aria-label={active ? "Stop camera" : "Start camera"}>{active ? <VideoOff/> : <Video/>}</button>
          <button type="button" disabled={!active} onClick={toggleMic} aria-label={muted ? "Unmute microphone" : "Mute microphone"}>{muted ? <MicOff/> : <Mic/>}</button>
          <button type="button" onClick={stop} aria-label="End rehearsal"><X/></button>
        </div>
      </section>
      <aside className={styles.panel}>
        <span className={styles.eyebrow}>BROADCAST SETUP</span><h2>Make it yours.</h2>
        <label htmlFor="live-title">Stream title</label><input id="live-title" maxLength={120} value={title} onChange={e => setTitle(e.target.value)} placeholder="What are you sharing today?"/>
        <label htmlFor="live-quality">Preview quality</label><select id="live-quality" value={quality} disabled={active || busy} onChange={e => setQuality(e.target.value)}><option value="360">360p · Data saver</option><option value="480">480p · Balanced</option><option value="720">720p · High quality</option></select>
        <div className={styles.notice}><Monitor size={20}/><div><strong>Local preview only</strong><p>No media leaves your device. Public broadcasting requires a configured streaming provider.</p></div></div>
        {error && <p role="alert">{error}</p>}
        <button className={styles.primary} type="button" disabled={busy} onClick={active ? stop : start}>{busy ? "Connecting…" : active ? "End rehearsal" : "Start rehearsal"}</button>
        <button className={styles.disabled} type="button" disabled>Go Live · Not configured</button>
      </aside>
    </div>
  </main>;
}
