#!/usr/bin/env python3
"""Lumina icon pipeline: drop Shahriar's chosen logo art into the app.

Usage: python3 tools/make-icons.py <chosen-image.(webp|png|jpg)>

Generates, from the one chosen square-ish artwork:
- ~/workspace/your_files/Lumina-logo.png          1024x1024 (show/share)
- ~/workspace/your_files/Lumina-logo-transparent.png  mark on transparency
- res/drawable-nodpi/lumina_logo.png             512 (in-app / splash)
- res/drawable-*/ic_launcher_foreground.png      adaptive foreground
  (art scaled into the adaptive safe zone on transparency)
- res/drawable-*/ic_launcher_background.png      deep aurora gradient
- res/drawable-*/ic_launcher_monochrome.png      white silhouette
- res/mipmap-*/ic_launcher.png + ic_launcher_round.png  legacy icons
And rewrites mipmap-anydpi-v26 adaptive-icon XML to use them.
"""
import pathlib
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = pathlib.Path(__file__).resolve().parent.parent
RES = ROOT / "app/src/main/res"
YOUR_FILES = pathlib.Path.home() / "workspace/your_files"


def centre_crop_square(im: Image.Image) -> Image.Image:
    w, h = im.size
    side = min(w, h)
    return im.crop(((w - side) // 2, (h - side) // 2,
                    (w + side) // 2, (h + side) // 2))


def aurora_background(size: int) -> Image.Image:
    y, x = np.mgrid[0:size, 0:size].astype(np.float32) / size
    top = np.array([13, 16, 48], np.float32)
    mid = np.array([5, 6, 15], np.float32)
    bot = np.array([4, 20, 31], np.float32)
    t = (x * 0.35 + y * 0.65)[..., None]
    base = np.where(t < 0.5, top + (mid - top) * (t * 2),
                    mid + (bot - mid) * ((t - 0.5) * 2))
    for cx, cy, r, colour, strength in [
            (0.15, 0.05, 0.75, (109, 93, 246), 0.40),
            (0.95, 0.85, 0.70, (34, 211, 238), 0.26),
            (0.85, 0.10, 0.45, (244, 114, 182), 0.16)]:
        d2 = (x - cx) ** 2 + (y - cy) ** 2
        glow = np.exp(-d2 / (2 * (r / 2) ** 2))[..., None] * strength
        base = base * (1 - glow) + np.array(colour, np.float32) * glow
    return Image.fromarray(np.clip(base, 0, 255).astype(np.uint8), "RGB")


def save(im: Image.Image, path: pathlib.Path) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    im.save(path)
    print("wrote", path.relative_to(ROOT) if str(path).startswith(str(ROOT)) else path)


def main() -> int:
    if len(sys.argv) != 2:
        print(__doc__)
        return 2
    src = centre_crop_square(Image.open(sys.argv[1]).convert("RGBA"))
    # Trim near-black margins so the mark fills the icon safe zone.
    lum = np.asarray(src.convert("RGB")).max(axis=2)
    ys, xs = np.where(lum > 20)
    if len(xs):
        pad = int(0.035 * src.width)
        box = (max(0, xs.min() - pad), max(0, ys.min() - pad),
               min(src.width, xs.max() + pad), min(src.height, ys.max() + pad))
        side = max(box[2] - box[0], box[3] - box[1])
        cx, cy = (box[0] + box[2]) // 2, (box[1] + box[3]) // 2
        src = src.crop((cx - side // 2, cy - side // 2,
                        cx - side // 2 + side, cy - side // 2 + side))

    logo = src.resize((1024, 1024), Image.LANCZOS)
    save(logo.convert("RGB"), YOUR_FILES / "Lumina-logo.png")

    # Transparent version: keep bright mark, fade dark background to alpha.
    arr = np.asarray(logo).astype(np.float32)
    lum = arr[..., :3].max(axis=2)
    alpha = np.clip((lum - 10) / 42.0, 0, 1) ** 0.75 * 255
    transparent = logo.copy()
    transparent.putalpha(Image.fromarray(alpha.astype(np.uint8), "L"))
    save(transparent, YOUR_FILES / "Lumina-logo-transparent.png")
    save(transparent.resize((512, 512), Image.LANCZOS), RES / "drawable-nodpi/lumina_logo.png")

    densities = {"mdpi": 108, "hdpi": 162, "xhdpi": 216,
                 "xxhdpi": 324, "xxxhdpi": 432}
    legacy = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
    for name, size in densities.items():
        # Foreground: full art inside adaptive safe zone (~72% of canvas).
        fg = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        # Mark fills the adaptive safe zone; black art background cut away.
        inner = int(size * 0.80)
        art = transparent.resize((inner, inner), Image.LANCZOS)
        fg.alpha_composite(art, ((size - inner) // 2, (size - inner) // 2))
        save(fg, RES / f"drawable-{name}/ic_launcher_foreground.png")
        save(aurora_background(size), RES / f"drawable-{name}/ic_launcher_background.png")
        # Monochrome: white silhouette of the bright mark.
        mono_src = transparent.resize((inner, inner), Image.LANCZOS)
        mono = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        white = Image.new("RGBA", (inner, inner), (255, 255, 255, 255))
        white.putalpha(mono_src.split()[3])
        mono.alpha_composite(white, ((size - inner) // 2, (size - inner) // 2))
        save(mono, RES / f"drawable-{name}/ic_launcher_monochrome.png")
    for name, size in legacy.items():
        icon = src.resize((size, size), Image.LANCZOS).convert("RGB")
        save(icon, RES / f"mipmap-{name}/ic_launcher.png")
        round_icon = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        mask = Image.new("L", (size * 4, size * 4), 0)
        ImageDraw.Draw(mask).ellipse([0, 0, size * 4 - 1, size * 4 - 1], fill=255)
        round_icon.paste(src.resize((size, size), Image.LANCZOS), (0, 0),
                         mask.resize((size, size), Image.LANCZOS))
        save(round_icon, RES / f"mipmap-{name}/ic_launcher_round.png")

    xml = ('<?xml version="1.0" encoding="utf-8"?>\n'
           '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
           '    <background android:drawable="@drawable/ic_launcher_background" />\n'
           '    <foreground android:drawable="@drawable/ic_launcher_foreground" />\n'
           '    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />\n'
           '</adaptive-icon>\n')
    for name in ("ic_launcher.xml", "ic_launcher_round.xml"):
        save_path = RES / "mipmap-anydpi-v26" / name
        save_path.write_text(xml)
        print("wrote", save_path.relative_to(ROOT))
    # Remove the old vector placeholders so densities win cleanly.
    for old in ("ic_launcher_foreground.xml", "ic_launcher_background.xml"):
        p = RES / "drawable" / old
        if p.exists():
            p.unlink()
            print("removed old", old)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
