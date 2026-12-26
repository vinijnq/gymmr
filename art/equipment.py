"""Puts together the 3D models of the gym equipment, and a still picture of each.

    uv run --python 3.13 --with bpy --with pillow --with numpy art/equipment.py [name ...]

Most come from the gym set by vinish.dev, see `licenses/EQUIPMENT.md`. What it does not have is built here,
in the same materials: meters, standing on z = 0 and facing -y. The models go to `assets/equipment` and turn on the
swipe cards. The stills have no background and go everywhere else.
"""
import math
import os
import sys
import subprocess
import tempfile
import urllib.request

import bpy
import numpy as np
from mathutils import Matrix, Vector
from PIL import Image

MAIN = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../app/src/main")
STILLS, MODELS = os.path.join(MAIN, "res/drawable-nodpi"), os.path.join(MAIN, "assets/equipment")
SET = "https://vinish-models.pages.dev/gym-equipment/"
SIZE = int(os.environ.get("SIZE", 900))
SAMPLES = int(os.environ.get("SAMPLES", 160))


# ---- materials ----

def material(name, color, rough, metal=0.0, coat=0.0):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    shader = m.node_tree.nodes["Principled BSDF"]
    r, g, b = (((c / 255) ** 2.2) for c in bytes.fromhex(color))
    shader.inputs["Base Color"].default_value = (r, g, b, 1)
    shader.inputs["Roughness"].default_value = rough
    shader.inputs["Metallic"].default_value = metal
    shader.inputs["Coat Weight"].default_value = coat
    return m


def materials():
    return dict(
        frame=material("frame", "9DA1A6", 0.42, metal=0.45),
        dark=material("dark", "26282B", 0.5, metal=0.25),
        iron=material("iron", "3C3F43", 0.55, metal=0.4),
        steel=material("steel", "CFD5D9", 0.18, metal=1.0),
        touch=material("touch", "C8201E", 0.5),
        rubber=material("rubber", "141416", 0.8),
    )


# ---- parts ----

def finish(obj, mat, bevel=0.0, segments=2):
    obj.data.materials.clear()
    obj.data.materials.append(M[mat])
    if bevel:
        mod = obj.modifiers.new("bevel", "BEVEL")
        mod.width, mod.segments, mod.limit_method = bevel, segments, "ANGLE"
        mod.harden_normals = True
    for face in getattr(obj.data, "polygons", []):
        face.use_smooth = True
    return obj


def along(a, b):
    """Turns the z axis to point from a to b, keeping x as level as it can be."""
    z = (Vector(b) - Vector(a)).normalized()
    up = Vector((0, 0, 1)) if abs(z.z) < 0.99 else Vector((0, 1, 0))
    x = up.cross(z).normalized()
    return Matrix((x, z.cross(x), z)).transposed().to_4x4()


def box(center, size, mat="frame", turn=None, bevel=0.008, segments=2):
    bpy.ops.mesh.primitive_cube_add(size=1)
    obj = bpy.context.object
    obj.data.transform(Matrix.Diagonal((*size, 1)))
    obj.matrix_world = Matrix.Translation(center) @ (turn or Matrix.Identity(4))
    return finish(obj, mat, min(bevel, min(size) * 0.45), segments)


def beam(a, b, w=0.07, h=0.05, mat="frame"):
    """A steel profile from a to b, w across and h deep."""
    a, b = Vector(a), Vector(b)
    return box((a + b) / 2, (w, h, (b - a).length), mat, along(a, b), bevel=0.01)


def rod(a, b, r=0.014, mat="steel", bevel=0.002):
    a, b = Vector(a), Vector(b)
    bpy.ops.mesh.primitive_cylinder_add(radius=r, depth=(b - a).length, vertices=28)
    obj = bpy.context.object
    obj.matrix_world = Matrix.Translation((a + b) / 2) @ along(a, b)
    return finish(obj, mat, bevel)


def roller(a, b, r=0.055, mat="touch"):
    return rod(a, b, r, mat, bevel=r * 0.35)


