# Sera Camera — standalone Android release
Proposed version 1.0.166 (168); do not publish or bump release-version.properties until 1.0.165 is verified and integrated.
Initial slice: composer entry, CameraX full-screen photo/video/document, review, four-photo album, rotate/undo, basic multipage PDF, private draft handoff. Existing chat transport caps attachments at 5 MiB; clip recording limits reserve container overhead. No automatic upload, no public sharing, no camera use during active calling.
Required before production: actual camera instrumentation, signed camera/calling/upgrade/feed checks, physical low-end Android test, real attachment delivery and localization. Advanced editing (crop/filter/text/annotation, video trim/cover/speed), document edge correction, persistent capture drafts, full-resolution quality selection and any larger attachment policy remain subsequent implementation milestones. Do not claim them shipped.

## Integrated editor milestone
Integrated the published 1.0.165 stable commit a4b4bd934d38b15488fb12b3e4dbe523dd4b79eb. Added top/bottom text overlays, manual four-corner perspective correction, bounded MP4 keyframe-aligned trim and mute, and real video capture/remux and image transformation instrumentation. These changes await fresh CI. Still outstanding: encrypted capture draft recovery, annotation drawing, arbitrary crop and text positioning, video timeline covers/speed/multi-clip, automatic edge detection, translations, physical Android and actual authenticated media delivery; not yet a final APK.

Encrypted account-and-conversation-scoped capture draft storage and restore/clear tests added. This is separate from the outbox, so reopening a camera draft cannot send a message. Pending CI and device lifecycle checks; remaining work includes drawing/free positioning, video covers/speed/multi-clip, automated document detection, translations and signed physical-device/media-delivery validation.

Latest milestone: freehand bounded photo markup with brush color/width/undo, main camera controls translated into English/Amharic/Afaan Oromo, high-contrast document edge suggestions with manual confirmation and tests. Localization still needs native-speaker review and exception/preview audit. Automatic suggestions are conservative rectangular estimates, not arbitrary perspective recognition. Remaining advanced video multi-clip, cover selection, speed, free-position text, real device and signed release QA remain open.

Candidate version 1.0.166 / 168 is assigned on the isolated branch for signed preflight. Public publishing remains explicitly restricted to main or stable integration; no merge authorized until remaining scope and fresh validation are satisfied. The version assignment is not a public release.

## 1.0.169 integration
Candidate version 1.0.169 (171) on published 1.0.168 baseline 3ceb9cc. Camera-specific changes integrated while retaining stable logo assets, inbox continuity, profile, footer and header. Signed candidate workflow verifies upgrade from 1.0.168; it cannot publish from the camera branch. Existing advanced-feature and physical-device gates remain open. No Marketplace changes.
