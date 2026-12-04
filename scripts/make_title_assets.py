"""Generates the mod's title logo, which replaces the MINECRAFT title on the title screen, and its 1:1 cover.

Writes:
    versions/26.1/src/main/resources/assets/minecraft/textures/gui/title/minecraft.png   the title (1024x256)
    versions/26.1/src/main/resources/assets/minecraft/textures/gui/title/minceraft.png   the 1-in-10000 easter-egg
                                                                                         title, the same picture
    versions/26.1/src/main/resources/assets/minecraft/textures/gui/title/edition.png     the strip under the title
                                                                                         (512x64)
    src/main/resources/assets/hunterwildcard/icon.png   the mod icon shown in mod lists (256x256)
    brand/logo.png                                      title and strip put together, for the README (2048 wide)
    versions/26.1/src/main/resources/assets/hunterwildcard/textures/gui/intro/title_letters.png
    versions/26.1/src/main/resources/assets/hunterwildcard/textures/gui/intro/title_card.png
                                                        the letters alone and the card alone (1024x256 each), for
                                                        the tutorial's cold open, which lands the card first and the
                                                        letters behind it; drawn over each other they are the title
    brand/cover.png                                     the 1:1 cover for Modrinth (1024x1024)
    versions/26.1/src/main/resources/assets/hunterwildcard/textures/gui/console/logo.png
                                                        the title in the top left corner of the console and of
                                                        the tutorial, 90x23 units (360x92), painted again on a
                                                        smaller block grid rather than scaled down, which would
                                                        lose the joints and outlines

The look follows the vanilla title, which is drawn as if looking up at big stone letters from below their middle:
the letters' sides close in towards a vanishing point below the title, so every letter shows its underside and the
sides that face the middle, and the camera tilted up makes the letter faces narrower at the top than at the bottom.
The WILDCARD card, like vanilla's JAVA EDITION strip, is not tilted.

The vanilla LogoRenderer draws minecraft.png as 256x44 GUI units out of a 256x64 UV space and edition.png as
128x14 units out of 128x16, centred, the strip 7 units over the bottom of the title. The textures are 4 texels per
unit, like vanilla's. The title is drawn on one canvas of 256x51 units and cut into the two textures; the part of
the title the strip covers is left empty in minecraft.png, so no pixel is drawn twice while the title fades in.
The tutorial's two layers keep the whole canvas (padded to 256x64 units) in the mod's own namespace, so a resource
pack that replaces the vanilla title does not change them.

MAN has the runners' blue sides and HUNT the hunters' red ones; WILDCARD sits on a lime card like the in-game
wildcard reveal. Colours come from the console palette (client/console/Ui.java). The letters are drawn here from
bitmaps, so the pictures carry no third-party rights.

Usage:
    python -I scripts/make_title_assets.py [output root, default: the repository]

Needs numpy and Pillow.
"""
import os
import sys

import numpy as np
from PIL import Image

U = 4  # texels per GUI unit; the pictures are laid out on this grid before the letters are tilted
CANVAS_W, CANVAS_H = 256 * U, 51 * U
LOGO_H = 44 * U  # rows of minecraft.png that are drawn
STRIP_X, STRIP_Y, STRIP_W, STRIP_H = 64 * U, 37 * U, 128 * U, 14 * U
CONSOLE_LOGO_W, CONSOLE_LOGO_H = 90 * U, 23 * U  # ConsoleScreen.LOGO_W and LOGO_H
# The title's perspective (see extrude and keystone): the vanishing point of the sides below the title, how big the
# back of the letters and of the card is against the face, and the vanishing point of the tilt far above it. At the
# outer letters the faces lean about 15 degrees and the sides close in about 30 degrees, near the vanilla title.
TITLE_VP_Y = 200 * U
TITLE_BACK, TITLE_CARD_BACK = 0.953, 0.9837
TITLE_TILT_Y = -385 * U

