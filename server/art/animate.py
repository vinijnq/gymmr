"""Turns RepDB's drawings into the moving pixel art the app shows.

    python animate.py REPDB OUT [--only id,id] [--frames N]

REPDB is a checkout of github.com/RepDB/exercise-dataset. OUT gets one PNG per exercise, a strip of 128 pixel
frames, and `sprites.json` with how many each has. The license lets us use, resize and recolor the
drawings inside the app, and forbids publishing them, converted or not. So OUT never goes to git, to a release
or to anywhere that does not ask who is there. See the README.

Exercises in `rigs.json` move at the joints: every limb is cut out of one pose and turned from where it is in
that pose to where it is in the other. The rest take turns between the two poses. All of it happens on a map
of what each pixel is (skin, shirt, metal...), so colors only come in at the very end and nothing ever blurs.
"""
import argparse
import json
import math
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage

SIZE = 512
BLOCK = 4
FRAMES = 9

# What a pixel can be. Zero is nothing at all, and later ones win a draw when a block is voted on.
EMPTY, SHADOW, METAL_LIGHT, METAL, METAL_DARK, SHORTS, SHIRT, SHIRT_DARK, SKIN, SKIN_DARK, HAIR, SHOE = range(12)
PALETTE = {
    SHADOW: 0x5B4468, METAL_LIGHT: 0xA796B8, METAL: 0x7D6C93, METAL_DARK: 0x55466B, SHORTS: 0x5A2F6B,
    SHIRT: 0xFF9D5C, SHIRT_DARK: 0xD9703F, SKIN: 0xF2B48A, SKIN_DARK: 0xC97F5E, HAIR: 0x4A2230, SHOE: 0xFFF3DC,
}
METALS = (METAL_LIGHT, METAL, METAL_DARK)
SKINS = (SKIN, SKIN_DARK)
SHIRTS = (SHIRT, SHIRT_DARK)
PERSON = (SHORTS, *SHIRTS, *SKINS, HAIR, SHOE)
# The tone an outline takes from the shape it goes around.
OUTLINE = {
    EMPTY: EMPTY, SHADOW: SHADOW, METAL_LIGHT: METAL_DARK, METAL: METAL_DARK, METAL_DARK: METAL_DARK, SHORTS: SHORTS,
    SHIRT: SHIRT_DARK, SHIRT_DARK: SHIRT_DARK, SKIN: SKIN_DARK, SKIN_DARK: SKIN_DARK, HAIR: HAIR, SHOE: SHOE,
}
Y, X = np.mgrid[0:SIZE, 0:SIZE].astype(np.float32)


