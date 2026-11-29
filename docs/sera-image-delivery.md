# Sera image delivery follow-up

Stage after the 1.0.192 composer hotfix. Do not overlap its CI or merge this branch until the predecessor is integrated.

First slice: coalesce same-owner public thumbnail cache misses with bounded striped locks, recheck the encrypted cache inside the lock, preserve three concurrent downloads and generation fences, propagate cancellation, and do not retry a failed preview through the same preview endpoint before authorized original fallback. Existing restricted-network and 401/403/404 behavior remains. No private disk caching or visibility changes.

Remaining: inspect signed avatar issuance and reuse across screens; instrument cache hit rate and time-to-first-image without logging identifiers or URLs; precompute responsive WebP variants at upload for post images, covers and avatars with verified RLS/deletion lifecycle; backfill existing media only after storage-budget and authorization checks; optimize thumbnails, messaging attachments and video posters separately; verify web and Android under slow networks. Cloudflare R2 is not enabled. Existing resize endpoint still downloads the authorized original, so this patch does not solve cold-origin latency. No measured speed gains yet, no additional billing.

Second slice: coalesce directory avatar signed-URL requests without extending the existing 60-second reuse window, fence results across account cache clear, record anonymous thumbnail cache/network elapsed time. No actual device benchmarks yet.

Release candidate 1.0.193: server-side content-addressed, bounded process-local derivative reuse and concurrent resize coalescing after each original storage RLS check. Lazy coverage of existing and new images on preview request; no bulk rewrite, no persistent backfill, no public cache. Web origin deployment is separate and must be verified before claiming server improvement live. Cold original transfer remains; persistent upload variants, full media surface coverage and physical device metrics remain follow-up. No paid services activated.


1.0.196 HyperSpeed first candidate: cancellation-aware bounded native thumbnail HTTP requests, validated cached decode dimensions, corrupt-cache eviction, no new network thumbnail requests while offline, retry on network availability/identity changes, and constrained-link original fallback suppression. Preserve generation fencing, three active transfer limit and all existing authorization behavior. No measured device speed claim; persistent derivatives and full media coverage remain outstanding.

Second 1.0.196 candidate: initialize feed cache identity from the existing authenticated session synchronously, key cached feed preview state by session/token, reset saved-thumbnail state at identity/revision change, evict invalid cached bitmaps and retry failed feed reads only on network reconnection/change (not authentication errors or active requests). Unit tests exercise reconnect policy. No additional requests for healthy feeds. This is a queued candidate, not measured or deployed.