INK = np.array((10, 10, 16))
PANEL = np.array((21, 21, 28))
PAPER = np.array((237, 235, 228))
DIM = np.array((78, 76, 87))
LIME = np.array((212, 255, 42))
HUNT = np.array((255, 64, 87))
RUN = np.array((59, 184, 255))

# Sides of the big letters: (near side, underside, far end).
SIDES_MAN = (RUN * 0.60, RUN * 0.45, RUN * 0.34)
SIDES_HUNT = (HUNT * 0.60, HUNT * 0.46, HUNT * 0.36)
SIDES_CARD = (LIME * 0.55, LIME * 0.42, LIME * 0.32)

# Big letters: stems 3 cells wide, bars 2 cells high.
BIG = {
    "M": """
###.....###
####...####
#####.#####
###.###.###
###..#..###
###.....###
###.....###
###.....###
###.....###""",
    "A": """
.#######.
#########
###...###
###...###
#########
#########
###...###
###...###
###...###""",
    "N": """
###...###
####..###
#####.###
###.#####
###..####
###...###
###...###
###...###
###...###""",
    "H": """
###...###
###...###
###...###
###...###
#########
#########
###...###
###...###
###...###""",
    "U": """
###...###
###...###
###...###
###...###
###...###
###...###
###...###
#########
.#######.""",
    "T": """
#########
#########
...###...
...###...
...###...
...###...
...###...
...###...
...###...""",
}

SMALL = {
    "W": """
##....##
##....##
##.##.##
##.##.##
########
###..###
##....##""",
    "I": """
######
..##..
..##..
..##..
..##..
..##..
######""",
    "L": """
##....
##....
##....
##....
##....
######
######""",
    "D": """
#####..
######.
##..###
##...##
##..###
######.
#####..""",
    "C": """
.######
#######
###....
##.....
###....
#######
.######""",
    "A": """
..###..
.#####.
###.###
##...##
#######
#######
##...##""",
    "R": """
######.
#######
##...##
######.
#####..
##.###.
##..###""",
}

PIP = """
..#..
.###.
#####
.###.
..#.."""


def bitmap(rows):
    lines = rows.strip("\n").split("\n")
    width = max(len(line) for line in lines)
    return np.array([[c == "#" for c in line.ljust(width, ".")] for line in lines])


def scale(cells, cell):
    return np.kron(cells, np.ones((cell, cell), dtype=bool)).astype(bool)


def snap(v):
    return int(v) // U * U


def shifted(mask, dx, dy):
    """mask moved by (dx, dy) pixels on a same-sized canvas, with what falls off dropped."""
    h, w = mask.shape
    out = np.zeros_like(mask)
    out[max(0, dy):h + min(0, dy), max(0, dx):w + min(0, dx)] = \
        mask[max(0, -dy):h - max(0, dy), max(0, -dx):w - max(0, dx)]
    return out


def dilate(mask, r):
    out = mask.copy()
    for dy in range(-r, r + 1):
        for dx in range(-r, r + 1):
            if dx * dx + dy * dy <= r * r + r:
                out |= shifted(mask, dx, dy)
    return out


