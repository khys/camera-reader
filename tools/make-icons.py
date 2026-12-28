#!/usr/bin/env python3
"""スキャン launcher and widget icons.

Launcher glyph: QR finder squares with a few data squares, dark ink
plus a teal accent on a pale ground. All ink stays inside the
adaptive-icon safe circle (radius 33 of the 108 canvas, centre
54,54); the script measures the farthest inked pixel and fails if
it leaves the safe radius. Also generates the white widget glyphs
(QR / barcode / camera / video) and a masked preview.
Run: python3 tools/make-icons.py
"""
import math
import os
import sys

from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
RES = os.path.join(ROOT, "app/src/main/res")
BG = (0xE7, 0xF2, 0xF2, 255)
INK = (0x23, 0x2F, 0x3E, 255)
ACCENT = (0x14, 0x7D, 0x82, 255)
WHITE = (0xF5, 0xF7, 0xFA, 255)
SS = 8


def finder(d, cx, cy, r, s, ink):
    """QR finder square: ring plus filled centre, 108-canvas coords."""
    d.rounded_rectangle([(cx - r) * s, (cy - r) * s,
                         (cx + r) * s, (cy + r) * s],
                        radius=3.5 * s, outline=ink, width=max(1, round(4.6 * s)))
    d.rounded_rectangle([(cx - r * 0.42) * s, (cy - r * 0.42) * s,
                         (cx + r * 0.42) * s, (cy + r * 0.42) * s],
                        radius=2 * s, fill=ink)