def bent(points, r=0.016, mat="steel", corner=0.06):
    """A round tube through the points, with its corners bent instead of cut."""
    points = [Vector(p) for p in points]
    path = [points[0]]
    for before, at, after in zip(points, points[1:], points[2:]):
        start = at + (before - at).normalized() * corner
        end = at + (after - at).normalized() * corner
        path += [(1 - t) ** 2 * start + 2 * t * (1 - t) * at + t ** 2 * end for t in (i / 8 for i in range(9))]
    path.append(points[-1])
    curve = bpy.data.curves.new("bent", "CURVE")
    curve.dimensions, curve.bevel_depth, curve.bevel_resolution, curve.use_fill_caps = "3D", r, 5, True
    line = curve.splines.new("POLY")
    line.points.add(len(path) - 1)
    for point, at in zip(line.points, path):
        point.co = (*at, 1)
    obj = bpy.data.objects.new("bent", curve)
    bpy.context.collection.objects.link(obj)
    curve.materials.append(M[mat])
    line.use_smooth = True
    # A curve does not know its own size, and the camera needs it.
    bpy.context.view_layer.update()
    mesh = bpy.data.meshes.new_from_object(obj.evaluated_get(bpy.context.evaluated_depsgraph_get()))
    bpy.data.objects.remove(obj)
    obj = bpy.data.objects.new("bent", mesh)
    bpy.context.collection.objects.link(obj)
    return obj


def turned(profile, center, axis, mat):
    """Spins a profile of (radius, position along the axis) all the way around."""
    steps = 40
    verts, faces = [], []
    for i in range(steps):
        turn = 2 * math.pi * i / steps
        verts += [(r * math.cos(turn), r * math.sin(turn), z) for r, z in profile]
    n = len(profile)
    for i in range(steps):
        for j in range(n - 1):
            a, b = i * n + j, ((i + 1) % steps) * n + j
            faces.append((a, b, b + 1, a + 1))
    mesh = bpy.data.meshes.new("turned")
    mesh.from_pydata(verts, [], faces)
    obj = bpy.data.objects.new("turned", mesh)
    bpy.context.collection.objects.link(obj)
    obj.matrix_world = Matrix.Translation(center) @ along((0, 0, 0), axis)
    return finish(obj, mat, 0.003, 2)


def plate(center, axis=(1, 0, 0), r=0.225, t=0.04, mat="iron"):
    h = t / 2
    side = [(0.026, h), (0.055, h), (0.06, h * 0.5), (r * 0.74, h * 0.5), (r * 0.80, h), (r - 0.006, h), (r, h - 0.006)]
    turned(side + [(a, -z) for a, z in reversed(side)] + [side[0]], center, axis, mat)
    turned([(0.026, h + 0.001), (0.043, h + 0.001), (0.043, -h - 0.001), (0.026, -h - 0.001), (0.026, h + 0.001)], center, axis, "steel")


def pad(center, size, turn=None, mat="touch"):
    """Upholstery: soft on the outside, with a board behind it."""
    turn = turn or Matrix.Identity(4)
    box(center, size, mat, turn, bevel=min(size) * 0.42, segments=5)
    back = Vector(center) + turn.to_3x3() @ Vector((0, 0, -size[2] * 0.5))
    box(back, (size[0] * 0.9, size[1] * 0.92, size[2] * 0.3), "rubber", turn)


def stack(x, y, z=0.12, plates=13, w=0.26, d=0.12, top=1.75):
    """Weight plates on two rods, with a pin in them."""
    for i in range(plates):
        box((x, y, z + 0.0125 + i * 0.032), (w, d, 0.028), "iron", bevel=0.004)
    for side in (-1, 1):
        rod((x + side * w * 0.33, y, z - 0.04), (x + side * w * 0.33, y, top), 0.011)
    rod((x, y, z + plates * 0.032), (x, y, z + plates * 0.032 + 0.1), 0.012)
    pin = z + 0.0125 + (plates - 5) * 0.032
    rod((x, y - d * 0.5 - 0.05, pin), (x, y - d * 0.4, pin), 0.008)
    roller((x, y - d * 0.5 - 0.075, pin), (x, y - d * 0.5 - 0.035, pin), 0.016)
    return z + plates * 0.032 + 0.1


def pulley(center, axis=(1, 0, 0), r=0.055):
    turned([(0.008, 0.012), (r, 0.012), (r * 0.86, 0), (r, -0.012), (0.008, -0.012), (0.008, 0.012)], center, axis, "dark")


