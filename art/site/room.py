"""The gym of the site, rendered with Blender (pip install bpy). See art/site/README.md.

room.py VIEW MODE [items], where VIEW is wide, tall, hero or low, and MODE is preview, final, layers or feet.
"""
import bpy, math, sys, os, json
import numpy as np
from mathutils import Matrix, Vector, Euler
VIEW, MODE = sys.argv[1], sys.argv[2]
ONLY = sys.argv[3].split(',') if len(sys.argv) > 3 else None
HERE = os.path.dirname(os.path.abspath(__file__)); OUT = f'{HERE}/out/{VIEW}'; os.makedirs(OUT, exist_ok=True)
D = dict
VIEWS = {
 'wide': D(res=(2000, 1000), pct=45, cam=(0, -12.4, 3.55), look=(0, 1.0, 1.42), lens=35, room=(13.2, 9.4, 4.5), oak=2.05, places={
   'rack': (-4.85, 3.3, 0), 'pull_up_bar': (-2.45, 3.5, 0), 'dumbbells': (0.05, 3.7, 0), 'lat_pulldown': (2.05, 3.3, 0), 'crossover': (4.75, 3.7, 0),
   'barbell': (-3.95, 0.6, 0), 'bench': (-1.45, 0.55, 35), 'leg_press': (1.05, 0.75, 32), 'leg_extension': (3.2, 0.6, 25), 'leg_curl': (5.15, 0.6, 32),
   'treadmill': (-4.75, -2.2, 38), 'exercise_bike': (-2.5, -2.2, 48), 'rower': (0.1, -2.5, 80), 'elliptical': (3.3, -2.2, 48)}),
 'tall': D(res=(1080, 1218), pct=50, cam=(0, -11.6, 8.9), look=(0, 0.62, 0.62), lens=39, room=(8.4, 13.4, 8.6), oak=4.0, places={
   'rack': (-2.65, 5.4, 0), 'crossover': (1.75, 5.6, 0), 'pull_up_bar': (-3.0, 3.0, 0), 'dumbbells': (-0.35, 2.9, 0), 'lat_pulldown': (2.8, 2.7, -20),
   'barbell': (-2.55, 0.9, 0), 'bench': (0.0, 0.8, 35), 'leg_press': (2.6, 0.4, 25),
   'leg_extension': (-2.95, -1.45, 25), 'leg_curl': (-0.35, -1.6, 32), 'rower': (2.45, -2.1, 70),
   'treadmill': (-2.75, -4.3, 30), 'exercise_bike': (0.0, -4.2, 45), 'elliptical': (2.7, -4.5, 45)}),
 'low': D(res=(2000, 1250), pct=40, cam=(-.6, -4.6, .82), shift=.055, lens=33, room=(13.2, 9.4, 4.5), oak=2.05, focus=(3.0, 1.6), places={
   'barbell': (-1.75, -1.5, 14), 'bench': (2.35, -.9, -38), 'rack': (3.6, 2.9, 0), 'leg_press': (-.15, 2.5, 30)}),
 'hero': D(res=(2000, 1250), pct=40, cam=(0.1, -5.6, 1.5), shift=-.012, lens=31, room=(13.2, 9.4, 4.5), oak=2.05, focus=(3.2, 2.2), places={
   'rack': (4.75, 3.1, 0), 'dumbbells': (1.35, 3.75, 0), 'bench': (4.35, 0.5, 40)}),
}
V = VIEWS[VIEW]
bpy.ops.wm.read_factory_settings(use_empty=True)
S = bpy.context.scene
W, L, H = V['room']

