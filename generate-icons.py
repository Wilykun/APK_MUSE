#!/usr/bin/env python3
"""Generate launcher icons for Muse Multi (no binary assets in the repo).

Draws a bold blocky "M" in Muse green (#4ADE80) on a dark-green vertical
gradient (#064E3B at the top -> #022C22 at the bottom), at the 5 Android
launcher densities, as both:

  app/src/main/res/mipmap-<density>/ic_launcher.png        (square)
  app/src/main/res/mipmap-<density>/ic_launcher_round.png  (circular mask)

The repo stores NO png files on purpose (GitHub snapshot pushes reject
binary contents), so `build-manual.sh` runs this script first whenever the
icons are missing. Run it manually with:

    python3 generate-icons.py [res-dir]

`res-dir` defaults to `app/src/main/res` relative to this script.

Uses Pillow when available; otherwise falls back to a pure-stdlib renderer
(zlib + struct) with identical geometry, so the script works on any machine
with just Python 3.
"""

import math
import os
import struct
import sys
import zlib

TOP = (6, 78, 59)       # #064E3B
BOTTOM = (2, 44, 34)    # #022C22
GREEN = (74, 222, 128)  # #4ADE80

DENSITIES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}

# Blocky "M": left stem, diagonal down to centre, diagonal up, right stem.
# Points are relative (0..1); stroke width is 14% of the icon size.
M_POINTS = [(0.14, 0.86), (0.14, 0.14), (0.50, 0.56), (0.86, 0.14), (0.86, 0.86)]


def _lerp(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))


def _dist_to_segment(px, py, x1, y1, x2, y2):
    dx, dy = x2 - x1, y2 - y1
    length_sq = dx * dx + dy * dy
    if length_sq == 0:
        return math.hypot(px - x1, py - y1)
    t = max(0.0, min(1.0, ((px - x1) * dx + (py - y1) * dy) / length_sq))
    return math.hypot(px - (x1 + t * dx), py - (y1 + t * dy))


def _render_pixels(size, scale=1.0, round_icon=False):
    """Return a list of RGBA rows. Shared geometry for both renderers."""
    cx = cy = size / 2.0
    pts = [((x - 0.5) * scale + 0.5, (y - 0.5) * scale + 0.5) for x, y in M_POINTS]
    pts = [(x * size, y * size) for x, y in pts]
    half_w = 0.07 * size * scale
    rows = []
    for y in range(size):
        t = y / max(1, size - 1)
        bg = _lerp(TOP, BOTTOM, t)
        row = []
        for x in range(size):
            alpha = 255
            if round_icon:
                if math.hypot(x + 0.5 - cx, y + 0.5 - cy) > size / 2.0:
                    alpha = 0
            if alpha and min(
                _dist_to_segment(x + 0.5, y + 0.5, *pts[i], *pts[i + 1])
                for i in range(len(pts) - 1)
            ) <= half_w:
                row.append((*GREEN, 255))
            else:
                row.append((*bg, alpha))
        rows.append(row)
    return rows


def _write_png_stdlib(path, rows):
    size = len(rows)
    raw = b"".join(
        b"\x00" + b"".join(bytes(px) for px in row) for row in rows
    )

    def chunk(tag, data):
        c = struct.pack(">I", len(data)) + tag + data
        return c + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    png = (
        b"\x89PNG\r\n\x1a\n"
        + chunk(b"IHDR", struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0))
        + chunk(b"IDAT", zlib.compress(raw, 9))
        + chunk(b"IEND", b"")
    )
    with open(path, "wb") as f:
        f.write(png)


def _render_with_pil(size, round_icon, scale=1.0):
    from PIL import Image, ImageDraw

    img = Image.new("RGBA", (size, size))
    draw = ImageDraw.Draw(img)
    for y in range(size):
        draw.line([(0, y), (size, y)], fill=(*_lerp(TOP, BOTTOM, y / max(1, size - 1)), 255))
    pts = [((x - 0.5) * scale + 0.5, (y - 0.5) * scale + 0.5) for x, y in M_POINTS]
    pts = [(x * size, y * size) for x, y in pts]
    draw.line(pts, fill=(*GREEN, 255), width=max(2, int(round(0.14 * size * scale))), joint="curve")
    if round_icon:
        mask = Image.new("L", (size, size), 0)
        ImageDraw.Draw(mask).ellipse([0, 0, size - 1, size - 1], fill=255)
        img.putalpha(mask)
    return img


def generate(res_dir):
    try:
        from PIL import Image  # noqa: F401  (checked only for availability)

        use_pil = True
    except ImportError:
        use_pil = False
    print("generate-icons: using %s renderer" % ("Pillow" if use_pil else "pure-stdlib"))
    for density, size in DENSITIES.items():
        d = os.path.join(res_dir, "mipmap-" + density)
        os.makedirs(d, exist_ok=True)
        for name, is_round, scale in (
            ("ic_launcher.png", False, 1.0),
            ("ic_launcher_round.png", True, 1.12),
        ):
            path = os.path.join(d, name)
            if use_pil:
                _render_with_pil(size, is_round, scale).save(path, "PNG")
            else:
                _write_png_stdlib(path, _render_pixels(size, scale, is_round))
            print("  wrote %s (%dx%d)" % (path, size, size))


if __name__ == "__main__":
    root = os.path.dirname(os.path.abspath(__file__))
    res = sys.argv[1] if len(sys.argv) > 1 else os.path.join(root, "app", "src", "main", "res")
    generate(res)
    print("generate-icons: done")