def cable(*points):
    for a, b in zip(points, points[1:]):
        rod(a, b, 0.0045, "rubber", bevel=0)


def feet(*points):
    for x, y in points:
        box((x, y, 0.012), (0.1, 0.1, 0.024), "rubber")


def tilt(degrees, axis="X"):
    return Matrix.Rotation(math.radians(degrees), 4, axis)


# ---- equipment ----

def pull_up_bar():
    for sx in (-1, 1):
        x = sx * 0.62
        beam((x, 0.6, 0.035), (x, -0.55, 0.035), 0.08, 0.07)
        beam((x, 0.25, 0.03), (x, 0.25, 2.25), 0.08, 0.08)
        beam((x, 0.56, 0.06), (x, 0.27, 0.6), 0.06, 0.05)
        beam((x, 0.25, 2.2), (x, -0.25, 2.2), 0.07, 0.07)
        beam((x, 0.25, 1.85), (x, -0.13, 2.18), 0.05, 0.05)
        feet((x, 0.58), (x, -0.52))
        bent([(sx * 0.6, -0.25, 2.2), (sx * 0.86, -0.25, 2.2), (sx * 1.05, -0.25, 2.07)], 0.018)
        rod((sx * 0.885, -0.25, 2.183), (sx * 1.05, -0.25, 2.07), 0.024, "touch", 0.006)
        rod((sx * 0.2, -0.25, 2.2), (sx * 0.42, -0.25, 2.2), 0.024, "touch", 0.006)
    beam((-0.62, 0.25, 2.2), (0.62, 0.25, 2.2), 0.07, 0.07)
    beam((-0.62, 0.45, 0.035), (0.62, 0.45, 0.035), 0.07, 0.06)
    rod((-0.62, -0.25, 2.2), (0.62, -0.25, 2.2), 0.018)


def tower(x, y, h=2.2, plates=13, open_side=1):
    """The frame around a weight stack."""
    for sx in (-1, 1):
        beam((x + sx * 0.2, y + 0.02, 0.03), (x + sx * 0.2, y + 0.02, h), 0.05, 0.08)
    for z in (0.05, h - 0.03):
        beam((x - 0.2, y + 0.02, z), (x + 0.2, y + 0.02, z), 0.08, 0.06)
    beam((x - 0.2, y + 0.18, 0.03), (x - 0.2, y - 0.2, 0.03), 0.06, 0.06)
    beam((x + 0.2, y + 0.18, 0.03), (x + 0.2, y - 0.2, 0.03), 0.06, 0.06)
    return stack(x, y, plates=plates, top=h - 0.05)


def leg_extension():
    top = tower(0.52, 0.35, 1.5, plates=12)
    cable((0.52, 0.35, top), (0.52, 0.35, 1.46))
    beam((-0.05, 0.5, 0.035), (-0.05, -0.55, 0.035), 0.08, 0.06)
    beam((-0.36, 0.5, 0.035), (0.72, 0.5, 0.035), 0.07, 0.06)
    beam((-0.34, -0.55, 0.035), (0.26, -0.55, 0.035), 0.07, 0.06)
    beam((-0.05, -0.12, 0.04), (-0.05, -0.02, 0.52), 0.08, 0.07)
    beam((-0.05, 0.36, 0.04), (-0.05, 0.3, 0.75), 0.07, 0.06)
    beam((-0.05, -0.3, 0.52), (-0.05, 0.32, 0.5), 0.07, 0.05)
    pad((-0.05, -0.04, 0.585), (0.46, 0.5, 0.1), tilt(5))
    lean = tilt(74)
    pad((-0.05, 0.31, 0.95), (0.42, 0.64, 0.09), lean)
    for s in (-1, 1):
        x = -0.05 + s * 0.3
        bent([(x - s * 0.08, 0.1, 0.5), (x, 0.1, 0.5), (x, 0.02, 0.72)], 0.015)
        roller((x, 0.055, 0.625), (x, 0.015, 0.735), 0.022)
    # The arm hangs from the knees, with the roller in front of the shins.
    knee = Vector((0.24, -0.3, 0.56))
    turned([(0.0, 0.03), (0.075, 0.03), (0.075, -0.03), (0.0, -0.03)], knee, (1, 0, 0), "dark")
    ankle = Vector((0.24, -0.46, 0.2))
    beam(knee, ankle, 0.045, 0.06)
    rod(ankle, ankle + Vector((-0.55, 0, 0)), 0.016)
    for x in (-0.05, 0.14):
        roller((x + 0.075, ankle.y, ankle.z), (x - 0.085, ankle.y, ankle.z), 0.06)
    roller((-0.31, ankle.y, ankle.z), (-0.15, ankle.y, ankle.z), 0.06)
    beam((-0.05, -0.3, 0.53), (0.24, -0.3, 0.53), 0.05, 0.05)
    beam((0.27, -0.3, 0.5), (0.52, 0.2, 0.1), 0.05, 0.05)


