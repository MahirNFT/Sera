// Deliberate release hold: no activation until isolated and device QA, reviewed
// post/reply visibility, report processing, storage cleanup and deployment checks pass.
export function commentMediaReady(){return false && process.env.SERA_COMMENT_MEDIA_REVIEW_READY==="true";}