def classify(path):
    """Tells what every pixel is by its color in the drawing."""
    rgb = np.asarray(Image.open(path).convert("RGB").resize((SIZE, SIZE), Image.Resampling.LANCZOS)).astype(np.int16)
    r, g, b = rgb[..., 0], rgb[..., 1], rgb[..., 2]
    light = (r + g + b) / 3
    # The background is one pale blue that drifts a little from corner to corner.
    corners = [rgb[8:40, 8:40], rgb[8:40, -40:-8], rgb[-40:-8, 8:40], rgb[-40:-8, -40:-8]]
    back = np.median(np.concatenate([c.reshape(-1, 3) for c in corners]), axis=0)
    off = np.abs(rgb - back).max(axis=-1)
    what = np.full(r.shape, -1, np.int8)

    what[(light > 190) & (b - r >= 15) & (off <= 24)] = EMPTY
    what[(r >= 228) & (b - r < 22) & (b >= 225) & (what != EMPTY)] = SHOE
    gray = (what == -1) & (np.abs(g - r) < 60) & (b - r < 78) & (b >= r) & (light >= 84)
    # Shadows on the floor lean to blue, and metal does not.
    shade = gray & (g - r >= 19) & (light > 120)
    what[gray & ~shade & (light >= 162)] = METAL_LIGHT
    what[gray & ~shade & (light < 162) & (light >= 126)] = METAL
    what[gray & ~shade & (light < 126)] = METAL_DARK
    what[shade] = SHADOW
    skin = (r - b > 34) & (r > 150)
    what[skin & (r >= 226)] = SKIN
    what[skin & (r < 226)] = SKIN_DARK
    shirt = b - r > 100
    what[shirt & (g >= 156)] = SHIRT
    what[shirt & (g < 156)] = SHIRT_DARK
    what[(what == -1) & (r - b >= 8) & (light < 100)] = HAIR
    what[(what == -1) & (b - r >= 41) & (r < 72)] = SHORTS

    what = gather(what, off)

    # What is left is the dark outline, unless it is wide enough to be a thing of its own, like rubber.
    line = what == -1
    solid = ndimage.binary_opening(line, np.ones((9, 9)))
    what[solid] = METAL_DARK
    # Shorts in the shade are as dark as an outline, but they touch the rest of the shorts.
    deep = solid & (b - r >= 34) & (r < 50)
    what[deep & ndimage.binary_propagation(ndimage.binary_dilation(what == SHORTS, iterations=5) & deep, mask=deep)] = SHORTS
    line &= ~solid
    what = tidy(what, line)
    line = what == -1
    nearest = ndimage.distance_transform_edt(line, return_distances=False, return_indices=True)
    around = what[tuple(nearest)]
    tones = np.array([OUTLINE[k] for k in range(12)], np.int8)
    # An outline belongs to the shape inside it. Next to nothing or to a shadow it still goes to the shape.
    inside = np.where((what == -1) | (what == EMPTY) | (what == SHADOW), True, False)
    shape = ndimage.distance_transform_edt(inside, return_distances=False, return_indices=True)
    belongs = what[tuple(shape)]
    far = np.hypot(shape[0] - Y, shape[1] - X)
    outline = np.where(belongs > SHADOW, tones[np.maximum(belongs, 0)], around)
    # A line that goes around nothing is a cable.
    outline = np.where(far > 5, METAL_DARK, outline)
    return np.where(line, outline, what).astype(np.uint8)


def gather(what, off):
    """Puts right what a color alone gets wrong, by looking at the whole patch it is in."""
    what = what.copy()
    patches, count = ndimage.label(what == EMPTY)
    border = np.unique(np.concatenate([patches[0], patches[-1], patches[:, 0], patches[:, -1]]))
    # Next to an outline the background itself gets a white fringe, so only what is thick counts as a shoe.
    shoe = ndimage.binary_opening(what == SHOE, np.ones((7, 7)))
    shoe = ndimage.binary_propagation(shoe, mask=what == SHOE)
    what[(what == SHOE) & ~shoe] = EMPTY
    white = ndimage.binary_dilation(shoe, iterations=3)
    leg = ndimage.binary_dilation(np.isin(what, SKINS), iterations=24)
    for number, box in enumerate(ndimage.find_objects(patches), 1):
        patch = patches[box] == number
        # White shoes are nearly as blue as the background in the shade, but they are closed in.
        closed = number not in border and patch.sum() < 3000
        beside = (white[box] & patch).sum() / patch.sum()
        if closed and (leg[box] & patch).any() and (np.median(off[box][patch]) > 12 or beside > 0.3):
            what[box][patch] = SHOE
    # Edges of metal pass for these, in slivers.
    shorts = what == SHORTS
    what[shorts & ~ndimage.binary_dilation(ndimage.binary_opening(shorts, np.ones((8, 8))), iterations=5)] = -1
    for kinds, least in (((SHORTS,), 220), (SHIRTS, 120), (SKINS, 60), ((HAIR,), 120)):
        patches, count = ndimage.label(np.isin(what, kinds))
        sizes = np.bincount(patches.ravel())
        small = sizes < least
        small[0] = False
        what[small[patches]] = -1
    # A shadow lies wide on the floor. The small ones are the blue side of some metal.
    patches, count = ndimage.label(what == SHADOW)
    small = np.bincount(patches.ravel()) < 900
    small[0] = False
    what[small[patches]] = METAL
    return what