def leg_curl():
    # Face down, the head to the back and the heels to the front.
    top = tower(0.1, 0.95, 1.5, plates=12)
    cable((0.1, 0.95, top), (0.1, 0.95, 1.46))
    beam((0, 0.95, 0.035), (0, -0.8, 0.035), 0.08, 0.06)
    beam((-0.33, -0.8, 0.035), (0.33, -0.8, 0.035), 0.07, 0.06)
    beam((0, -0.42, 0.05), (0, -0.36, 0.55), 0.08, 0.07)
    beam((0, 0.42, 0.05), (0, 0.38, 0.5), 0.08, 0.07)
    beam((0, -0.55, 0.57), (0, 0.0, 0.62), 0.07, 0.05)
    beam((0, 0.0, 0.62), (0, 0.6, 0.48), 0.07, 0.05)
    pad((0, -0.29, 0.665), (0.42, 0.6, 0.09), tilt(5))
    pad((0, 0.32, 0.62), (0.42, 0.66, 0.09), tilt(-13))
    for s in (-1, 1):
        bent([(s * 0.05, 0.52, 0.47), (s * 0.3, 0.52, 0.42), (s * 0.3, 0.66, 0.36)], 0.015)
        roller((s * 0.3, 0.57, 0.4), (s * 0.3, 0.68, 0.352), 0.022)
    knee = Vector((0.27, -0.6, 0.6))
    turned([(0.0, 0.03), (0.075, 0.03), (0.075, -0.03), (0.0, -0.03)], knee, (1, 0, 0), "dark")
    beam((0, -0.55, 0.57), (0.27, -0.6, 0.58), 0.05, 0.05)
    heel = Vector((0.27, -0.98, 0.70))
    beam(knee, heel, 0.045, 0.06)
    rod(heel, heel + Vector((-0.54, 0, 0)), 0.016)
    for s in (-1, 1):
        roller((s * 0.03, heel.y, heel.z), (s * 0.23, heel.y, heel.z), 0.062)
    feet((-0.3, -0.8), (0.3, -0.8))


def console(center, w=0.34, h=0.24, lean=35):
    """A screen looking back and up at whoever is on the machine."""
    turn = tilt(lean)
    box(center, (w, 0.05, h), "dark", turn, bevel=0.02, segments=4)
    face = Vector(center) + turn.to_3x3() @ Vector((0, -0.027, 0.02))
    box(face, (w * 0.8, 0.006, h * 0.58), "rubber", turn, bevel=0.002)
    for i in range(3):
        box(Vector(center) + turn.to_3x3() @ Vector(((i - 1) * w * 0.2, -0.027, -h * 0.36)), (0.04, 0.012, 0.022), "touch" if i == 1 else "steel", turn, bevel=0.004)


def flywheel(center, r, t=0.09):
    """A round shell with a disc on each side."""
    h = t / 2
    turned([(0.0, h), (r * 0.82, h), (r, h * 0.45), (r, -h * 0.45), (r * 0.82, -h), (0.0, -h)], center, (1, 0, 0), "dark")
    for side in (-1, 1):
        at = Vector(center) + Vector((side * (h + 0.002), 0, 0))
        turned([(r * 0.5, 0.004), (r * 0.62, 0.004), (r * 0.62, -0.004), (r * 0.5, -0.004), (r * 0.5, 0.004)], at, (1, 0, 0), "touch")
        turned([(0.0, 0.006), (0.05, 0.006), (0.05, -0.006), (0.0, -0.006)], at, (1, 0, 0), "steel")