# ---- neutral equipment: everything gray but the upholstery, which is pure red so that it can be told apart later ----
def neutral(image):
    if image.get('done') or not image.size[0]: return
    image['done'] = 1
    if 'normal' in image.name or 'Roughness' in image.name: return
    px = np.empty(image.size[0] * image.size[1] * 4, np.float32); image.pixels.foreach_get(px); px = px.reshape(-1, 4)
    r, g, b = px[:, 0].copy(), px[:, 1].copy(), px[:, 2].copy()
    top, low = np.maximum(np.maximum(r, g), b), np.minimum(np.minimum(r, g), b)
    sat = (top - low) / np.maximum(top, 1e-3)
    gray = r * .3 + g * .59 + b * .11
    name = image.name.split('.')[0]
    plates = name in ('rred', 'ryellow', 'rblue', 'rgreen')
    label = name.startswith('p') and name[1:3].isdigit()
    red = (r == top) & (sat > .5) & (g < r * .45) & (b < r * .45) & (r > .2)
    if name == 'strong': red[:] = True; r[:] = .72
    out = np.stack([gray] * 3, 1)
    if plates: out = np.stack([.135 + (gray - gray.mean()) * .4] * 3, 1)
    elif label: out = np.where((sat > .4)[:, None], .135, np.stack([gray] * 3, 1) * .9)
    else: out[red] = np.stack([np.clip(r[red] * 1.12, .55, .92), np.zeros(red.sum()), np.zeros(red.sum())], 1)
    px[:, :3] = np.clip(out, 0, 1); image.pixels.foreach_set(px.ravel()); image.update()

def load(name):
    before = set(bpy.data.objects)
    bpy.ops.import_scene.gltf(filepath=f'{HERE}/glb/{name}.glb')
    new = [o for o in bpy.data.objects if o not in before]
    for image in bpy.data.images: neutral(image)
    for m in {s.material for o in new for s in o.material_slots if s.material}:
        for n in m.node_tree.nodes:
            if n.type == 'BSDF_PRINCIPLED':
                c = n.inputs['Base Color']
                if not c.is_linked:
                    r, g, b, _ = c.default_value
                    c.default_value = (.62, 0, 0, 1) if r > .3 and g < .1 else (*[r * .3 + g * .59 + b * .11] * 3, 1)
    root = bpy.data.objects.new(name, None); S.collection.objects.link(root)
    for o in new:
        if o.parent is None: o.parent = root
    x, y, turn = V['places'][name]
    root.location = (x, y, 0); root.rotation_euler = (0, 0, math.radians(turn))
    return [o for o in new if o.type == 'MESH']

def mat(name, color, rough, metal=0):
    m = bpy.data.materials.new(name); m.use_nodes = True
    p = m.node_tree.nodes['Principled BSDF']; p.inputs['Base Color'].default_value = (*color, 1); p.inputs['Roughness'].default_value = rough; p.inputs['Metallic'].default_value = metal
    return m, m.node_tree, p
def cube(c, s, m, bevel=0):
    bpy.ops.mesh.primitive_cube_add(size=1, location=c); o = bpy.context.object; o.scale = s; o.data.materials.append(m)
    if bevel:
        bpy.ops.object.transform_apply(location=False, rotation=False); b = o.modifiers.new('b', 'BEVEL'); b.width = bevel; b.segments = 3
    ROOM.append(o); return o
ROOM = []

