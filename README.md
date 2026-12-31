# Lumina — Liquid Glass Lock Clock

Original Android app (package `com.shahriar.lumina`) that brings the
OriginOS-style AOD-to-lock-screen liquid-glass clock and wallpaper effects,
plus the Samsung One UI lock-screen feature set, to any phone. All effects
are original code; no copied assets or branding. No internet permission.

## Layout (v2.5.8) — Wiggle motion matched to Shahriar's video
Frame-measured from his OriginOS recording: painted subject shifts
~4% of screen width, wobbles ~1.15 Hz side-to-side + up-down,
elastic stretch/bulge, settles in ~1 s, background still.
Defaults tuned to that profile (refraction 55%, strength 72%,
bounciness 62%, spring 1.18 Hz); force-proportional, painted
area only, all directions. Untouched old defaults upgrade once.

## Layout (v2.5.7) — Wiggle jellies in all directions + relaunch fix
Painted area moves up-down AND right-left regardless of brush-stroke
direction (cross-coupled isotropic jelly spring; vertical mesh
displacement no longer cancels at screen centre). Video-feel
defaults preserved (refraction 65%, strength/bounciness 82%).
Relaunch accumulation fixed: idle Wiggle wallpaper no longer
redraws at vsync forever in the shared process (1 fps heartbeat,
shake/touch wakes), engine prefs reloads coalesced (was ~60 per
save), safe-mode healing persisted (no alternating crash loop),
gallery thumbnails generate off the main thread, resume reload
only on picture change. Stress-tested 10 launch/kill/heal cycles.

## Layout (v2.5.6) — sell-ready: video-feel defaults + crash-proof relaunch
Default stretch/wobble tuned to Shahriar's OriginOS video: refraction
65%, Wiggle strength 82%, bounciness 82%, ~1.56 Hz elastic
side-to-side oscillation with stronger squash-and-stretch, settling
naturally; force-proportional preserved. Untouched old defaults
upgrade once; changed sliders are respected.
Recents-kill relaunch fixed: launch breadcrumb committed
synchronously, app always starts clean on Select picture after
process death, picture/blur decode off the main thread (placeholder
first), wallpaper-engine decode no longer blocks the UI thread.
Stress-tested: 12 mixed-size uploads with kill-restore between each.

## Sell-ready summary
**What it does:** pick any picture (any size — original stored
byte-for-byte, same resolution/quality), brush the exact area,
Wiggle jelly lives only there; shake/tilt hard = strong, gentle =
gentle. Apply sets a real live wallpaper (home/lock/both via the
system sheet). Clean picture only — no clock/widgets/shortcuts on
the wallpaper; the phone's own lock clock keeps running.
**How to use:** Your photo → tap Custom/Subject/Background and
brush the area (or Full image) → Done → adjust Refraction/Wiggle
strength if wanted → Apply → choose Home/Lock/Both.
**Honest limits:** a normal app cannot replace the PIN/fingerprint
lock or true AOD; effect area is brush-painted (no fake AI
segmentation); video wallpaper shows a poster frame on the live
wallpaper; shake/tilt feel and battery depend on the phone.

## Layout (v2.5.5) — cover-fit picture, painted-area-only Wiggle
Picture covers the screen (no blur bands, pinch crop), mask cell-max
sampling + no full-image fallback (painted area only jellies, rest
still), stronger force-proportional jelly, brush default 35%, tile
icons, Apply sheet ghost fix.

## Layout (v2.5.4) — second-launch crash fix + full bug hunt

