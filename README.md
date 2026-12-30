# Lumina — Liquid Glass Lock Clock

Original Android app (package `com.shahriar.lumina`) that brings the
OriginOS-style AOD-to-lock-screen liquid-glass clock effect to any phone.

- Black AOD-style intro (small condensed clock) springs into huge full-width
  translucent glass digits; the wallpaper inside the digits is blurred,
  brightened and offset (refraction), with a bright edge highlight.
- Own photo wallpaper (copied into private storage) or 6 built-in
  code-generated wallpapers; zoom/dim, pinch-crop, drag clock position.
- Editor with Cancel/Apply, Decoration dynamic effects (None, Water Drop,
  Waves, Liquid Glass), refraction slider, Full/Custom brush effect area
  (brush size, eraser, clear; mask persisted per wallpaper).
- Real tilt/shake: accelerometer + gyroscope drive wallpaper parallax,
  glass refraction, light sweep and effect amplitude with spring decay.
  Sensors run only while a preview/lock screen is visible.
- Trigger: foreground service + full-screen-intent notification on screen-on,
  boot restart, once per wake cycle. Swipe up / tap ring reveals the phone's
  own PIN/fingerprint lock — Lumina never replaces it, and the AOD phase is
  an intro animation, not true always-on display.
- No internet permission. Subject/Background auto-segmentation is not faked;
  Custom brush + Full screen are the real effect areas.

Build: `./build.sh` (compile, 26 unit/Robolectric/Roborazzi tests, signed
release APK with v1+v2+v3 verification). Signing key in `~/.lumina-keys/`.