def tidy(what, line):
    """Drops specks: the soft edge between two colors looks like a third one."""
    what = what.copy()
    speck = np.zeros(what.shape, bool)
    for kind in range(12):
        parts, count = ndimage.label(what == kind)
        if not count:
            continue
        sizes = np.bincount(parts.ravel())
        # Thin things like cables are few pixels too, but they are outlines and never get here.
        small = sizes < (90 if kind in (SHADOW, EMPTY) else 45)
        small[0] = False
        thin = (what == kind) & ~ndimage.binary_opening(what == kind, np.ones((3, 3)))
        speck |= small[parts] | (thin if kind in (SHADOW, SHOE, HAIR, *METALS) else False)
    what[speck] = -2
    known = ndimage.distance_transform_edt(what == -2, return_distances=False, return_indices=True)
    return np.where(what == -2, what[tuple(known)], what)


def shrink(what):
    """One pixel out of each block of 4 by 4: whatever most of it is."""
    small = SIZE // BLOCK
    cells = what.reshape(small, BLOCK, small, BLOCK).swapaxes(1, 2).reshape(small, small, BLOCK * BLOCK)
    votes = np.stack([(cells == kind).sum(axis=-1) for kind in range(12)], axis=-1).astype(np.float32)
    # Being anything takes half the block, but thin things like a cable would vanish without a little help.
    votes[..., METAL_DARK] *= 1.25
    votes += np.arange(12) * 0.01
    out = votes.argmax(axis=-1).astype(np.uint8)
    return despeckle(out)


def despeckle(small):
    """Gives a pixel with no equal beside it, not even at a corner, to its neighbors."""
    out = small.copy()
    padded = np.pad(small, 1, mode="edge")
    around = np.stack([padded[1 + dy:padded.shape[0] - 1 + dy, 1 + dx:padded.shape[1] - 1 + dx]
                       for dy in (-1, 0, 1) for dx in (-1, 0, 1) if dy or dx])
    alone = (around == small).sum(axis=0) == 0
    for y, x in zip(*np.nonzero(alone)):
        out[y, x] = np.bincount(around[:, y, x], minlength=12).argmax()
    pieces, count = ndimage.label(out != EMPTY, np.ones((3, 3)))
    if count:
        sizes = np.bincount(pieces.ravel())
        out[(sizes < 4)[pieces]] = EMPTY
    return out


# --- Joints -------------------------------------------------------------------------------------------------

SIDES = "LR"
# Which joint each one hangs from, depending on what stays in place. With "free" each goes its own way.
TREES = {
    "hips": {"el": "sh", "wr": "el", "ha": "wr", "kn": "hi", "an": "kn", "to": "an"},
    "seat": {"sh": "hi", "el": "sh", "wr": "el", "ha": "wr", "kn": "hi", "an": "kn", "to": "an"},
    "feet": {"kn": "an", "hi": "kn", "sh": "hi", "el": "sh", "wr": "el", "ha": "wr"},
    "hands": {"el": "wr", "sh": "el", "hi": "sh", "kn": "hi", "an": "kn", "to": "an"},
    "free": {},
}
LIMBS = {
    # name: from, to, radius at each end, what it is made of
    "upper": ("sh", "el", 27, 21, SKINS),
    "fore": ("el", "ha", 21, 19, SKINS),
    "thigh": ("hi", "kn", 46, 30, (SHORTS, *SKINS)),
    "shin": ("kn", "an", 30, 19, SKINS),
    "foot": ("an", "to", 30, 32, (SHOE,)),
}


ARM = ("upper", "fore")


def vector(joints, a, b):
    return np.array(joints[b], float) - np.array(joints[a], float)


def turn(a, b, t):
    """From one vector to the other the way a limb does, by its angle and not in a straight line."""
    la, lb = np.hypot(*a), np.hypot(*b)
    if la < 1e-3 or lb < 1e-3:
        return a + (b - a) * t
    start = math.atan2(a[1], a[0])
    delta = (math.atan2(b[1], b[0]) - start + math.pi) % (2 * math.pi) - math.pi
    length = la + (lb - la) * t
    return np.array([math.cos(start + delta * t), math.sin(start + delta * t)]) * length