def draw_qr_glyph(size, ink, accent):
    """QR glyph on transparent ground, 108 canvas coords."""
    img = Image.new("RGBA", (size * SS, size * SS), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    s = size * SS / 108.0
    finder(d, 40, 40, 11, s, ink)
    finder(d, 68, 40, 11, s, ink)
    finder(d, 40, 68, 11, s, ink)
    # Data squares bottom-right, one in accent.
    for (x, y, c) in [(60, 60, ink), (72, 60, accent), (60, 72, accent),
                      (72, 72, ink), (66, 66, ink)]:
        d.rounded_rectangle([(x - 4) * s, (y - 4) * s,
                             (x + 4) * s, (y + 4) * s],
                            radius=1.6 * s, fill=c)
    # Scale about the centre so ink stays in the safe circle.
    inner = img.resize((round(size * SS * 0.94),) * 2, Image.LANCZOS)
    out = Image.new("RGBA", (size * SS, size * SS), (0, 0, 0, 0))
    off = (size * SS - inner.width) // 2
    out.alpha_composite(inner, (off, off))
    return out.resize((size, size), Image.LANCZOS)


def draw_barcode_glyph(size, ink, accent):
    """Barcode bars on transparent ground, 108 canvas coords."""
    img = Image.new("RGBA", (size * SS, size * SS), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    s = size * SS / 108.0
    bars = [(30, 5, ink), (39, 2.6, ink), (45, 6, accent), (55, 2.6, ink),
            (61, 4, ink), (69, 2.6, ink), (75, 5, ink)]
    for (x, w, c) in bars:
        d.rectangle([x * s, 32 * s, (x + w) * s, 76 * s], fill=c)
    return img.resize((size, size), Image.LANCZOS)


def draw_camera_glyph(size, ink, accent):
    """Camera body with lens, 108 canvas coords."""
    img = Image.new("RGBA", (size * SS, size * SS), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    s = size * SS / 108.0
    # Top bump.
    d.rounded_rectangle([42 * s, 30 * s, 66 * s, 42 * s],
                        radius=4 * s, fill=ink)
    # Body outline.
    d.rounded_rectangle([26 * s, 38 * s, 82 * s, 78 * s],
                        radius=8 * s, outline=ink,
                        width=max(1, round(6 * s)))
    # Lens ring and centre.
    d.ellipse([42 * s, 46 * s, 66 * s, 70 * s], outline=ink,
              width=max(1, round(5.5 * s)))
    d.ellipse([49.5 * s, 53.5 * s, 58.5 * s, 62.5 * s], fill=accent)
    # Shutter dot.
    d.ellipse([70 * s, 44 * s, 76 * s, 50 * s], fill=accent)
    return img.resize((size, size), Image.LANCZOS)


def draw_video_glyph(size, ink, accent):
    """Camcorder body with a play triangle, 108 canvas coords."""
    img = Image.new("RGBA", (size * SS, size * SS), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    s = size * SS / 108.0
    # Body outline.
    d.rounded_rectangle([24 * s, 38 * s, 70 * s, 74 * s],
                        radius=8 * s, outline=ink,
                        width=max(1, round(6 * s)))
    # Viewfinder wedge on the right.
    d.polygon([(72 * s, 48 * s), (86 * s, 40 * s), (86 * s, 72 * s),
               (72 * s, 64 * s)], fill=ink)
    # Play triangle.
    d.polygon([(42 * s, 48 * s), (42 * s, 64 * s), (56 * s, 56 * s)],
              fill=accent)
    return img.resize((size, size), Image.LANCZOS)


def farthest_ink(img):
    """Farthest inked pixel from centre, in 108-canvas units."""
    alpha = img.split()[3]
    w, h = img.size
    px = alpha.load()
    farthest = 0.0
    for y in range(h):
        for x in range(w):
            if px[x, y] > 16:
                dx = (x + 0.5) / w * 108 - 54
                dy = (y + 0.5) / h * 108 - 54
                farthest = max(farthest, math.hypot(dx, dy))
    return farthest


def save(img, *parts):
    path = os.path.join(RES, *parts)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)
    print("wrote", os.path.relpath(path, ROOT))


def main():
    fg = draw_qr_glyph(432, INK, ACCENT)
    far = farthest_ink(fg)
    print("farthest ink radius: %.1f (safe <= 33)" % far)
    if far > 33:
        print("ERROR: glyph leaves the adaptive-icon safe circle",
              file=sys.stderr)
        sys.exit(1)
    densities = [("mdpi", 48), ("hdpi", 72), ("xhdpi", 96),
                 ("xxhdpi", 144), ("xxxhdpi", 192)]
    for name, px in densities:
        # Adaptive foreground is 108dp; legacy icon is 48dp.
        save(draw_qr_glyph(px * 108 // 48, INK, ACCENT),
             "drawable-" + name, "ic_launcher_foreground.png")
        legacy = Image.new("RGBA", (px, px), BG)
        glyph = draw_qr_glyph(px, INK, ACCENT)
        legacy.alpha_composite(glyph)
        save(legacy, "mipmap-" + name, "ic_launcher.png")
        # Round legacy: circular mask over the same art.
        mask = Image.new("L", (px * SS, px * SS), 0)
        ImageDraw.Draw(mask).ellipse([0, 0, px * SS, px * SS], fill=255)
        mask = mask.resize((px, px), Image.LANCZOS)
        round_icon = Image.new("RGBA", (px, px), (0, 0, 0, 0))
        round_icon.paste(legacy, (0, 0), mask)
        save(round_icon, "mipmap-" + name, "ic_launcher_round.png")
        # Widget glyphs (34dp slot; render at density scale).
        save(draw_qr_glyph(px * 34 // 48, WHITE, (0x4C, 0xC3, 0xC7, 255)),
             "drawable-" + name, "ic_widget_qr.png")
        save(draw_barcode_glyph(px * 34 // 48, WHITE, (0x4C, 0xC3, 0xC7, 255)),
             "drawable-" + name, "ic_widget_barcode.png")
        save(draw_camera_glyph(px * 34 // 48, WHITE, (0x4C, 0xC3, 0xC7, 255)),
             "drawable-" + name, "ic_widget_camera.png")
        save(draw_video_glyph(px * 34 // 48, WHITE, (0x4C, 0xC3, 0xC7, 255)),
             "drawable-" + name, "ic_widget_video.png")

    # Masked preview: circle / squircle / rounded-square crops.
    preview = Image.new("RGBA", (432 * 3 + 40, 432), (0xF7, 0xF8, 0xFA, 255))
    base = Image.new("RGBA", (432, 432), BG)
    base.alpha_composite(fg)
    for i, kind in enumerate(["circle", "squircle", "rounded"]):
        mask = Image.new("L", (432 * SS, 432 * SS), 0)
        md = ImageDraw.Draw(mask)
        if kind == "circle":
            md.ellipse([0, 0, 432 * SS, 432 * SS], fill=255)
        elif kind == "squircle":
            md.rounded_rectangle([0, 0, 432 * SS, 432 * SS],
                                 radius=432 * SS * 0.32, fill=255)
        else:
            md.rounded_rectangle([0, 0, 432 * SS, 432 * SS],
                                 radius=432 * SS * 0.18, fill=255)
        mask = mask.resize((432, 432), Image.LANCZOS)
        tile = Image.new("RGBA", (432, 432), (0, 0, 0, 0))
        tile.paste(base, (0, 0), mask)
        preview.alpha_composite(tile, (i * (432 + 20), 0))
    out = os.path.join(ROOT, "preview", "icon-mask-preview.png")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    preview.save(out)
    print("wrote", os.path.relpath(out, ROOT))


if __name__ == "__main__":
    main()