def treadmill():
    # Whoever walks on it looks at the console, to the back.
    box((0, -0.15, 0.13), (0.56, 1.5, 0.05), "dark")
    box((0, -0.15, 0.163), (0.5, 1.46, 0.014), "rubber", bevel=0.004)
    for y in (-0.88, 0.58):
        rod((-0.27, y, 0.135), (0.27, y, 0.135), 0.038, "rubber")
    for s in (-1, 1):
        beam((s * 0.33, -0.93, 0.14), (s * 0.33, 0.62, 0.14), 0.1, 0.09)
        box((s * 0.33, -0.2, 0.19), (0.07, 1.2, 0.012), "touch", bevel=0.004)
        beam((s * 0.38, 0.5, 0.06), (s * 0.38, 0.76, 1.2), 0.06, 0.09)
        bent([(s * 0.38, 0.75, 1.13), (s * 0.38, 0.2, 1.0), (s * 0.38, 0.12, 0.9)], 0.02, "steel", 0.05)
        roller((s * 0.38, 0.6, 1.095), (s * 0.38, 0.27, 1.017), 0.028, "rubber")
        feet((s * 0.33, -0.86), (s * 0.38, 0.52))
        beam((s * 0.33, -0.86, 0.02), (s * 0.33, -0.86, 0.12), 0.05, 0.05, "dark")
    box((0, 0.7, 0.17), (0.6, 0.32, 0.17), "frame", bevel=0.05, segments=5)
    box((0, 0.76, 1.17), (0.82, 0.14, 0.09), "frame", bevel=0.03, segments=4)
    console((0, 0.78, 1.33), 0.5, 0.3, -20)


def exercise_bike():
    for y in (-0.5, 0.5):
        rod((-0.27, y, 0.04), (0.27, y, 0.04), 0.035, "frame")
        for s in (-1, 1):
            roller((s * 0.25, y, 0.04), (s * 0.3, y, 0.04), 0.042, "rubber")
    beam((0, -0.5, 0.06), (0, 0.5, 0.06), 0.08, 0.05)
    flywheel((0, 0.2, 0.36), 0.27, 0.11)
    box((0, 0.0, 0.3), (0.1, 0.36, 0.3), "frame", bevel=0.045, segments=5)
    # The seat, behind the pedals.
    beam((0, -0.12, 0.2), (0, -0.3, 0.66), 0.07, 0.07)
    rod((0, -0.28, 0.6), (0, -0.345, 0.84), 0.022)
    pad((0, -0.37, 0.89), (0.25, 0.2, 0.08))
    pad((0, -0.22, 0.89), (0.12, 0.24, 0.07))
    # The cranks, half a turn apart.
    hub = Vector((0, -0.02, 0.36))
    for s in (-1, 1):
        at = hub + Vector((s * 0.09, 0, 0))
        end = at + Vector((s * 0.03, s * 0.12, s * -0.12))
        rod(at - Vector((s * 0.04, 0, 0)), at + Vector((s * 0.02, 0, 0)), 0.028)
        beam(at, end, 0.022, 0.032, "steel")
        box(end + Vector((s * 0.07, 0, 0)), (0.1, 0.13, 0.026), "rubber")
        box(end + Vector((s * 0.07, 0.02, 0.045)), (0.1, 0.035, 0.012), "touch", bevel=0.004)
    beam((0, 0.3, 0.4), (0, 0.4, 1.08), 0.07, 0.07)
    for s in (-1, 1):
        bent([(0, 0.39, 1.06), (s * 0.23, 0.36, 1.08), (s * 0.23, 0.12, 1.16)], 0.016)
        roller((s * 0.23, 0.27, 1.11), (s * 0.23, 0.12, 1.16), 0.023, "rubber")
    console((0, 0.4, 1.2), 0.28, 0.2, -25)


