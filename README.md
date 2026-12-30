# Lumina — Liquid Glass Lock Clock

Original Android app (package `com.shahriar.lumina`) that brings the
OriginOS-style AOD-to-lock-screen liquid-glass clock and wallpaper effects to
any phone. All effects are original code; no copied assets or branding.

## Layout (v1.2.0) — the diagram

Bottom navigation, five tabs in serial order, everything auto-saves
instantly (no Cancel/Apply). Swipe in from **either** screen edge — or use
the system back gesture — to go back through the tabs you visited.
"Add / change photo" sits on the preview of **every** tab; changing the
photo never resets effects, stickers, pet, text or clock settings, and
cancelling the picker changes nothing.

1. **Home** — live hero preview (tap = full screen), Effect ON/OFF,
   "Preview — shake your device", setup summary chips that jump to tabs.
2. **Wallpaper** — sticky preview; ① Source (Photo / Flip Cards / Video /
   Built-in) ② Choose ③ Frame (zoom, dim, pinch crop, drag clock).
3. **Effects** — sticky preview; ① Combinations ② Effect picker
   (Wiggle, Glint, Glowing, Water Drop, Waves, Liquid Glass, None)
   ③ Selected effect's controls ④ Effect area (Full / Custom brush)
   ⑤ Depth.
4. **Decorate** — sticky preview; ① Filters ② Stickers ③ Pet companion
   ④ Your text.
5. **Clock** — ① Clock ② Glass ③ Animation ④ Permissions & how it works,
   plus Reset all.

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
