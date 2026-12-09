#!/usr/bin/env python3
"""Draws the plugin's original pixel-art icons from the character grids below (stdlib only).

Usage: python3 tools/icons/make_icons.py <out-dir> [--release]
Writes one 16x16 PNG per candidate plus preview.png: each candidate at 8x and at real size on RuneLite's dark
sidebar colour and on a light background. --release also writes the chosen icon into the plugin (panel_icon.png)
and the Plugin Hub listing icon (icon.png at the repo root). All artwork is drawn here by hand; no game sprites are used.
"""
import struct
import sys
import zlib
from pathlib import Path

PALETTE = {
    ".": None,
    "k": (24, 22, 20),       # outline
    "w": (236, 230, 212),    # bone
    "g": (176, 166, 146),    # bone shade
    "p": (226, 200, 146),    # parchment
    "q": (176, 144, 92),     # parchment shade
    "o": (255, 152, 31),     # orange accent (RuneLite brand orange)
    "d": (196, 104, 10),     # orange shade
    "b": (122, 78, 40),      # wood
    "s": (190, 194, 204),    # steel
    "S": (112, 118, 130),    # steel shade
    "r": (200, 40, 32),      # red
}

SKULL = [
    "..kkkkkk..",
    ".kwwwwwwk.",
    "kwwwwwwwwk",
    "kwkkwwkkwk",
    "kwkkwwkkwk",
    "kwwwkkwwwk",
    ".kgwwwwgk.",
    ".kwkwwkwk.",
    "..kkkkkk..",
]


def blank(fill="."):
    return [[fill] * 16 for _ in range(16)]


def paste(grid, sprite, top, left):
    for y, row in enumerate(sprite):
        for x, c in enumerate(row):
            if c != ".":
                grid[top + y][left + x] = c
    return grid


def outline(grid, inside, fill):
    """Fills cells where inside(x, y) holds with fill(x, y), and outlines them in 'k'."""
    for y in range(16):
        for x in range(16):
            if not inside(x, y):
                continue
            edge = any(not (0 <= x + dx < 16 and 0 <= y + dy < 16) or not inside(x + dx, y + dy)
                       for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            grid[y][x] = "k" if edge else fill(x, y)
    return grid


def scroll(height=16):
    """The chosen icon: a skull on a parchment scroll (a briefing). Taller versions only lengthen the paper."""
    g = [["."] * 16 for _ in range(height)]
    last = height - 1
    for y in range(height):
        for x in range(16):
            if y in (0, last):
                g[y][x] = "k" if 1 <= x <= 14 else "."
            elif y in (1, last - 1):
                g[y][x] = "k" if x in (0, 15) else ("q" if x in (1, 14) else "p")
            elif y in (2, last - 2):
                g[y][x] = "k"
            else:
                g[y][x] = "k" if x in (1, 14) else ("p" if 2 <= x <= 13 else ".")
    return paste(g, SKULL, 3 + (height - 16) // 2, 3)


def target():
    g = blank()
    for y in range(16):
        for x in range(16):
            d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
            ring = 6.6 <= d <= 7.6
            tick = (x in (7, 8) and (y <= 1 or y >= 14)) or (y in (7, 8) and (x <= 1 or x >= 14))
            if ring or tick:
                g[y][x] = "o"
    return paste(g, SKULL, 4, 3)


def clipboard():
    g = blank()
    for y in range(1, 16):
        for x in range(16):
            if y == 15 or x in (0, 15) or y == 1:
                g[y][x] = "k" if (y != 1 or 0 < x < 15) else "."
            elif y == 14 or x in (1, 14) or y == 2:
                g[y][x] = "b"
            else:
                g[y][x] = "p"
    for x in range(5, 11):
        g[0][x] = "k"
        g[1][x] = "S" if x in (5, 10) else "s"
        g[2][x] = "k"
    g[12] = [g[12][0], "b"] + ["q" if 3 <= x <= 12 else "p" for x in range(2, 14)] + ["b", g[12][15]]
    return paste(g, SKULL, 3, 3)


def pin():
    def inside(x, y):
        cx, cy = x + 0.5, y + 0.5
        head = ((cx - 8) ** 2 + (cy - 6.5) ** 2) ** 0.5 <= 6.6
        point = 9 <= cy <= 15.5 and abs(cx - 8) <= (15.6 - cy) * 0.75
        return head or point
    g = outline(blank(), inside, lambda x, y: "d" if y >= 10 else "o")
    return paste(g, SKULL, 2, 3)


ICONS = {"scroll": scroll(), "target": target(), "clipboard": clipboard(), "pin": pin()}

DARK = (40, 40, 40)      # RuneLite ColorScheme.DARK_GRAY_COLOR, the sidebar
LIGHT = (240, 240, 240)  # a light page, as on the Plugin Hub listing


def grid_pixels(grid):
    assert all(len(r) == 16 for r in grid), [len(r) for r in grid]
    return [[PALETTE[c] for c in r] for r in grid]


def write_png(path, width, height, rgba_rows):
    raw = b"".join(b"\x00" + bytes(v for px in row for v in px) for row in rgba_rows)

    def chunk(tag, data):
        c = struct.pack(">I", len(data)) + tag + data
        return c + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b"")
    Path(path).write_bytes(png)


def icon_rgba(pixels, scale=1):
    rows = [[(*c, 255) if c else (0, 0, 0, 0) for c in row for _ in range(scale)] for row in pixels]
    return [row for row in rows for _ in range(scale)]


def preview(icons, path):
    scale, pad = 8, 12
    cell = 16 * scale + pad
    width = pad + len(icons) * cell
    height = pad + 2 * (16 * scale + pad + 16 + pad)
    canvas = [[(0, 0, 0, 255)] * width for _ in range(height)]
    for band, bg in enumerate((DARK, LIGHT)):
        top = band * (height // 2)
        for y in range(top, top + height // 2):
            canvas[y] = [(*bg, 255)] * width
        for i, pixels in enumerate(icons.values()):
            x0 = pad + i * cell
            for y, row in enumerate(pixels):
                for x, c in enumerate(row):
                    if c is None:
                        continue
                    for dy in range(scale):
                        for dx in range(scale):
                            canvas[top + pad + y * scale + dy][x0 + x * scale + dx] = (*c, 255)
                    canvas[top + pad + 16 * scale + pad + y][x0 + x] = (*c, 255)
    write_png(path, width, height, canvas)


def main():
    out = Path(sys.argv[1] if len(sys.argv) > 1 else "build/icons")
    out.mkdir(parents=True, exist_ok=True)
    icons = {name: grid_pixels(grid) for name, grid in ICONS.items()}
    for name, pixels in icons.items():
        write_png(out / f"{name}.png", 16, 16, icon_rgba(pixels))
    preview(icons, out / "preview.png")
    print("wrote", ", ".join(icons), "and preview.png to", out)
    if "--release" in sys.argv:
        # The user picked "scroll". Sidebar button 16x16; Plugin Hub listing icon 48x72 (its maximum),
        # the same scroll drawn 24 pixels tall at 3x.
        root = Path(__file__).resolve().parents[2]
        write_png(root / "src/main/resources/com/slayercompanion/panel_icon.png", 16, 16, icon_rgba(icons["scroll"]))
        write_png(root / "icon.png", 48, 72, icon_rgba(grid_pixels(scroll(24)), 3))
        print("wrote panel_icon.png and icon.png")


if __name__ == "__main__":
    main()