# floor: rubber tiles, one meter each, with a fine fleck
floor, t, p = mat('floor', (.05, .05, .052), .72)
N, K = t.nodes, t.links
geo = N.new('ShaderNodeNewGeometry')
fleck = N.new('ShaderNodeTexVoronoi'); fleck.inputs['Scale'].default_value = 85; K.new(geo.outputs['Position'], fleck.inputs['Vector'])
ramp = N.new('ShaderNodeValToRGB'); ramp.color_ramp.interpolation = 'CONSTANT'
ramp.color_ramp.elements[0].color = (.058, .058, .060, 1); e = ramp.color_ramp.elements[1]; e.position = .9; e.color = (.15, .15, .152, 1)
sep = N.new('ShaderNodeSeparateColor'); K.new(fleck.outputs['Color'], sep.inputs[0]); K.new(sep.outputs[0], ramp.inputs[0])
brick = N.new('ShaderNodeTexBrick'); brick.offset = 0; brick.inputs['Scale'].default_value = 1; brick.inputs['Mortar Size'].default_value = .0035
brick.inputs['Brick Width'].default_value = 1; brick.inputs['Row Height'].default_value = 1; brick.inputs['Mortar Smooth'].default_value = 0
K.new(geo.outputs['Position'], brick.inputs['Vector']); K.new(ramp.outputs[0], brick.inputs['Color1']); K.new(ramp.outputs[0], brick.inputs['Color2']); brick.inputs['Mortar'].default_value = (.016, .016, .016, 1)
K.new(brick.outputs[0], p.inputs['Base Color'])
cube((0, 0, -.05), (W, L + 6, .1), floor)

# oak boards along the back
oak, t, p = mat('oak', (.3, .19, .1), .46); N, K = t.nodes, t.links
geo = N.new('ShaderNodeNewGeometry'); br = N.new('ShaderNodeTexBrick'); br.offset = .37; br.inputs['Scale'].default_value = 1; br.inputs['Brick Width'].default_value = 1.9; br.inputs['Row Height'].default_value = .14; br.inputs['Mortar Size'].default_value = .0016
br.inputs['Color1'].default_value = (.36, .235, .135, 1); br.inputs['Color2'].default_value = (.27, .168, .092, 1); br.inputs['Mortar'].default_value = (.06, .035, .02, 1)
st = N.new('ShaderNodeMapping'); st.inputs['Scale'].default_value = (1.1, 22, 1); no = N.new('ShaderNodeTexNoise'); no.inputs['Scale'].default_value = 2.2; no.inputs['Detail'].default_value = 8
mr = N.new('ShaderNodeMapRange'); mr.inputs['To Min'].default_value = .72; mr.inputs['To Max'].default_value = 1.25
mu = N.new('ShaderNodeMix'); mu.data_type = 'RGBA'; mu.blend_type = 'MULTIPLY'; mu.inputs[0].default_value = 1
K.new(geo.outputs['Position'], br.inputs['Vector']); K.new(geo.outputs['Position'], st.inputs[0]); K.new(st.outputs[0], no.inputs['Vector']); K.new(no.outputs[0], mr.inputs['Value']); K.new(br.outputs[0], mu.inputs[6]); K.new(mr.outputs[0], mu.inputs[7]); K.new(mu.outputs[2], p.inputs['Base Color'])
cube((0, (V['oak'] + L / 2) / 2, 0), (W, L / 2 - V['oak'], .008), oak)
cube((0, V['oak'], .001), (W, .02, .012), mat('strip', (.3, .3, .3), .35, 1)[0])

# walls: troweled plaster
def plaster(name, tone):
    m, t, p = mat(name, tone, .92); N, K = t.nodes, t.links
    geo = N.new('ShaderNodeNewGeometry'); n = N.new('ShaderNodeTexNoise'); n.inputs['Scale'].default_value = .9; n.inputs['Detail'].default_value = 7; n.inputs['Roughness'].default_value = .62
    r = N.new('ShaderNodeMapRange'); r.inputs['To Min'].default_value = .86; r.inputs['To Max'].default_value = 1.12
    mul = N.new('ShaderNodeMix'); mul.data_type = 'RGBA'; mul.blend_type = 'MULTIPLY'; mul.inputs[0].default_value = 1; mul.inputs[6].default_value = (*tone, 1)
    K.new(geo.outputs['Position'], n.inputs['Vector']); K.new(n.outputs[0], r.inputs['Value']); K.new(r.outputs[0], mul.inputs[7]); K.new(mul.outputs[2], p.inputs['Base Color'])
    b = N.new('ShaderNodeBump'); b.inputs['Strength'].default_value = .08; K.new(n.outputs[0], b.inputs['Height']); K.new(b.outputs[0], p.inputs['Normal'])
    return m