def blocky_noise(shape, block, rng, amount):
    h, w = shape
    n = rng.uniform(-amount, amount, ((h + block - 1) // block, (w + block - 1) // block))
    return np.kron(n, np.ones((block, block)))[:h, :w]


def paint(canvas, mask, color):
    canvas[mask, :3] = color[mask] if np.ndim(color) == 3 else color
    canvas[mask, 3] = 255


def stamp(shape, glyph, x, y):
    out = np.zeros(shape, dtype=bool)
    out[y:y + glyph.shape[0], x:x + glyph.shape[1]] = glyph
    return out


def word(glyphs, text, cell):
    """Masks of the letters of text and their x offsets, one cell apart; also the total width and the height."""
    masks = [scale(bitmap(glyphs[c]), cell) for c in text]
    xs, x = [], 0
    for m in masks:
        xs.append(x)
        x += m.shape[1] + cell
    return masks, xs, x - cell, masks[0].shape[0]


def extrude(face, vp, back, near, low, far):
    """Block sides of `face` in one-point perspective, the face nearest the viewer.

    The back of the letters is the face shrunk by `back` (below 1) towards the vanishing point vp (x, y in pixels),
    as in the vanilla title: with the point well below the middle, the letters stand out of the screen, every
    letter shows its underside, letters left of the middle their right side and letters right of it their left
    side, more so the further out they are.
    Returns the coverage and the colours of the sides; the face itself is not included.
    """
    h, w = face.shape
    yy, xx = np.mgrid[0:h, 0:w]
    vx, vy = vp
    open_below = face & ~shifted(face, 0, -1)
    open_left = face & ~shifted(face, 1, 0)
    open_right = face & ~shifted(face, -1, 0)
    steps = int(np.ceil((1 - back) * max(abs(vy), abs(h - vy), abs(vx), abs(w - vx)))) + 1
    color = np.zeros((h, w, 3))
    cover = np.zeros((h, w), dtype=bool)
    for k in range(steps, 0, -1):  # far to near, the nearer layer wins
        s = 1 - (1 - back) * k / steps
        sx = np.clip(np.round(vx + (xx - vx) / s).astype(int), 0, w - 1)
        sy = np.clip(np.round(vy + (yy - vy) / s).astype(int), 0, h - 1)
        layer = face[sy, sx]
        t = k / steps
        is_side = (open_right[sy, sx] & (sx < vx)) | (open_left[sy, sx] & (sx > vx))
        color[layer] = low * (1 - t) + far * t
        color[layer & is_side & ~open_below[sy, sx]] = near * (1 - t) + far * t
        cover |= layer
    return cover & ~face, color


def keystone(cx, vy, y0):
    """A warp that scales each row of a layer about x = cx by (y - vy) / (y0 - vy): with vy far above, upright edges
    lean in towards it, as when the camera is tilted up at the letters. Row y0 keeps its width."""
    def warp(layer):
        h, w = layer.shape[:2]
        yy, xx = np.mgrid[0:h, 0:w]
        k = (yy - vy) / (y0 - vy)
        sx = np.floor(cx + (xx + 0.5 - cx) / k).astype(int)
        inside = (sx >= 0) & (sx < w)
        out = np.zeros_like(layer)
        out[inside] = layer[yy[inside], sx[inside]]
        return out
    return warp


def outlined(canvas, layer, outline, warp=None):
    """Draws a layer over the canvas, warped first if a warp is given, with an ink outline round what it covers."""
    if warp:
        layer = warp(layer)
    cover = layer[..., 3] > 0
    paint(canvas, dilate(cover, outline) & ~cover, INK)
    canvas[cover] = layer[cover]


def seams(face, origin, cell, joint, rng, share):
    """Dark joints along some of the cell edges inside the letters, each with a lit edge under or beside it, so the
    letters read as laid from blocks."""
    h, w = face.shape
    ox, oy = origin
    dark = np.zeros_like(face)
    lit = np.zeros_like(face)
    for gy in range(oy, h, cell):
        for gx in range(ox, w, cell):
            # the joint on top of cell (gx, gy) and the one on its left
            if rng.random() < share:
                run = slice(gx, min(gx + cell, w))
                if face[gy - 1, run].all() and face[gy, run].all():
                    dark[gy - joint:gy, run] = True
                    lit[gy:gy + joint, run] = True
            if rng.random() < share:
                run = slice(gy, min(gy + cell, h))
                if face[run, gx - 1].all() and face[run, gx].all():
                    dark[run, gx - joint:gx] = True
                    lit[run, gx:gx + joint] = True
    return dark & face, lit & face & ~dark


def block_letters(canvas, parts, origin, cell, vp, back, outline, rng, grain=U, warp=None):
    """Paints letters as stone blocks: perspective sides and faces, tilted by warp if given, then the outline.

    parts: (mask, sides) pairs on the canvas; origin: the top left of the cell grid, for the joints; grain: the
    size in pixels of the stone's speckles and the least depth of the lit and shaded edges.
    """
    shape = canvas.shape[:2]
    face = np.logical_or.reduce([m for m, _ in parts])
    sides = np.zeros(shape, dtype=bool)
    side_color = np.zeros(shape + (3,))
    for part, colors in parts:
        cov, col = extrude(part, vp, back, *colors)
        cov &= ~face
        side_color[cov] = col[cov]
        sides |= cov
    layer = np.zeros_like(canvas)
    paint(layer, sides, side_color)

    bevel = max(grain, cell // 3)
    shade = 1.0 + blocky_noise(shape, cell, rng, 0.02) + blocky_noise(shape, grain, rng, 0.012)
    shade = np.where(face & ~shifted(face, 0, bevel), shade + 0.04, shade)
    shade = np.where(face & ~shifted(face, 0, -bevel), shade - 0.09, shade)
    dark, lit = seams(face, origin, cell, max(2, cell // 6), rng, 0.12)
    shade = np.where(dark, shade - 0.22, shade)
    shade = np.where(lit, shade + 0.04, shade)
    paint(layer, face, np.clip(PAPER[None, None, :] * shade[..., None], 0, 255))
    outlined(canvas, layer, outline, warp)


def lime_card(canvas, centre_x, top, cell, pad, vp, back, outline, rng, grain=U):
    """Paints WILDCARD in ink on a lime card."""
    shape = canvas.shape[:2]
    masks, xs, width, height = word(SMALL, "WILDCARD", cell)
    pad_x, pad_y = pad
    card_w, card_h = width + 2 * pad_x, height + 2 * pad_y
    left = snap(centre_x - card_w / 2)
    card = stamp(shape, np.ones((card_h, card_w), dtype=bool), left, top)
    text = np.logical_or.reduce([stamp(shape, m, left + pad_x + x, top + pad_y) for m, x in zip(masks, xs)])
    sides, side_color = extrude(card, vp, back, *SIDES_CARD)
    layer = np.zeros_like(canvas)
    paint(layer, sides, side_color)
    paint(layer, card, np.clip(LIME[None, None, :] * (1 + blocky_noise(shape, grain, rng, 0.02))[..., None], 0, 255))
    paint(layer, text, INK)
    outlined(canvas, layer, outline)


def manhunt_parts(shape, lines, cell):
    """MAN and HUNT as (mask, sides) parts; lines: one (text, left, top) per line of text."""
    man = np.zeros(shape, dtype=bool)
    hunt = np.zeros(shape, dtype=bool)
    seen = 0
    for text, left, top in lines:
        masks, xs, _, _ = word(BIG, text, cell)
        for m, x in zip(masks, xs):
            (man if seen < 3 else hunt)[...] |= stamp(shape, m, left + x, top)
            seen += 1
    return [(man, SIDES_MAN), (hunt, SIDES_HUNT)]


def render_title(rng):
    """The title, and its letters and its card as separate layers (the card painted on its own with the same random
    numbers, so the card layer over the letters layer is the title, pixel for pixel)."""
    canvas = np.zeros((CANVAS_H, CANVAS_W, 4), dtype=np.uint8)
    cell = 3 * U  # letters 9 cells tall: 27 units
    width = word(BIG, "MANHUNT", cell)[2]
    left, top = snap((CANVAS_W - width) / 2), 2 * U
    vp = (CANVAS_W / 2, TITLE_VP_Y)
    parts = manhunt_parts(canvas.shape[:2], [("MANHUNT", left, top)], cell)
    tilt = keystone(CANVAS_W / 2, TITLE_TILT_Y, top + 9 * cell)
    block_letters(canvas, parts, (left, top), cell, vp, TITLE_BACK, 6, rng, warp=tilt)
    # Card text: 7 cells of 1.5 units. The card ends 4 units above the strip's bottom, leaving room for its underside
    # and its outline, which the strip would otherwise cut off.
    card_h = 7 * 6 + 2 * 3 * U
    letters = canvas.copy()
    card = np.zeros_like(canvas)
    card_rng = np.random.Generator(type(rng.bit_generator)())
    card_rng.bit_generator.state = rng.bit_generator.state
    for target, r in ((canvas, rng), (card, card_rng)):
        lime_card(target, CANVAS_W / 2, CANVAS_H - 4 * U - card_h, 6, (4 * U, 3 * U), vp, TITLE_CARD_BACK, 6, r)
    return canvas, letters, card


def card_face(size, inset, radius, line):
    """The rounded card face and its frame, on the pixel grid."""
    yy, xx = np.mgrid[0:size, 0:size]
    lo, hi = inset + radius, size - 1 - inset - radius
    dist = np.hypot(xx - np.clip(xx, lo, hi), yy - np.clip(yy, lo, hi))
    inside = (dist <= radius) & (xx >= inset) & (xx < size - inset) & (yy >= inset) & (yy < size - inset)
    blocks = inside.reshape(size // U, U, size // U, U).mean(axis=(1, 3)) >= 0.5
    inside = scale(blocks, U)
    core = shifted(inside, line, 0) & shifted(inside, -line, 0) & shifted(inside, 0, line) & shifted(inside, 0, -line)
    return inside, inside & ~core


def render_cover(rng, size=1024):
    """The 1:1 cover: MAN over HUNT over the WILDCARD card, on an ink card face with playing-card indices."""
    canvas = np.zeros((size, size, 4), dtype=np.uint8)
    canvas[...] = (*INK, 255)
    shape = (size, size)

    # The frame stays well inside the rounded corners Modrinth puts on icons.
    inset = 14 * U
    face, frame = card_face(size, inset, 32 * U, 2 * U)
    paint(canvas, face, PANEL)
    paint(canvas, frame, DIM)

    # Corner indices: W over a pip at the top left, and the same turned round at the bottom right.
    index = np.zeros((size, size, 4), dtype=np.uint8)
    letter = scale(bitmap(SMALL["W"]), 2 * U)
    pip = scale(bitmap(PIP), 2 * U)
    ix = iy = inset + 12 * U
    paint(index, stamp(shape, letter, ix, iy), PAPER)
    paint(index, stamp(shape, pip, ix + (letter.shape[1] - pip.shape[1]) // 2, iy + letter.shape[0] + 3 * U), LIME)
    turned = index[::-1, ::-1]
    for layer in (index, turned):
        canvas[layer[..., 3] > 0] = layer[layer[..., 3] > 0]

    cell = 5 * U
    height = 9 * cell
    top, gap = 58 * U, 14 * U  # the gap takes MAN's underside and both outlines
    lines = [(text, snap((size - word(BIG, text, cell)[2]) / 2), top + i * (height + gap))
             for i, text in enumerate(("MAN", "HUNT"))]
    vp = (size / 2, size + 100 * U)
    tilt = keystone(size / 2, -650 * U, top + 2 * height + gap)
    block_letters(canvas, manhunt_parts(shape, lines, cell), (lines[1][1], top), cell, vp, 0.965, 10, rng, warp=tilt)
    # the card starts just under HUNT's face and covers only its underside
    lime_card(canvas, size / 2, top + 2 * height + gap + U, 10, (10 * U, 6 * U), vp, 0.975, 10, rng)
    return canvas


def render_console_logo(rng):
    """The title for the top left corner of the console and the tutorial, painted again with letter cells of 5 pixels
    instead of 12 (and 3 instead of 6 on the card) with everything else in proportion, at 4 pixels per GUI unit like
    the title."""
    cell, card_cell, grain = 5, 3, U // 2
    s = cell / (3 * U)  # the size against the title
    outline = round(6 * s)
    width = word(BIG, "MANHUNT", cell)[2]
    # room for the outlines, the sides and the card; cropped to what is painted below
    w, h = width + 8 * outline + 40, 9 * cell + 7 * card_cell + 200
    canvas = np.zeros((h, w, 4), dtype=np.uint8)
    left, top = (w - width) // 2, outline + 2
    vp = (w / 2, top + (TITLE_VP_Y - 2 * U) * s)
    parts = manhunt_parts(canvas.shape[:2], [("MANHUNT", left, top)], cell)
    tilt = keystone(w / 2, top + (TITLE_TILT_Y - 2 * U) * s, top + 9 * cell)
    block_letters(canvas, parts, (left, top), cell, vp, TITLE_BACK, outline, rng, grain, warp=tilt)
    pad = (round(4 * U * s), round(3 * U * s))
    lime_card(canvas, w / 2, top + 9 * cell + round(6 * s), card_cell, pad, vp, TITLE_CARD_BACK, outline, rng, grain)
    ys, xs = np.nonzero(canvas[..., 3])
    used = canvas[ys.min():ys.max() + 1, xs.min():xs.max() + 1]
    out = np.zeros((CONSOLE_LOGO_H, CONSOLE_LOGO_W, 4), dtype=np.uint8)
    if used.shape[0] > out.shape[0] or used.shape[1] > out.shape[1]:
        raise SystemExit(f"console logo is {used.shape[1]}x{used.shape[0]}, more than {out.shape[1]}x{out.shape[0]}")
    out[:used.shape[0], :used.shape[1]] = used
    return out


def split(canvas):
    logo = np.zeros((64 * U, 256 * U, 4), dtype=np.uint8)
    logo[:LOGO_H] = canvas[:LOGO_H]
    logo[STRIP_Y:LOGO_H, STRIP_X:STRIP_X + STRIP_W] = 0
    strip = np.zeros((16 * U, 128 * U, 4), dtype=np.uint8)
    strip[:STRIP_H] = canvas[STRIP_Y:STRIP_Y + STRIP_H, STRIP_X:STRIP_X + STRIP_W]
    return logo, strip


def padded(layer):
    """A layer of the title canvas on a 256x64-unit texture, like minecraft.png."""
    out = np.zeros((64 * U, 256 * U, 4), dtype=np.uint8)
    out[:CANVAS_H] = layer
    return out


def save(array, path, size=None):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    image = Image.fromarray(array, "RGBA")
    if size:
        image = image.resize(size, Image.LANCZOS if size[0] < image.width else Image.NEAREST)
    image.save(path, optimize=True)


def main():
    repo = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
    root = sys.argv[1] if len(sys.argv) > 1 else repo

    title, letters, card = render_title(np.random.default_rng(20261203))
    logo, strip = split(title)
    title_dir = os.path.join(root, "versions", "26.1", "src", "main", "resources", "assets", "minecraft", "textures",
                             "gui", "title")
    save(logo, os.path.join(title_dir, "minecraft.png"))
    save(logo, os.path.join(title_dir, "minceraft.png"))
    save(strip, os.path.join(title_dir, "edition.png"))
    save(title, os.path.join(root, "brand", "logo.png"), (CANVAS_W * 2, CANVAS_H * 2))
    intro_dir = os.path.join(root, "versions", "26.1", "src", "main", "resources", "assets", "hunterwildcard", "textures",
                             "gui", "intro")
    save(padded(letters), os.path.join(intro_dir, "title_letters.png"))
    save(padded(card), os.path.join(intro_dir, "title_card.png"))

    cover = render_cover(np.random.default_rng(20261204))
    save(cover, os.path.join(root, "brand", "cover.png"))
    save(cover, os.path.join(root, "src", "main", "resources", "assets", "hunterwildcard", "icon.png"), (256, 256))

    console = render_console_logo(np.random.default_rng(20261203))
    save(console, os.path.join(root, "versions", "26.1", "src", "main", "resources", "assets", "hunterwildcard",
                               "textures", "gui", "console", "logo.png"))


if __name__ == "__main__":
    main()