def elliptical():
    for y in (-0.72, 0.62):
        rod((-0.3, y, 0.04), (0.3, y, 0.04), 0.035, "frame")
        for s in (-1, 1):
            roller((s * 0.28, y, 0.04), (s * 0.33, y, 0.04), 0.042, "rubber")
    beam((0, -0.72, 0.06), (0, 0.62, 0.06), 0.09, 0.06)
    # The wheel is in the back, and swings both beams that the feet go on.
    wheel = Vector((0, -0.46, 0.36))
    flywheel(wheel, 0.27, 0.13)
    beam((0, 0.42, 0.06), (0, 0.5, 1.42), 0.08, 0.08)
    for s in (-1, 1):
        crank = wheel + Vector((s * 0.13, s * 0.1, s * 0.1))
        rod(wheel + Vector((s * 0.05, 0, 0)), wheel + Vector((s * 0.12, 0, 0)), 0.028)
        beam(wheel + Vector((s * 0.1, 0, 0)), crank, 0.024, 0.035, "steel")
        pivot = Vector((s * 0.2, 0.47, 0.98))
        low = pivot + Vector((0, s * -0.12, -0.66))
        rod((0, 0.47, 0.98), pivot + Vector((s * 0.025, 0, 0)), 0.024)
        beam(crank + Vector((s * 0.05, 0, 0)), low, 0.045, 0.055)
        middle = crank.lerp(low, 0.5) + Vector((s * 0.05, 0, 0.05))
        slope = Matrix.Rotation(math.atan2(low.z - crank.z, low.y - crank.y), 4, "X")
        box(middle, (0.17, 0.38, 0.03), "rubber", slope, bevel=0.012)
        box(middle + Vector((s * 0.08, 0, 0.025)), (0.014, 0.36, 0.05), "touch", slope, bevel=0.005)
        beam(low, pivot, 0.04, 0.05)
        high = pivot + Vector((0, s * 0.07, 0.42))
        bent([pivot, high, high + Vector((s * 0.03, -0.1, 0.28))], 0.017)
        roller(high + Vector((s * 0.005, -0.03, 0.06)), high + Vector((s * 0.03, -0.1, 0.28)), 0.025, "rubber")
    console((0, 0.47, 1.5), 0.3, 0.22, -25)


def rower():
    # The seat slides along the rail, towards the wheel in the back.
    rail = lambda y: 0.3 + (y + 1.1) * 0.05
    beam((0, -1.1, rail(-1.1)), (0, 0.42, rail(0.42)), 0.07, 0.09)
    beam((0, -1.06, rail(-1.06) + 0.05), (0, 0.2, rail(0.2) + 0.05), 0.03, 0.014, "steel")
    beam((0, -1.0, 0.3), (0, -1.05, 0.05), 0.06, 0.05)
    rod((-0.22, -1.05, 0.04), (0.22, -1.05, 0.04), 0.028, "frame")
    pad((0, -0.45, rail(-0.45) + 0.14), (0.33, 0.25, 0.07))
    box((0, -0.45, rail(-0.45) + 0.07), (0.13, 0.2, 0.06), "dark")
    wheel = Vector((0, 0.86, 0.47))
    flywheel(wheel, 0.27, 0.16)
    beam((0, 0.38, rail(0.38)), (0, 0.72, 0.46), 0.08, 0.1)
    for s in (-1, 1):
        beam((s * 0.03, 0.72, 0.4), (s * 0.26, 0.6, 0.03), 0.05, 0.05)
        beam((s * 0.03, 0.95, 0.35), (s * 0.24, 1.1, 0.03), 0.05, 0.05)
        feet((s * 0.26, 0.6), (s * 0.24, 1.1))
        slope = tilt(48)
        box((s * 0.12, 0.3, 0.42), (0.12, 0.32, 0.028), "rubber", slope, bevel=0.012)
        box((s * 0.12, 0.3, 0.45), (0.14, 0.05, 0.025), "touch", slope, bevel=0.005)
    # The handle rests in front of the wheel, on its chain.
    grip = Vector((0, 0.42, 0.66))
    cable(grip, wheel + Vector((0, -0.2, 0.12)))
    rod(grip - Vector((0.24, 0, 0)), grip + Vector((0.24, 0, 0)), 0.013)
    for s in (-1, 1):
        roller(grip + Vector((s * 0.06, 0, 0)), grip + Vector((s * 0.24, 0, 0)), 0.02, "touch")
        beam((s * 0.05, 0.62, 0.5), (s * 0.05, 0.43, 0.645), 0.02, 0.03)
    bent([(0, 0.8, 0.7), (0, 0.72, 0.98), (0, 0.6, 1.02)], 0.017, "dark")
    console((0, 0.58, 1.05), 0.24, 0.18, -15)


def from_set(model):
    def build():
        path = os.path.join(tempfile.gettempdir(), model + ".glb")
        if not os.path.exists(path):
            urllib.request.urlretrieve(SET + model + ".glb", path)
        bpy.ops.import_scene.gltf(filepath=path)
    return build


