#!/usr/bin/env python3
"""
Deterministic pure-Python generator for unified Velo Browser launcher icons:
- Adaptive icons: app/res/mipmap-anydpi-v26/ic_launcher{,_round}.xml + drawable vectors
- 5 legacy & distinct round PNG densities: mdpi(48), hdpi(72), xhdpi(96), xxhdpi(144), xxxhdpi(192)
Uses 4x supersampling for crisp anti-aliased edges with zero external dependencies.
"""
import math
import os
import struct
import zlib

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app", "res")

DENSITIES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}

# Chrome-blue badge + clean geometric white 'V' + subtle sky-blue right-wing highlight
BG_TOP = (0x14, 0x66, 0xE6)
BG_BOT = (0x08, 0x47, 0xB3)
FG_LEFT = (0xFF, 0xFF, 0xFF)
FG_RIGHT = (0xD8, 0xE8, 0xFF)


def point_in_poly(x, y, poly):
    inside = False
    n = len(poly)
    j = n - 1
    for i in range(n):
        xi, yi = poly[i]
        xj, yj = poly[j]
        if ((yi > y) != (yj > y)) and (x < (xj - xi) * (y - yi) / ((yj - yi) or 1e-9) + xi):
            inside = not inside
        j = i
    return inside


def inside_badge(nx, ny, is_round):
    # nx, ny in [0, 1]
    if is_round:
        dx = nx - 0.5
        dy = ny - 0.5
        return (dx * dx + dy * dy) <= (0.458 * 0.458)
    # Squircle / rounded square (margin 0.06, corner radius 0.22)
    m = 0.06
    r = 0.22
    if nx < m or nx > 1.0 - m or ny < m or ny > 1.0 - m:
        return False
    cx = min(max(nx, m + r), 1.0 - m - r)
    cy = min(max(ny, m + r), 1.0 - m - r)
    dx = nx - cx
    dy = ny - cy
    return (dx * dx + dy * dy) <= (r * r)


# Normalized 0..1 coordinates for crisp geometric 'V' mark
LEFT_WING = [(0.255, 0.295), (0.388, 0.295), (0.532, 0.725), (0.435, 0.725)]
RIGHT_WING = [(0.612, 0.295), (0.745, 0.295), (0.565, 0.725), (0.468, 0.725)]


def sample_pixel(nx, ny, is_round):
    if not inside_badge(nx, ny, is_round):
        return (0, 0, 0, 0)
    if point_in_poly(nx, ny, LEFT_WING):
        return (*FG_LEFT, 255)
    if point_in_poly(nx, ny, RIGHT_WING):
        return (*FG_RIGHT, 255)
    t = min(1.0, max(0.0, ny))
    r = int(BG_TOP[0] * (1.0 - t) + BG_BOT[0] * t)
    g = int(BG_TOP[1] * (1.0 - t) + BG_BOT[1] * t)
    b = int(BG_TOP[2] * (1.0 - t) + BG_BOT[2] * t)
    return (r, g, b, 255)


def encode_png(width, height, rgba_rows):
    raw = bytearray()
    for row in rgba_rows:
        raw.append(0)  # filter type 0
        raw.extend(row)

    def chunk(tag, data):
        return (
            struct.pack(">I", len(data))
            + tag
            + data
            + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)
        )

    ihdr = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    idat = zlib.compress(bytes(raw), 9)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) + chunk(b"IDAT", idat) + chunk(b"IEND", b"")


def render_icon(size, is_round):
    ss = 4
    offsets = [(i + 0.5) / ss for i in range(ss)]
    rows = []
    for y in range(size):
        row = bytearray(size * 4)
        for x in range(size):
            ar = ag = ab = aa = 0
            for oy in offsets:
                ny = (y + oy) / size
                for ox in offsets:
                    nx = (x + ox) / size
                    r, g, b, a = sample_pixel(nx, ny, is_round)
                    if a:
                        ar += r * a
                        ag += g * a
                        ab += b * a
                        aa += a
            idx = x * 4
            if aa == 0:
                row[idx : idx + 4] = b"\x00\x00\x00\x00"
            else:
                out_a = aa // (ss * ss)
                row[idx] = min(255, ar // aa)
                row[idx + 1] = min(255, ag // aa)
                row[idx + 2] = min(255, ab // aa)
                row[idx + 3] = min(255, out_a)
        rows.append(row)
    return encode_png(size, size, rows)


def write_text(path, content):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write(content)


def main():
    write_text(
        os.path.join(RES, "drawable", "ic_launcher_background.xml"),
        """<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path
        android:fillColor="#0B57D0"
        android:pathData="M0,0h108v108h-108z"/>
    <path
        android:fillColor="#1466E6"
        android:pathData="M0,0h108v54h-108z"/>
</vector>
""",
    )
    write_text(
        os.path.join(RES, "drawable", "ic_launcher_foreground.xml"),
        """<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path
        android:fillColor="#D8E8FF"
        android:pathData="M62.4,35.6h10.8L58.8,72.4h-8.4z"/>
    <path
        android:fillColor="#FFFFFF"
        android:pathData="M34.8,35.6h10.8l12.0,36.8h-8.4z"/>
</vector>
""",
    )
    adaptive_xml = """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background"/>
    <foreground android:drawable="@drawable/ic_launcher_foreground"/>
</adaptive-icon>
"""
    write_text(os.path.join(RES, "mipmap-anydpi-v26", "ic_launcher.xml"), adaptive_xml)
    write_text(os.path.join(RES, "mipmap-anydpi-v26", "ic_launcher_round.xml"), adaptive_xml)

    for density, sz in DENSITIES.items():
        d_dir = os.path.join(RES, f"mipmap-{density}")
        os.makedirs(d_dir, exist_ok=True)
        with open(os.path.join(d_dir, "ic_launcher.png"), "wb") as f:
            f.write(render_icon(sz, is_round=False))
        with open(os.path.join(d_dir, "ic_launcher_round.png"), "wb") as f:
            f.write(render_icon(sz, is_round=True))
    print("GENERATED_UNIFIED_VELO_ICONS: 5 densities x 2 shapes + adaptive v26")


if __name__ == "__main__":
    main()
