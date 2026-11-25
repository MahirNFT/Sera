export const videoReactions = [
 {key:"love",emoji:"❤️",label:"Love"},{key:"clap",emoji:"👏",label:"Clap"},
 {key:"like",emoji:"👍",label:"Like"},{key:"fire",emoji:"🔥",label:"Fire"},
 {key:"wow",emoji:"😮",label:"Wow"},{key:"support",emoji:"🤝",label:"Support"}
] as const;
export type VideoReaction = typeof videoReactions[number]["key"];
export const validVideoReaction=(value:unknown):value is VideoReaction=>videoReactions.some(r=>r.key===value);
export const validVideoId=(value:unknown):value is string=>typeof value==="string"&&/^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(value);
export const tapVideoReaction=(value:VideoReaction|null):VideoReaction|null=>value===null?"love":null;