def bench_press():
    """A flat competition bench with the loaded bar resting on its hooks."""
    pad((0, -0.23, 0.405), (0.33, 1.32, 0.095))
    beam((0, -0.79, 0.30), (0, 0.31, 0.30), 0.09, 0.085)
    beam((0, -0.79, 0.06), (0, -0.79, 0.31), 0.09, 0.085)
    beam((-0.26, -0.79, 0.055), (0.26, -0.79, 0.055))
    beam((-0.55, 0.31, 0.30), (0.55, 0.31, 0.30), 0.09, 0.085)
    rod((-0.68, 0.20, 1.05), (0.68, 0.20, 1.05), 0.019)
    for s in (-1, 1):
        x = s * 0.55
        feet((x, 0.55), (x, -0.16), (s * 0.22, -0.79))
        beam((x, 0.60, 0.06), (x, -0.21, 0.06), 0.09, 0.075)
        beam((x, 0.31, 0.06), (x, 0.31, 1.19), 0.085, 0.085)
        beam((x, -0.16, 0.085), (x, 0.31, 0.48), 0.06, 0.06)
        box((x, 0.31, 1.19), (0.09, 0.09, 0.025), "rubber")
        box((x, 0.22, 1.01), (0.09, 0.18, 0.045), "dark")
        box((x, 0.14, 1.04), (0.09, 0.025, 0.07), "dark")
        rod((s * 0.65, 0.20, 1.05), (s * 1.1, 0.20, 1.05), 0.025)
        plate((s * 0.73, 0.20, 1.05), t=0.075, mat="dark")
        plate((s * 0.81, 0.20, 1.05), t=0.075)
        rod((s * 0.85, 0.20, 1.05), (s * 0.90, 0.20, 1.05), 0.048, "touch")


def barbell():
    """The set only has it on the power rack, so it comes off and goes to the floor with a loose plate."""
    from_set("power-rack")()
    places = {
        "Barbell": Matrix.Translation((0, 0, 0.225)),
        "Plate_3": Matrix.Translation((0.05, -0.62, 0.025)) @ Matrix.Rotation(math.pi / 2, 4, "Y"),
    }
    for obj in list(bpy.context.scene.objects):
        if obj.name in places:
            obj.parent = None
            obj.matrix_world = places[obj.name]
        else:
            bpy.data.objects.remove(obj)


# Where the camera stands: degrees around, and up.
EQUIPMENT = {
    "dumbbells": (from_set("dumbbell-rack"), -30, 14),
    "barbell": (barbell, -40, 18),
    "bench": (from_set("adjustable-bench"), -45, 14),
    "bench_press": (bench_press, -36, 19),
    "rack": (from_set("power-rack"), -32, 10),
    "pull_up_bar": (pull_up_bar, -30, 6),
    "lat_pulldown": (from_set("lat-pulldown"), -40, 10),
    "crossover": (from_set("cable-crossover"), -22, 8),
    "leg_press": (from_set("leg-press"), -45, 14),
    "leg_extension": (leg_extension, -40, 14),
    "leg_curl": (leg_curl, -56, 16),
    "treadmill": (treadmill, -48, 14),
    "exercise_bike": (exercise_bike, -58, 12),
    "elliptical": (elliptical, -55, 12),
    "rower": (rower, -58, 16),
}


# ---- studio ----

def light(name, at, look, size, power, color):
    data = bpy.data.lights.new(name, "AREA")
    data.size, data.energy, data.color = size, power, color
    obj = bpy.data.objects.new(name, data)
    bpy.context.collection.objects.link(obj)
    obj.matrix_world = Matrix.Translation(at) @ along(look, at)


def export(name):
    """Leaves only what the app needs: small textures and packed geometry."""
    os.makedirs(MODELS, exist_ok=True)
    raw = os.path.join(tempfile.gettempdir(), f"{name}-raw.glb")
    bpy.ops.export_scene.gltf(filepath=raw, export_apply=True, export_animations=False)
    subprocess.run(
        ["bunx", "@gltf-transform/cli@4", "optimize", raw, os.path.join(MODELS, name + ".glb"),
         "--compress", "meshopt", "--texture-size", "256", "--texture-compress", "false", "--simplify", "false"],
        check=True, stdout=subprocess.DEVNULL,
    )
    os.remove(raw)