def capsule(a, b, ra, rb):
    """Everything within reach of a line, which may be thicker at one end."""
    a, b = np.array(a, float), np.array(b, float)
    d = b - a
    s = np.clip(((X - a[0]) * d[0] + (Y - a[1]) * d[1]) / max(float(d @ d), 1e-6), 0, 1)
    return np.hypot(X - a[0] - s * d[0], Y - a[1] - s * d[1]) <= ra + (rb - ra) * s


def disc(r):
    y, x = np.mgrid[-r:r + 1, -r:r + 1]
    return x * x + y * y <= r * r


def heal(what, gone):
    """Fills a gap with whatever is next to it."""
    if not gone.any():
        return what
    return what[tuple(ndimage.distance_transform_edt(gone, return_distances=False, return_indices=True))]


class Piece:
    """Something that moves as one: what it looks like, and what takes it from one place to another."""

    def __init__(self, name, mask, on, turn, what):
        self.name, self.mask, self.on, self.turn, self.what = name, mask, on, turn, what
        self.edge = None


class Rig:
    """One exercise. `rigs.json` says where the joints are in both poses, and these, all but the joints optional:

    base    the pose everything is cut from, `start` or `peak`
    root    what stays in place, see TREES
    moves   the pieces that move: armL, armR, legL, legR, body, or a single one like shinL
    pins    joints that stay where they are whatever the rest does
    scale   how much bigger the base is drawn than the other pose, and `shift`, how far the other one is off
    gear    metal that goes along: `shapes` to cut out, the joints or the piece it is `on`, and whether it turns
    cables  drawn from a pulley to a hand, after the drawn ones went away with `heal`
    under   pieces that go behind everything, and `mid`, behind the person only
    order   back to front, when it is not the usual one
    """

    def __init__(self, name, spec, repdb):
        self.spec = spec
        self.base = spec.get("base", "start")
        self.other = "peak" if self.base == "start" else "start"
        self.still = classify(repdb / "images/flat" / f"{name}-{self.base}.webp")
        self.behind = classify(repdb / "images/flat" / f"{name}-{self.other}.webp")
        self.a = {k: np.array(v, float) for k, v in spec["joints"][self.base].items()}
        self.b = {k: np.array(v, float) for k, v in spec["joints"][self.other].items()}
        self.root = spec.get("root", "hips")
        self.moving = spec.get("moves", ["armL", "armR"])
        self.scale, self.shift = self.align()
        for shape in spec.get("heal", []):
            self.still = heal(self.still, self.region(shape))
        self.pieces = self.cut()
        self.back = self.backdrop()

    def align(self):
        """How to lay the other pose over this one, from the joints that should not have moved."""
        names = self.spec.get("align") or {
            "feet": ["anL", "anR"], "hands": ["haL", "haR"], "free": ["anL", "anR"],
        }.get(self.root, ["shL", "shR", "hiL", "hiR", "knL", "knR", "anL", "anR"])
        a = np.array([self.a[n] for n in names])
        b = np.array([self.b[n] for n in names])
        scale = self.spec.get("scale")
        if scale is None:
            spread = np.sqrt(((b - b.mean(0)) ** 2).sum())
            scale = np.sqrt(((a - a.mean(0)) ** 2).sum()) / spread if spread > 40 else 1.0
        shift = self.spec.get("shift")
        return scale, a.mean(0) - b.mean(0) * scale if shift is None else np.array(shift, float)

    def kinds(self):
        for name in self.moving:
            if name.startswith("arm"):
                yield from (("upper", name[-1]), ("fore", name[-1]))
            elif name.startswith("leg"):
                yield from (("thigh", name[-1]), ("shin", name[-1]), ("foot", name[-1]))
            elif name != "body":
                yield name[:-1], name[-1]

    def loose(self, joint):
        """Whether a joint is part of anything that moves."""
        if joint in self.spec.get("pins", []):
            return False
        if self.root != "hips":
            return True
        ends = {LIMBS[kind][1] + side for kind, side in self.kinds()}
        return joint in ends or (joint[:-1] in ("wr", "ha") and f"arm{joint[-1]}" in self.moving)

    def pose(self, t):
        """Where every joint is, [t] of the way to the other pose."""
        tree = TREES[self.root]
        at = {}

        def find(joint):
            if joint in at:
                return at[joint]
            parent = tree.get(joint[:-1])
            if not self.loose(joint):
                at[joint] = self.a[joint]
            elif parent is None:
                goal = self.b[joint] * self.scale + self.shift if self.root == "free" else self.a[joint]
                at[joint] = self.a[joint] + (goal - self.a[joint]) * t * self.spec.get("boost", 1)
            else:
                up = parent + joint[-1]
                before, after = vector(self.a, up, joint), vector(self.b, up, joint) * self.scale
                # Towards us and back, a limb gets shorter and longer instead of going around.
                flat = joint[:-1] in self.spec.get("flat", [])
                at[joint] = find(up) + (before + (after - before) * t if flat else turn(before, after, t))
            return at[joint]

        for joint in self.a:
            find(joint)
        return at

    # --- Cutting ---

    def region(self, shape):
        """A box, a polygon, a circle or a thick line, in the coordinates of the drawing."""
        if "box" in shape:
            x0, y0, x1, y1 = shape["box"]
            return (X >= x0) & (X <= x1) & (Y >= y0) & (Y <= y1)
        if "circle" in shape:
            x, y, r = shape["circle"]
            return np.hypot(X - x, Y - y) <= r
        if "line" in shape:
            x0, y0, x1, y1, r = shape["line"]
            return capsule((x0, y0), (x1, y1), r, r)
        image = Image.new("1", (SIZE, SIZE))
        ImageDraw.Draw(image).polygon([tuple(p) for p in shape["poly"]], fill=1)
        return np.array(image)

    def outline(self, kind, side, joints, slim=1.0):
        start, end, ra, rb, _ = LIMBS[kind]
        radii = self.spec.get("radii", {})
        ra, rb = radii.get(kind + side, radii.get(kind, (ra, rb)))
        return capsule(joints[start + side], joints[end + side], ra * slim, rb * slim)

    def away(self, name):
        start, end = LIMBS[name[:-1]][:2]
        a, b = self.a[start + name[-1]], self.a[end + name[-1]]
        s = np.clip(((X - a[0]) * (b - a)[0] + (Y - a[1]) * (b - a)[1]) / max(float((b - a) @ (b - a)), 1e-6), 0, 1)
        return np.hypot(X - a[0] - s * (b - a)[0], Y - a[1] - s * (b - a)[1])

    def limb(self, kind, side, joints, what):
        mask = self.outline(kind, side, joints) & np.isin(what, LIMBS[kind][4])
        if kind == "thigh":
            # Skin up by the hip is a hand hanging in front of it.
            a, b = np.array(joints["hi" + side], float), np.array(joints["kn" + side], float)
            along = ((X - a[0]) * (b - a)[0] + (Y - a[1]) * (b - a)[1]) / max(float((b - a) @ (b - a)), 1e-6)
            mask &= (what == SHORTS) | (along > 0.4)
        return mask

    def cut(self):
        """Every piece that moves, back to front."""
        what = self.still
        keep = np.zeros(what.shape, bool)
        for shape in self.spec.get("keep", []):
            keep |= self.region(shape)
        taken = keep.copy()
        gears, grips = [], []
        for number, gear in enumerate(self.spec.get("gear", [])):
            mask = np.zeros(what.shape, bool)
            for shape in gear["shapes"]:
                mask |= self.region(shape)
            mask &= np.isin(what, METALS) & ~taken
            taken |= mask
            # A bar goes on behind the hands that hold it.
            bars = np.zeros(what.shape, bool)
            for x0, y0, x1, y1, r in (shape["line"] for shape in gear["shapes"] if "line" in shape):
                bars |= capsule((x0, y0), (x1, y1), min(r, 5), min(r, 5)) & np.isin(what, SKINS)
            name = gear.get("name", f"gear{number}")
            gears.append(Piece(name, mask, gear["on"], gear.get("turn"), what))
            if bars.any() and mask.any():
                grip = self.uncover(name, mask, bars, gear["on"], gear.get("turn"))
                grips.append(Piece(name + "-grip", bars, grip.on, grip.turn, grip.what))
        # Of two limbs that cross, the one in front keeps what they share.
        names = [kind + side for kind, side in self.kinds()]
        order = self.spec.get("order", names)
        limbs = {}
        covered = taken & (what > SHADOW)
        for name in sorted(names, key=lambda n: -order.index(n) if n in order else 1):
            kind, side = name[:-1], name[-1]
            mask = self.limb(kind, side, self.a, what) & ~taken
            other = [n for n in limbs if n[-1] != side or (n[:-1] in ARM) != (kind in ARM)]
            for n in other:
                if kind == "foot" and n[:-1] == "foot":
                    # Shoes touch, so each pixel goes to the nearest one.
                    mine, theirs = self.away(name), self.away(n)
                    limbs[n] &= ~(mask & (mine < theirs))
                mask &= ~limbs[n]
            limbs[name] = mask
        for mask in limbs.values():
            covered |= mask
        pieces = []
        if "body" in self.moving:
            rest = np.isin(what, PERSON) & ~keep
            if "body" in self.spec:
                rest &= self.region(self.spec["body"])
            for mask in limbs.values():
                rest &= ~mask
            rest &= ~taken
            # Leaves out slivers of anything else that has a color in common.
            rest &= ndimage.binary_dilation(ndimage.binary_opening(rest, disc(4)), disc(4))
            if any(n.startswith("thigh") for n in limbs):
                # The seat of the shorts belongs to the trunk as well, or the hips come apart.
                rest |= capsule(self.a["hiL"], self.a["hiR"], *self.spec.get("seat", (36, 36))) & (what == SHORTS)
            whole = ndimage.binary_closing(np.pad(rest, 40), disc(30))[40:-40, 40:-40]
            pieces.append(self.uncover("body", rest, whole & covered, ["body"], None))
        pieces += grips
        for name in names:
            start, end = LIMBS[name[:-1]][:2]
            hidden = self.outline(name[:-1], name[-1], self.a, 0.7) & covered & ~limbs[name]
            if name.startswith("foot"):
                hidden &= taken
            piece = self.uncover(name, limbs[name], hidden, [start + name[-1], end + name[-1]], "stretch")
            if name[:-1] != "foot":
                # Only along its sides: where it joins the next one, a line would cut the limb in two.
                a, b = self.a[start + name[-1]], self.a[end + name[-1]]
                along = ((X - a[0]) * (b - a)[0] + (Y - a[1]) * (b - a)[1]) / max(float((b - a) @ (b - a)), 1e-6)
                sides = piece.mask & ~ndimage.binary_erosion(piece.mask, iterations=4)
                piece.edge = sides & (along > 0.12) & (along < (1.2 if name.startswith("fore") else 0.88))
            pieces.append(piece)
        pieces += gears
        if "order" in self.spec:
            full = self.spec["order"]
            pieces.sort(key=lambda piece: full.index(piece.name) if piece.name in full else -1 if piece in grips else len(full))
        return pieces

    def uncover(self, name, mask, hidden, on, turning):
        """Makes up what something in front was hiding, from what is around it."""
        if not hidden.any() or not mask.any():
            return Piece(name, mask, on, turning, self.still)
        # Under an arm there is cloth, not more arm.
        known = mask & np.isin(self.still, (SHORTS, *SHIRTS)) if name == "body" else mask
        near = ndimage.distance_transform_edt(~known, return_distances=False, return_indices=True)
        lit = np.arange(12)
        lit[[SKIN_DARK, SHIRT_DARK]] = SKIN, SHIRT
        return Piece(name, mask | hidden, on, turning, np.where(hidden & ~mask, lit[self.still[tuple(near)]], self.still))

    def backdrop(self):
        """This pose without the pieces that move. What was behind them comes from the other pose."""
        hole = np.zeros(self.still.shape, bool)
        for piece in self.pieces:
            hole |= piece.mask
        # What the scissors left around the cut goes too.
        near = ndimage.binary_dilation(hole, iterations=6) & ~hole
        cut = {int(k) for piece in self.pieces if piece.name != "body" for k in np.unique(self.still[piece.mask])}
        hole |= near & np.isin(self.still, [k for k in cut if k in SKINS or k == METAL_DARK]) & ~self.solid(hole)
        there = self.behind.copy()
        busy = np.zeros(there.shape, bool)
        for kind, side in self.kinds():
            busy |= self.limb(kind, side, self.b, there)
        for shape in self.spec.get("busy", []):
            busy |= self.region(shape) & (there > SHADOW)
        if "body" in self.moving:
            busy |= np.isin(there, PERSON)
        busy = ndimage.binary_dilation(busy, iterations=3)
        u = np.rint((X - self.shift[0]) / self.scale).astype(int)
        v = np.rint((Y - self.shift[1]) / self.scale).astype(int)
        inside = (u >= 0) & (u < SIZE) & (v >= 0) & (v < SIZE)
        u, v = np.clip(u, 0, SIZE - 1), np.clip(v, 0, SIZE - 1)
        filled = np.where(inside, np.where(busy[v, u], 255, there[v, u]), EMPTY)
        out = np.where(hole, filled, self.still)
        # Hidden in both poses: whatever is next to it, which is nearly always right.
        out = heal(out, out == 255)
        for patch in self.spec.get("patch", []):
            out[self.region(patch)] = patch["is"]
        # The floor goes on under a foot that left it.
        floor = ndimage.binary_closing(np.pad(out == SHADOW, 40), disc(24))[40:-40, 40:-40]
        out[floor & hole & (out == EMPTY)] = SHADOW
        parts, count = ndimage.label(out > SHADOW)
        sizes = np.bincount(parts.ravel())
        crumbs = sizes < 420
        crumbs[0] = False
        return heal(out, crumbs[parts]).astype(np.uint8)

    def solid(self, hole):
        """The parts of what stays that are wide enough to be more than leftovers."""
        rest = np.where(hole, EMPTY, self.still)
        wide = np.zeros(hole.shape, bool)
        for kinds in (SKINS, METALS):
            wide |= ndimage.binary_opening(np.isin(rest, kinds), np.ones((8, 8)))
        return wide

    # --- Moving ---

    def anchor(self, joints, name):
        if name in joints:
            return joints[name]
        return (joints[name + "L"] + joints[name + "R"]) / 2

    def carry(self, on, turning, now):
        """The affine map that takes a piece from its place in the drawing to its place in this frame."""
        if on == ["body"]:
            # Pinned at the hips, at the shoulders, or somewhere between, for when it leans towards us.
            hang = self.spec.get("hang", 0)
            matrix, hips = self.carry(["hi", "sh"], "rigid", now)
            return matrix, hips + (self.carry(["sh", "hi"], "rigid", now)[1] - hips) * hang
        if not on:
            return np.eye(2), np.zeros(2)
        a, to = self.anchor(self.a, on[0]), self.anchor(now, on[0])
        if len(on) == 1:
            return np.eye(2), to - a
        b, end = self.anchor(self.a, on[1]), self.anchor(now, on[1])
        d, e = b - a, end - to
        ld, le = max(np.hypot(*d), 1e-3), max(np.hypot(*e), 1e-3)
        d, e = d / ld, e / le
        n, m = np.array([-d[1], d[0]]), np.array([-e[1], e[0]])
        if turning == "stretch":
            # Longer or shorter along the bone, because it may point at us, but never thinner.
            matrix = np.outer(e, d) * max(le / ld, 0.12) + np.outer(m, n)
            return matrix, to - matrix @ a
        matrix = np.outer(e, d) + np.outer(m, n)
        if turning == "rigid":
            return matrix, to - matrix @ a
        if turning == "end":
            return matrix, end - matrix @ b
        # Held in both hands: goes along with the middle of them, tilting as they do.
        return matrix, (to + end) / 2 - matrix @ ((a + b) / 2)

    def paste(self, out, piece, now):
        matrix, shift = self.carry(piece.on, piece.turn, now)
        back = np.linalg.inv(matrix)
        px, py = X - shift[0], Y - shift[1]
        u = np.rint(back[0, 0] * px + back[0, 1] * py).astype(int)
        v = np.rint(back[1, 0] * px + back[1, 1] * py).astype(int)
        ok = (u >= 0) & (u < SIZE) & (v >= 0) & (v < SIZE)
        u, v = np.clip(u, 0, SIZE - 1), np.clip(v, 0, SIZE - 1)
        ok &= piece.mask[v, u]
        if piece.name.removesuffix("-grip") in self.spec.get("mid", []):
            ok &= ~np.isin(self.back, PERSON)
        if piece.edge is not None:
            # Skin over skin needs a line in between, or the limb disappears.
            line = ok & piece.edge[v, u] & np.isin(out, SKINS)
            out[ok] = piece.what[v, u][ok]
            out[line] = SKIN_DARK
        else:
            out[ok] = piece.what[v, u][ok]

    def frame(self, t):
        now = self.pose(t)
        under = self.spec.get("under", [])
        out = np.zeros_like(self.still)
        for piece in self.pieces:
            if piece.name in under:
                self.paste(out, piece, now)
        out = np.where((self.back > SHADOW) | (out == EMPTY), self.back, out)
        for cable in self.spec.get("cables", []):
            line = capsule(cable["from"], self.anchor(now, cable["on"]) + np.array(cable.get("off", [0, 0])), 2.6, 2.6)
            if cable.get("mid"):
                line &= ~np.isin(self.back, PERSON)
            out[line] = METAL_DARK
        for piece in self.pieces:
            if piece.name not in under:
                self.paste(out, piece, now)
        return out

    def frames(self, count):
        steps = [i / (count - 1) for i in range(count)]
        # Slower at both ends, like somebody in control of the weight.
        frames = [self.frame(t * t * (3 - 2 * t)) for t in steps]
        # The strip always goes from the start to the peak, whichever pose it was cut from.
        return frames if self.base == "start" else frames[::-1]


