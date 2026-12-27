"""Turns the renders into the site's layers."""
import sys, os, json, glob
import numpy as np
from PIL import Image
from light import read, tone
HERE = os.path.dirname(os.path.abspath(__file__)); WEB = HERE + '/../../server/web/'; OUT = WEB + 'assets/'; E = 1.2
def smooth(x, a, b): t = np.clip((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t)
def to8(x): return (np.clip(x, 0, 1) * 255 + .5).astype('uint8')
def split(a):
    """The upholstery is the only thing that sends back red and no green."""
    r, g = a[..., 0], a[..., 1]
    share = 1 - smooth(g / np.maximum(r, 1e-4), .3, .62)
    red = np.maximum(r - g, 0) * share
    base = a[..., :3].copy(); base[..., 0] = r - red; base[..., 2] = np.minimum(base[..., 2], np.maximum(base[..., 0], g) * 1.3)
    return base, red
def cut(a, pad=2):
    ys, xs = np.where(a > .004); return max(0, xs.min() - pad), max(0, ys.min() - pad), min(a.shape[1], xs.max() + pad), min(a.shape[0], ys.max() + pad)
def save(arr, path, q): Image.fromarray(arr).save(path, quality=q, method=6, alpha_quality=90); return os.path.getsize(path)
layout = json.load(open(WEB + 'layers.json')) if os.path.exists(WEB + 'layers.json') else {}
E0 = E
for view in sys.argv[1:]:
    E = E0; d = f'{HERE}/out/{view}/'
    if view in ('hero', 'low'):
        E = 1.35; a = read(d + "final.exr"); base, red = split(a)
        save(to8(tone(base, E)), OUT + view + '.webp', 82)
        t = tone(red * .95, E); save(np.dstack([np.zeros_like(a[..., :3], dtype='uint8'), to8(t)]), OUT + view + '-tint.webp', 80); continue
    room = read(d + 'room.exr')[..., :3]; H, W = room.shape[:2]; size = save(to8(tone(room, E)), OUT + f'{view}-room.webp', 82)
    order = []; q = room[:H // 2 * 2, :W // 2 * 2].reshape(H // 2, 2, W // 2, 2, 3).mean((1, 3)); half = np.repeat(np.repeat(q, 2, 0), 2, 1)
    for f in sorted(glob.glob(d + 'item_*.exr')):
        n = os.path.basename(f)[5:-4]; a = read(f); al = np.clip(a[..., 3], 0, 1); c = a[..., :3] / np.maximum(al, 1e-3)[..., None]
        base, red = split(np.dstack([c, al])); x0, y0, x1, y1 = cut(al)
        px = np.dstack([to8(tone(base, E)), to8(al)])[y0:y1, x0:x1]; size += save(px, OUT + f'{view}-{n}-item.webp', 82)
        t = to8(tone(red * .95, E) * al)[y0:y1, x0:x1]; size += save(np.dstack([np.zeros((*t.shape, 3), 'uint8'), t]), OUT + f'{view}-{n}-tint.webp', 80)
        s = read(d + f'shade_{n}.exr'); s = np.repeat(np.repeat(s, 2, 0), 2, 1)[:H, :W]; seen = s[..., 3] > .5
        k = tone(s[..., :3], E).mean(-1) / np.maximum(tone(half, E).mean(-1), .02); dark = np.where(seen, np.clip(1 - k, 0, .92), 0)
        ys, xs = np.where(seen); bx = xs.min(), ys.min(), xs.max(), ys.max()
        yy, xx = np.mgrid[0:H, 0:W]; m = 26
        edge = np.minimum.reduce([np.where(bx[0] > 0, xx - bx[0], 1e4), np.where(bx[2] < W - 1, bx[2] - xx, 1e4), np.where(bx[1] > 0, yy - bx[1], 1e4), np.where(bx[3] < H - 1, bx[3] - yy, 1e4)])
        dark = np.maximum(dark - .012, 0) * np.clip(edge / m, 0, 1)
        sx0, sy0, sx1, sy1 = cut(np.where(dark > .02, 1, 0)); im = Image.fromarray(to8(dark)[sy0:sy1, sx0:sx1]); im = im.resize((max(1, im.width // 2), max(1, im.height // 2)), Image.LANCZOS); g = np.asarray(im)
        size += save(np.dstack([np.zeros((*g.shape, 3), 'uint8'), g]), OUT + f'{view}-{n}-shade.webp', 60)
        pc = lambda x0, y0, x1, y1: [round(x0 / W * 100, 3), round(y0 / H * 100, 3), round((x1 - x0) / W * 100, 3), round((y1 - y0) / H * 100, 3)]
        order.append(dict(model=n, item=pc(x0, y0, x1, y1), shade=pc(sx0, sy0, sx1, sy1)))
    feet = json.load(open(d + 'feet.json')); order = [dict(o, spot=feet[o['model']][:2]) for o in sorted(order, key=lambda o: -feet[o['model']][2])]
    layout[view] = dict(ratio=round(W / H, 4), items=order); print(view, len(order), size // 1024, 'KB')
json.dump(layout, open(WEB + 'layers.json', 'w'))