def fade_floor(picture):
    """Lets the shadow run out before the edge of the picture, without touching the equipment."""
    alpha = np.asarray(picture.getchannel("A"), dtype=float) / 255
    ramp = np.clip(np.minimum(np.arange(SIZE), np.arange(SIZE)[::-1]) / (SIZE * 0.16), 0, 1)
    ramp = ramp * ramp * (3 - 2 * ramp)
    solid = np.clip((alpha - 0.72) / 0.2, 0, 1)
    alpha *= np.maximum(np.outer(ramp, ramp), solid)
    picture.putalpha(Image.fromarray((alpha * 255).astype("uint8")))
    return picture


def render(name, build, around, up):
    global M
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    M = materials()
    build()
    bpy.context.view_layer.update()
    # The exercise card needs only a still. The adjustable bench has its own model in the gym.
    if name != "bench_press":
        export(name)

    graph = bpy.context.evaluated_depsgraph_get()
    corners = [
        obj.matrix_world @ Vector(corner)
        for obj in (o.evaluated_get(graph) for o in scene.objects) for corner in obj.bound_box
    ]
    low = Vector(min(c[i] for c in corners) for i in range(3))
    high = Vector(max(c[i] for c in corners) for i in range(3))
    middle, reach = (low + high) / 2, (high - low).length

    a, u = math.radians(around), math.radians(up)
    way = Vector((math.sin(a) * math.cos(u), -math.cos(a) * math.cos(u), math.sin(u)))
    data = bpy.data.cameras.new("camera")
    data.lens = 70
    camera = bpy.data.objects.new("camera", data)
    scene.collection.objects.link(camera)
    camera.matrix_world = Matrix.Translation(middle + way * reach * 3) @ along((0, 0, 0), way)
    scene.camera = camera
    scene.render.resolution_x = scene.render.resolution_y = SIZE
    bpy.context.view_layer.update()
    at, _ = camera.camera_fit_coords(graph, [x for c in corners for x in c])
    camera.location = middle + (at - middle) * 1.07

    # The sun is low on the left and warm. The sky fills in from the right, and from behind on the edges.
    k = reach * reach
    light("sun", middle + Vector((-1.1, -0.9, 0.9)) * reach, middle, reach * 0.7, 26 * k, (1.0, 0.80, 0.62))
    light("sky", middle + Vector((1.3, -0.8, 0.5)) * reach, middle, reach * 1.4, 10 * k, (0.80, 0.78, 1.0))
    light("edge", middle + Vector((0.6, 1.2, 1.0)) * reach, middle, reach * 0.8, 34 * k, (1.0, 0.66, 0.50))
    light("top", middle + Vector((0, 0, 1.4)) * reach, middle, reach, 9 * k, (1.0, 0.93, 0.88))
    world = bpy.data.worlds.new("world")
    world.use_nodes = True
    world.node_tree.nodes["Background"].inputs["Color"].default_value = (0.30, 0.20, 0.24, 1)
    world.node_tree.nodes["Background"].inputs["Strength"].default_value = 0.8
    scene.world = world

    bpy.ops.mesh.primitive_plane_add(size=reach * 12)
    bpy.context.object.is_shadow_catcher = True

    scene.render.engine = "CYCLES"
    scene.cycles.samples, scene.cycles.use_denoising = SAMPLES, True
    scene.cycles.max_bounces = 6
    scene.render.film_transparent = True
    scene.view_settings.view_transform = "AgX"
    scene.view_settings.look = "AgX - Medium High Contrast"
    scene.view_settings.exposure = 0.0
    scene.render.image_settings.file_format = "PNG"
    scene.render.image_settings.color_mode = "RGBA"
    png = os.path.join(tempfile.gettempdir(), name + ".png")
    scene.render.filepath = png
    bpy.ops.render.render(write_still=True)
    os.makedirs(STILLS, exist_ok=True)
    still = Image.open(png)
    fade_floor(still).save(os.path.join(STILLS, f"gym_{name}.webp"), quality=86, method=6)
    os.remove(png)


for name in sys.argv[1:] or EQUIPMENT:
    render(name, *EQUIPMENT[name])