def colored(small):
    out = np.zeros((*small.shape, 4), np.uint8)
    for kind, color in PALETTE.items():
        out[small == kind] = (color >> 16, color >> 8 & 0xFF, color & 0xFF, 255)
    return Image.fromarray(out)


def strip(frames):
    side = frames[0].width
    image = Image.new("RGBA", (side * len(frames), side))
    for i, frame in enumerate(frames):
        image.paste(frame, (i * side, 0))
    return image


def draw(name, rig, repdb, out, count):
    """Writes the strip of one exercise and returns how many frames it has, or none without a drawing."""
    if rig:
        whats = Rig(name, rig, repdb).frames(count)
    else:
        files = (repdb / "images/flat" / f"{name}-{pose}.webp" for pose in ("start", "peak", "main"))
        whats = [classify(file) for file in files if file.exists()]
    if whats:
        image = strip([colored(shrink(what)) for what in whats])
        image.quantize(16, dither=Image.Dither.NONE).save(out / f"{name}.png", optimize=True)
    return len(whats)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("repdb", type=Path)
    parser.add_argument("out", type=Path)
    parser.add_argument("--only", default="", help="a few exercises, separated by commas")
    parser.add_argument("--frames", type=int, default=FRAMES)
    options = parser.parse_args()
    here = Path(__file__).parent
    rigs = json.loads((here / "rigs.json").read_text())
    catalog = json.loads((here.parent / "catalog" / "exercises.json").read_text())
    names = options.only.split(",") if options.only else [exercise["id"] for exercise in catalog]
    options.out.mkdir(parents=True, exist_ok=True)
    with ProcessPoolExecutor() as pool:
        jobs = {name: pool.submit(draw, name, rigs.get(name), options.repdb, options.out, options.frames) for name in names}
        counts = {name: job.result() for name, job in jobs.items()}
    missing = [name for name, count in counts.items() if not count]
    if missing:
        sys.exit(f"No drawing for: {', '.join(missing)}")
    (options.out / "sprites.json").write_text(json.dumps(counts, separators=(",", ":")))
    print(f"{len(counts)} exercises, {sum(name in rigs for name in counts)} of them moving at the joints")


if __name__ == "__main__":
    main()