wall = plaster('wall', (.56, .55, .53)); ceil, _, _ = mat('ceil', (.62, .62, .61), .95); black, _, _ = mat('black', (.018, .018, .019), .45)
back = L / 2
cube((0, back + .1, H / 2), (W + .4, .2, H), wall); cube((W / 2 + .1, 0, H / 2), (.2, L + 6, H), wall)
cube((0, 0, H + .05), (W + .4, L + 6, .1), ceil)
cube((0, back - .012, .05), (W, .024, .1), black); cube((W / 2 - .012, 0, .05), (.024, L + 6, .1), black)
# left wall: piers between tall windows
n = 4 if L < 11 else 5; bay = (L + 1.2) / n
for i in range(n + 1): cube((-W / 2 - .15, back - i * bay, H / 2), (.3, .42, H), wall)
cube((-W / 2 - .15, 0, H - .2), (.3, L + 6, .4), wall); cube((-W / 2 - .15, 0, .06), (.3, L + 6, .12), wall)
for i in range(n):
    m = back - (i + .5) * bay
    for z in (.14, H * .62, H - .42): cube((-W / 2 - .12, m, z), (.05, bay - .4, .045), black)
    for k in (-1, 0, 1): cube((-W / 2 - .12, m + k * (bay - .44) / 2, H / 2), (.05, .045, H - .5), black)
cube((-W / 2 - .15, back - n * bay - 3, H / 2), (.3, 6, H), wall)
# lines of light in the ceiling
lamp = bpy.data.materials.new('lamp'); lamp.use_nodes = True; lamp.node_tree.nodes.clear()
em = lamp.node_tree.nodes.new('ShaderNodeEmission'); em.inputs[0].default_value = (1, .96, .9, 1); em.inputs[1].default_value = 9; ou = lamp.node_tree.nodes.new('ShaderNodeOutputMaterial'); lamp.node_tree.links.new(em.outputs[0], ou.inputs[0])
for x in ((-W * .3, 0, W * .3) if W > 10 else (-W * .24, W * .24)): cube((x, -.3, H - .012), (.07, L - 1.6, .02), lamp)

# daylight
sun = bpy.data.objects.new('sun', bpy.data.lights.new('sun', 'SUN')); S.collection.objects.link(sun)
sun.data.energy, sun.data.angle, sun.data.color = 4.6, math.radians(1.6), (1, .93, .84)
sun.rotation_euler = Vector((-1, -.42, .72)).to_track_quat('Z', 'Y').to_euler()
a = bpy.data.objects.new('sky', bpy.data.lights.new('sky', 'AREA')); S.collection.objects.link(a)
a.data.shape = 'RECTANGLE'; a.data.size, a.data.size_y, a.data.energy, a.data.color = L, H, 60 * H * L / 4, (.93, .97, 1)
a.location = (-W / 2 - .6, 0, H * .55); a.rotation_euler = (0, math.radians(-90), 0)
f = bpy.data.objects.new('fill', bpy.data.lights.new('fill', 'AREA')); S.collection.objects.link(f)
f.data.size, f.data.energy = 9, 700; f.location = (1, -L / 2 - 5, 5); f.rotation_euler = (math.radians(62), 0, 0)
for l in (a, f): l.visible_camera = False
world = bpy.data.worlds.new('w'); world.use_nodes = True; S.world = world
world.node_tree.nodes['Background'].inputs[0].default_value = (.92, .96, 1, 1); world.node_tree.nodes['Background'].inputs[1].default_value = .55