Crash breadcrumb + safe mode: if the previous run crashed or died
during launch, the next launch starts with default settings, saved
media not loaded, trigger service stopped — the app always opens.
Sticky foreground service no longer runs in picture+Wiggle scope
(phone's own clock) and cannot crash-loop the process. NaN/Infinity
settings and sensor values sanitised, truncated pictures refused on
import, new picture clears old mask, empty Custom mask falls back to
full-image Wiggle, wallpaper engine callbacks isolated, mask reload
only on file change, low-memory cache drop, backup restore disabled.

## Layout (v2.5.3) — repeat-upload / background-resume fix

Second/tenth picture uploads always work, including after leaving the
app in the background or process death: imports are serialized with a
unique temp file, the copied file is verified before replacing the
previous picture, cached display bitmaps are freed before each fresh
decode (no double-huge-bitmap OOM), the bitmap cache key includes
mediaRev+length+mtime, each import is persisted immediately with a
fresh mediaRev, and settings reload on resume. Original picture is
still stored byte-for-byte.

## Layout (v2.5.2) — big image upload fix, original preserved

Any-size picture upload works without crash: import runs off the main
thread with a loading state, the ORIGINAL file is stored byte-for-byte
(same dimensions, same quality — never shrunk or recompressed), and
only display decoding is sampled to screen resolution (1440x2560 cap,
OOM-retry, EXIF rotation, ImageDecoder fallback for HEIC/HEIF) so the
editor/wallpaper cannot OOM. Corrupt/unsupported files show a clear
error and leave the previous picture untouched.

## Layout (v2.5.1) — crash + brush size fix

App no longer exits after loading: settings load falls back on corrupt/
type-mismatched prefs, custom photo and mask decode are size-capped and
guarded, mask PNG writes are serialized + atomic (concurrent stroke-end
writes corrupted it), sensor values/registration and wallpaper draw/
preference callbacks are guarded. Brush minimum is now fine detail:
slider starts at 0 and maps exponentially, min diameter ~1.4% of card
width (was ~12.5% at minimum), preview ring matches stroke width.

## Layout (v2.5.0) — brush/eraser/effect fixes

Eraser and brush-size now take effect immediately (stale gesture closure
fixed), clear Brush | Eraser switch with live size-preview ring at the
finger, no-slop stroke following with historical points, one version bump
per segment (no per-point recomposition), mask PNG saved off-thread.
Wiggle deformation stronger, painted area no longer envelope-killed,
Refraction slider visibly scales the jelly, tap/drag-pull on the picture
in editor AND on the live wallpaper, wallpaper reloads the brush mask on
every settings change (was stale). Wiggle is force-proportional like his video: measured shake/gyro force
maps to spring energy and deformation amplitude (gentle = gentle, hard =
strong, no fixed-strength trigger), direction follows the throw, tilt
bend proportional to tilt angle, settles naturally — same mapping in
editor and wallpaper. Scope unchanged: picture + Wiggle only,
clean wallpaper, phone's own clock.

## Layout (v2.4.0) — picture + Wiggle only (Shahriar's final scope)

"Khali ami pic select korbo ar oikhane wiggle effect bosabo ar kisu na."
Select picture (your photo or a built-in picture) → Wiggle editor: clean
picture card (no clock/date/widgets/shortcuts — phone's own clock runs),
Decoration panel with Effect area (Custom/Subject/Background/Full image
tiles + refraction slider) and Dynamic effects (Wiggle + strength slider),
brush screen (Cancel/Done, brush size, eraser) where the painted area is
exactly where Wiggle happens — visibly painted in real time, same area in
the live wallpaper with touch/shake/tilt. Apply sets the live wallpaper.
All other panels/categories removed from the interface. Fixes from his
v2.3.0 recording: Apply no longer clipped, single sliders (no stacked
second slider), panel content fully visible, fake home icon grid gone.

## Layout (v2.3.0) — exactly the video, own additions removed

Decoration panel shows ONLY Effect area | Dynamic effects; gallery is
Albums/Wiggle/Flip cards/Glint/Origin sticker/Colorful photos/Film filter
+ OriginOS/Glowing flowers sections + More themes pill; no toggle pills,
hints, search bar or ON/OFF pill in editor/gallery (opt-in clock/widget
toggles live in the Clock panel; filters/stickers/pet/text live in the
Wallpapers panel). Same tap → same panel, same slide/spring as video.

## Layout (v2.2.0) — dark reference-video arrangement, clean wallpaper, smooth animation

**Wallpaper = clean picture + effect by default.** No clock, date, widgets,
Now Bar or shortcuts are drawn on the live wallpaper, and the phone's own
lock clock runs — Lumina clock/chrome is opt-in only (Home page toggles
add clock/widgets/shortcuts/Now Bar to the wallpaper later if wanted;
Clock panel toggle adds the Lumina lock clock). Per Shahriar's latest
reference video his OriginOS is dark: gallery is BLACK with white text and
a floating "More themes" pill, editor is an INSET rounded phone card on
black with neighbouring cards peeking, "+ Add kit" dashed box, eye preview
and "Pinch to crop"; panels are short, translucent, rounded, sliding over
the card bottom. Clock drag stays removed, photo fit-whole, brush never
exits. Side-by-side comparisons: `screenshots/compare-*.jpg`.

**Animation smoothness (v2.2):** effect phase publishes every frame (was
30 fps-gated), live wallpaper is Choreographer/vsync-paced (was a drifting
33 ms timer) with battery/music/sticker data cached per second, editor
tilt/flip state is read in the draw phase only (no whole-editor
recomposition per frame), panel height springs, tab content slides with
spring, tab underline glides, blur recomputes in 0.05 steps while dragging.

**More themes gallery** (home): circular category icons (Albums, Wiggle,
Flip cards, Glint, Origin sticker, Colorful, Film filter, Pet pals, Clock,
Widgets) and section rows of tall theme cards (OriginOS, Glowing
flowers, Wiggle, Dynamic lock screen, Photo ambient, Generative wallpaper,
Combinations). Card/category tap opens the **editor**: Cancel · ‹ Lock
screen / Home screen / AOD › · Apply, eye preview, and bottom circular
buttons **Combinations / Wallpapers / Decoration / Depth effect**. Panels
slide up over the wallpaper (Select combination, Select wallpaper with
Suggest | Gallery | Frame | Effect tools, Decoration with Effect area |
Dynamic effects, Depth brush with Cancel/Done). Tap the clock for the
clock editor (Font and colour | Style), tap "+ Add widgets" for widgets,
tap a corner shortcut to change it, long-press for clean preview. Apply
commits + opens the live-wallpaper picker; Cancel discards edits.

## One UI + OriginOS features (all on the live wallpaper)

Clock styles (Glass/Digital/Stacked/Analog/Outline/Animated), fonts,
thickness, colour swatches + adaptive + palette colour, transparency,
adaptive clock; widgets row (real battery/date/photo/music/clock, ordered
by selection); Now Bar (real music/charging/timer, tap to expand);
customisable corner shortcuts (phone/camera/torch/calculator/messages/
clock, real intents + torch); Suggest style from photo colours, Frame
cutouts, Effect filters, Variations, Dynamic lock rotation, Photo ambient
(time tone + manual rain/snow/sunshine), Generative wallpaper (procedural
on-device art — Samsung Galaxy AI cloud cannot be cloned, labelled
honestly), palette extraction; Wiggle/Flip/Glint/Glowing/StickIt stickers
+ trendy labels/Colorful/Film/Pet Pals (touch, charging, music via media
session, day/night)/Depth/Combinations (Natural, Lights)/Text Vibe/
Vibrant Widgets/AOD styles + AOD Live Updates/material styles
(Opaque/Transparent/Glass)/glow accents. Notifications (dot/icons/cards)
and music need the optional notification-access grant; nothing leaves the
phone. Subject depth is brush-based (no fake segmentation). User photos
fit whole by default — no auto crop/zoom; pinch in Frame to crop manually.
Clock position is fixed by design.

## Design

- **Logo** — glass bird/wave spiral clock (violet to cyan liquid-glass
  ring, bird head, wave curl, glowing hands), chosen by Shahriar.
  Adaptive icon + legacy mipmaps + monochrome generated by
  `tools/make-icons.py`; the same mark sits in every tab header and on
  the animated splash (spring scale-in + shine sweep).
- **Identity** — "liquid glass at night": aurora-gradient background with
  drifting glow orbs, glass section cards with gradient hairlines and
  numbered chips, floating glass bottom navigation with a spring pill,
  animated segmented controls, gradient primary buttons, press-scale
  feedback and staggered spring entrances everywhere. System
  animations-off is respected.
- **Clock position is fixed by design** — centred, correct top spacing,
  on preview, lock screen and AOD. There is no drag-position control;
  legacy saved offsets migrate to the fixed position on upgrade. Clock
  size, tint, 12/24-hour and date remain customisable.

## Live wallpaper

**Set as wallpaper** (Home and Wallpaper areas) opens the system
live-wallpaper picker with Lumina pre-selected and a real preview. The
effects then sit **on the actual wallpaper** — same rendering pipeline as
the editor preview: your photo or built-in art, the selected dynamic
effect (Wiggle mesh, Glint, Glowing, Water Drop, Waves, Liquid Glass),
Flip Cards (tilt to flip), filter, stickers, pet, custom text, Depth
brush layer, and the glass clock + date, driven by tilt/shake sensors.
Changing any setting in the app updates the wallpaper live — no need to
re-set it. Rendering pauses when the wallpaper is not visible
(~30 fps while animated). Android asks whether to apply it to the Home
screen, Lock screen, or both; wording may differ on OriginOS. Honest
note: a **video** source shows its poster frame with effects and clock on
the wallpaper (a video surface cannot be composited under the glass
clock); the moving video still plays on the lock overlay. Live-wallpaper
behaviour on OriginOS is phone-untested until confirmed on the device.

## Changelog

- **v1.6.0** — panel density matched to Shahriar's OriginOS reference
  videos: short full-width sheet, centred title + ✕ close, underline
  sub-tabs per area, tile rows first (peek shows real controls, never help
  paragraphs — help collapsed into info rows), circular setup icon row on
  Home, tall combination cards, eye preview button, brush/crop
  Cancel/Done pills, wave-ended refraction/brush sliders; sheet opens at
  its first controls on every area switch. Clock digits now laid out
  per-glyph with a fixed gap so outlines never overlap at huge sizes.

- **v1.5.0** — real live wallpaper (effects + clock on the actual
  home/lock wallpaper, settings apply live, sensor-driven, pauses when
  hidden); Set-as-wallpaper card on Home + Wallpaper with live Active
  status; Decorate hint pill no longer overlaps the date.

- **v1.4.1** — layout proportions from a real-phone screenshot: bottom sheet
  is now screen-proportion based (peek 25% / expanded 55%, drag or tap) so
  the clock is never clipped and the canvas stays dominant; bottom-nav pill
  geometry fixed (no overflow/overlap); tighter top bar; screenshots/tests
  at real 1080×2400 tall-phone aspect.
- **v1.4.0** — full-screen canvas editor, instant photo refresh.

## Effects

- **Wiggle** — the wallpaper photo itself deforms through a jelly mesh:
  gently shake the phone and the selected area wobbles, bulges and springs
  back with overshoot; holding the phone tilted bends it; dragging the
  wallpaper pulls the jelly and releasing springs it back. Strength and
  bounciness sliders, "Test wiggle" button in the editor.
- **Glint** — holographic iridescent sheen + sparkles sweep across the
  wallpaper as you tilt, intensity slider.
- **Flip Cards** — pick 2–4 of your own photos; tilt left/right to flip
  between them (Flip 3D, Slide, Fade, Zoom transitions), reorder/remove in
  the Wallpaper screen, indicator dots on the lock screen.
- **Glowing** — breathing light-and-shadow animation over the wallpaper,
  speed/intensity sliders, plus two built-in floral-glow wallpapers
  (Floral Dawn / Floral Dusk, generated in code).
- **Depth** — brush your subject and it stands in front of the glass clock,
  moving at a different parallax rate than the background, so the clock
  sits behind the subject. Honest brush-based depth; no fake
  auto-segmentation.
- **Stickers** — original drawn stickers (star, heart, flower, paw, moon,
  sun, butterfly, crown) plus a photo sticker from your own photo; drag to
  move, size/rotation sliders, delete; they wiggle with the jelly.
- **Pet companion** — cat/dog/bunny drawn in code: breathing, blinking,
  tail wag, leans with tilt, startled bounce on shake, sleepy at night,
  charging bolt from the real battery state. Drag to position.
  (Music-playback reaction is not included: detecting it reliably would
  need invasive notification access.)
- **Filters** — Film, Colorful, Mono, Warm, Cool, Vintage, Vivid colour
  matrices on the wallpaper and inside the glass digits, intensity slider.
- **Combinations** — one-tap presets (Wiggle Pop, Glint Concert, Flip
  Memories, Glowing Garden, Depth Portrait, Film Classic) that really set
  effect + filter + tint + extras; tweak afterwards.
- **Your text** — custom lock-screen text, 4 font styles, size, colour,
  drag position.
- **Video wallpaper** — your own video, muted and looping, with glass
  clock + tilt parallax over it; pauses when not visible. Jelly mesh
  effects cannot deform a video surface and pause in Video mode (the UI
  says so); Glint/Glowing/filters/stickers/pet still work over video.
- **AOD styles** — Small clock, Big outline clock, Clock + date, following
  the chosen glass tint.
- Plus everything from v1.0.0: black AOD-style intro springs into huge
  full-width translucent glass digits (wallpaper inside digits is blurred,
  brightened and offset — refraction — with a bright edge highlight); own
  photo or built-in wallpapers; drag clock, pinch crop, Water Drop /
  Waves / Liquid Glass effects, refraction slider, Full/Custom brush
  effect area; customize size/glass/tint/12-24h.

## Honest limits

- Trigger: foreground service + full-screen-intent notification on
  screen-on, boot restart, once per wake cycle. Swipe up / tap ring
  reveals the phone's own PIN/fingerprint lock — Lumina never replaces it,
  and the AOD phase is an intro animation, not true always-on display.
- Subject/Background auto-segmentation is not faked; Custom brush + Full
  screen are the real effect areas, and Depth uses your brushed subject.
- Sensors run only while a preview/lock screen is visible.
- No internet permission. Photos/videos are copied into private storage.

Build: `./build.sh` (compile, unit/Robolectric/Roborazzi tests, signed
release APK with v1+v2+v3 verification). Signing key in `~/.lumina-keys/`.