cam = bpy.data.objects.new('cam', bpy.data.cameras.new('cam')); S.collection.objects.link(cam); S.camera = cam
cam.data.lens = V['lens']; cam.location = V['cam']
if 'focus' in V: cam.data.dof.use_dof = True; cam.data.dof.focus_distance, cam.data.dof.aperture_fstop = V['focus'][0], V['focus'][1] / 1
if 'shift' in V: cam.rotation_euler = (math.pi / 2, 0, 0); cam.data.shift_y = V['shift']
else: cam.rotation_euler = (Vector(V['cam']) - Vector(V['look'])).to_track_quat('Z', 'Y').to_euler()
S.render.resolution_x, S.render.resolution_y = V['res']
S.render.engine = 'CYCLES'; S.cycles.use_denoising = True; S.cycles.denoiser = 'OPENIMAGEDENOISE'; S.cycles.max_bounces = 6; S.cycles.diffuse_bounces = 4
S.render.use_persistent_data = True; S.cycles.seed = 3; S.cycles.use_adaptive_sampling = True; S.cycles.adaptive_threshold = .02
S.view_settings.view_transform = 'Raw'
S.render.image_settings.file_format = 'OPEN_EXR'; S.render.image_settings.color_mode = 'RGBA'; S.render.image_settings.color_depth = '16'
items = {n: load(n) for n in V['places'] if MODE != 'empty'}

def shoot(name, samples):
    S.cycles.samples = samples; S.render.filepath = f'{OUT}/{name}.exr'; bpy.ops.render.render(write_still=True)
if MODE == 'feet':
    from bpy_extras.object_utils import world_to_camera_view as project
    bpy.context.view_layer.update(); feet = {}
    for n, meshes in items.items():
        pts = [o.matrix_world @ v.co for o in meshes for v in list(o.data.vertices)[::5]]
        c = Vector(((min(p.x for p in pts) + max(p.x for p in pts)) / 2, (min(p.y for p in pts) + max(p.y for p in pts)) / 2, 0)); q = project(S, cam, c)
        feet[n] = [round(q.x * 100, 2), round((1 - q.y) * 100, 2), round(V['places'][n][1], 2)]
    json.dump(feet, open(f'{OUT}/feet.json', 'w')); sys.exit()
if MODE == 'final': shoot('final', 80)
elif MODE in ('preview', 'empty'):
    S.render.resolution_percentage = V['pct']; shoot(MODE, 48)
else:
    from bpy_extras.object_utils import world_to_camera_view as project
    everything = [o for m in items.values() for o in m]
    def hide(o, v): o.hide_render = v
    for o in everything: hide(o, True)
    if not ONLY: shoot('room', 88)
    boxes = json.load(open(f'{OUT}/boxes.json')) if os.path.exists(f'{OUT}/boxes.json') else {}
    for name in ONLY or items:
        meshes = items[name]
        pts = [project(S, cam, o.matrix_world @ v.co) for o in meshes for v in list(o.data.vertices)[::3]]
        x0, x1, y0, y1 = min(p.x for p in pts), max(p.x for p in pts), min(p.y for p in pts), max(p.y for p in pts)
        boxes[name] = [x0, 1 - y1, x1, 1 - y0]
        for o in meshes: hide(o, False)
        S.render.use_border = True; S.render.use_crop_to_border = False
        def border(l, r, b, t): S.render.border_min_x, S.render.border_max_x, S.render.border_min_y, S.render.border_max_y = max(0, x0 - l), min(1, x1 + r), max(0, y0 - b), min(1, y1 + t)
        border(.005, .005, .01, .01)
        S.render.film_transparent = True
        for o in ROOM: o.visible_camera = False
        shoot('item_' + name, 52)
        S.render.film_transparent = False
        for o in ROOM: o.visible_camera = True
        for o in meshes: o.visible_camera = False
        border(.06, .11, .05, .02); S.render.resolution_percentage = 50; shoot('shade_' + name, 56); S.render.resolution_percentage = 100
        for o in meshes: o.visible_camera = True; hide(o, True)
        json.dump(boxes, open(f'{OUT}/boxes.json', 'w'))
