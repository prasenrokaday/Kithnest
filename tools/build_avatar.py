"""Builds Kithnest's 3D avatar parts (static GLBs) from the Quaternius CC0 packs."""
import sys, os, io, json, struct
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np
from PIL import Image
from gl import G

SRC = sys.argv[2] if len(sys.argv) > 2 else '/mnt/user-data/uploads/kithnest-3d/'  # folder holding the two unzipped Quaternius packs
OUT = sys.argv[1]
os.makedirs(OUT, exist_ok=True)
UBC = SRC + 'Universal Base Characters[Standard]/Universal Base Characters[Standard]/'
MCO = SRC + 'Modular Character Outfits - Fantasy[Standard]/Modular Character Outfits - Fantasy[Standard]/'
BODY = UBC + 'Base Characters/Godot - UE/'
HAIR = UBC + 'Hairstyles/Rigged to Head Bone/glTF (Godot -Unreal)/'
OUTF = MCO + 'Exports/glTF (Godot-Unreal)/Outfits/'
PARTS = MCO + 'Exports/glTF (Godot-Unreal)/Modular Parts/'

LIGHT_SKIN = np.array([246, 214, 190], np.float32)  # lightest tone; the app darkens it with a colour factor
_img_cache = {}

def tex(path, size, kind, q=85):
    key = (path, size, kind)
    if key in _img_cache: return _img_cache[key]
    im = Image.open(path).convert('RGB')
    if kind == 'skin':
        a = np.asarray(im, np.float32)
        mean = a.reshape(-1, 3).mean(0)
        a = np.clip(a / mean * LIGHT_SKIN, 0, 255).astype(np.uint8)
        im = Image.fromarray(a)
    elif kind == 'hair':
        g = np.asarray(im.convert('L'), np.float32)
        g = np.clip(g / g.mean() * 200, 0, 255).astype(np.uint8)  # light grey, tinted in the app
        im = Image.fromarray(g).convert('RGB')
    im = im.resize((size, size), Image.LANCZOS)
    buf = io.BytesIO(); im.save(buf, 'JPEG', quality=q, optimize=True)
    _img_cache[key] = buf.getvalue()
    return _img_cache[key]

class GLB:
    def __init__(self):
        self.bin = bytearray(); self.j = {'asset': {'version': '2.0', 'generator': 'kithnest-avatar-build'},
            'scene': 0, 'scenes': [{'nodes': []}], 'nodes': [], 'meshes': [], 'materials': [],
            'textures': [], 'images': [], 'samplers': [{'magFilter': 9729, 'minFilter': 9987, 'wrapS': 10497, 'wrapT': 10497}],
            'accessors': [], 'bufferViews': [], 'buffers': []}
        self.mats = {}; self.imgs = {}
    def view(self, data, target=None):
        while len(self.bin) % 4: self.bin.append(0)
        v = {'buffer': 0, 'byteOffset': len(self.bin), 'byteLength': len(data)}
        if target: v['target'] = target
        self.bin += data; self.j['bufferViews'].append(v); return len(self.j['bufferViews']) - 1
    def accessor(self, arr, typ, target):
        arr = np.ascontiguousarray(arr)
        ct = {np.float32: 5126, np.uint32: 5125, np.uint16: 5123}[arr.dtype.type]
        a = {'bufferView': self.view(arr.tobytes(), target), 'componentType': ct, 'count': len(arr), 'type': typ}
        if typ == 'VEC3' and arr.dtype == np.float32: a['min'] = arr.min(0).tolist(); a['max'] = arr.max(0).tolist()
        self.j['accessors'].append(a); return len(self.j['accessors']) - 1
    def image(self, data):
        if data in self.imgs: return self.imgs[data]
        self.j['images'].append({'bufferView': self.view(data), 'mimeType': 'image/jpeg'})
        self.j['textures'].append({'sampler': 0, 'source': len(self.j['images']) - 1})
        self.imgs[data] = len(self.j['textures']) - 1; return self.imgs[data]
    def material(self, name, base, normal=None, mr=None, rough=0.8):
        if name in self.mats: return self.mats[name]
        m = {'name': name, 'doubleSided': True, 'pbrMetallicRoughness': {'baseColorTexture': {'index': self.image(base)}, 'metallicFactor': 0.0}}
        if normal: m['normalTexture'] = {'index': self.image(normal)}
        if mr: m['pbrMetallicRoughness']['metallicRoughnessTexture'] = {'index': self.image(mr)}
        else: m['pbrMetallicRoughness']['roughnessFactor'] = rough
        self.j['materials'].append(m); self.mats[name] = len(self.j['materials']) - 1; return self.mats[name]
    def add(self, name, prims):
        """prims: list of (pos, nrm, uv, idx, material)"""
        ps = []
        for pos, nrm, uv, idx, mat in prims:
            if len(idx) == 0: continue
            ps.append({'attributes': {'POSITION': self.accessor(pos.astype(np.float32), 'VEC3', 34962),
                                      'NORMAL': self.accessor(nrm.astype(np.float32), 'VEC3', 34962),
                                      'TEXCOORD_0': self.accessor(uv.astype(np.float32), 'VEC2', 34962)},
                       'indices': self.accessor(idx.astype(np.uint32 if len(pos) > 65535 else np.uint16), 'SCALAR', 34963),
                       'material': mat})
        if not ps: return
        self.j['meshes'].append({'name': name, 'primitives': ps})
        self.j['nodes'].append({'name': name, 'mesh': len(self.j['meshes']) - 1})
        self.j['scenes'][0]['nodes'].append(len(self.j['nodes']) - 1)
    def save(self, path):
        while len(self.bin) % 4: self.bin.append(0)
        self.j['buffers'] = [{'byteLength': len(self.bin)}]
        js = json.dumps(self.j, separators=(',', ':')).encode()
        while len(js) % 4: js += b' '
        total = 12 + 8 + len(js) + 8 + len(self.bin)
        with open(path, 'wb') as f:
            f.write(struct.pack('<III', 0x46546C67, 2, total))
            f.write(struct.pack('<II', len(js), 0x4E4F534A)); f.write(js)
            f.write(struct.pack('<II', len(self.bin), 0x004E4942)); f.write(self.bin)
        return os.path.getsize(path)

def prim_data(g, p, keep_joints=None, offset=None, scale=None, center=None):
    a = p['attributes']
    pos = g.acc(a['POSITION']).astype(np.float32).copy(); nrm = g.acc(a['NORMAL']).astype(np.float32)
    uv = g.acc(a['TEXCOORD_0']).astype(np.float32)
    idx = g.acc(p['indices']).reshape(-1, 3).astype(np.int64)
    if keep_joints is not None:
        J = g.acc(a['JOINTS_0']); W = g.acc(a['WEIGHTS_0'])
        dom = J[np.arange(len(J)), W.argmax(1)]
        keep = np.isin(dom, list(keep_joints))
        idx = idx[keep[idx].all(1)]
        used = np.unique(idx); remap = -np.ones(len(pos), np.int64); remap[used] = np.arange(len(used))
        pos, nrm, uv, idx = pos[used], nrm[used], uv[used], remap[idx]
    if scale is not None: pos = (pos - center) * scale + center
    if offset is not None: pos = pos + offset
    return pos, nrm, uv, idx.reshape(-1)

def subtree(g, name):
    nodes = g.j['nodes']; start = [i for i, n in enumerate(nodes) if n.get('name') == name][0]
    out, stack = [], [start]
    while stack:
        i = stack.pop(); out.append(i); stack += nodes[i].get('children', [])
    joints = g.j['skins'][0]['joints']
    return {joints.index(i) for i in out if i in joints}

SEX = {'m': 'Male', 'f': 'Female'}
HEAD = {}
report = []

# Heads (+ eyes and eyebrows), skin made light so the app can tint any tone
for s, Sex in SEX.items():
    g = G(BODY + f'Superhero_{Sex}_FullBody.gltf')
    out = GLB()
    skin_base = BODY + ('T_Superhero_Male_Dark.png' if s == 'm' else 'T_Superhero_Female_Dark_BaseColor.png')
    skin = out.material('Skin', tex(skin_base, 1024, 'skin'), tex(BODY + f'T_Superhero_{Sex}_Normal.png', 512, 'n', 90),
                        tex(BODY + f'T_Superhero_{Sex}_Roughness.png', 256, 'r'))
    eyes = out.material('Eyes', tex(BODY + 'T_Eye_Brown.png', 256, 'e'), None, None, 0.3)
    brows = out.material('Hair', tex(HAIR + 'T_Hair_1_BaseColor.png', 256, 'hair'), None, None, 0.8)
    headset = subtree(g, 'neck_01')
    for m in g.j['meshes']:
        p = m['primitives'][0]; mname = g.j['materials'][p['material']]['name']
        if mname.startswith('MI_Superhero'): out.add('Head', [(*prim_data(g, p, headset), skin)])
        elif mname == 'MI_Eyes': out.add('Eyes', [(*prim_data(g, p), eyes)])
        else: out.add('Eyebrows', [(*prim_data(g, p), brows)])
    HEAD[s] = g.joint_world('Head')[:3, 3]
    report.append((f'{s}_head.glb', out.save(OUT + f'/{s}_head.glb')))
    # head width, for fitting hair across sexes
    hp = prim_data(g, [m for m in g.j['meshes'] if m['primitives'][0]['material'] == 2][0]['primitives'][0], headset)[0]
    HEAD[s + '_w'] = hp[:, 0].max() - hp[:, 0].min()

# Outfits: each pack outfit with two colour variants; hands use the same light skin
VARIANTS = {'peasant': [('a', OUTF + 'T_Peasant_BaseColor.png'), ('b', MCO + 'Textures/Peasant/T_Peasant_2_BaseColor.png')],
            'ranger': [('a', OUTF + 'T_Ranger_BaseColor.png'), ('b', MCO + 'Textures/Ranger/T_Ranger_3_BaseColor.png')]}
for s, Sex in SEX.items():
    for kind, variants in VARIANTS.items():
        K = kind.capitalize()
        g = G(OUTF + f'{Sex}_{K}.gltf')
        for v, basecolor in variants:
            out = GLB()
            cloth = out.material('Cloth', tex(basecolor, 1024, 'c'), tex(OUTF + f'T_{K}_Normal.png', 512, 'n', 90), tex(OUTF + f'T_{K}_ORM.png', 512, 'orm'))
            skin = out.material('Skin', tex(OUTF + f'T_Regular_{Sex}_Dark_BaseColor.png', 512, 'skin'),
                                tex(OUTF + f'T_Regular_{Sex}_Normal.png', 256, 'n', 90), tex(OUTF + f'T_Regular_{Sex}_Roughness.png', 256, 'r'))
            for m in g.j['meshes']:
                prims = []
                for p in m['primitives']:
                    mn = g.j['materials'][p['material']]['name']
                    prims.append((*prim_data(g, p), skin if 'Regular' in mn else cloth))
                out.add(m['name'], prims)
            report.append((f'{s}_outfit_{kind}_{v}.glb', out.save(OUT + f'/{s}_outfit_{kind}_{v}.glb')))

# Accessories (ranger hood, shoulder pads)
for s, Sex in SEX.items():
    for fname, key in [(f'{Sex}_Ranger_Head_Hood', 'hood'), (f'{Sex}_Ranger_Acc_Pauldron' + ('s' if s == 'f' else ''), 'pauldrons')]:
        g = G(PARTS + fname + '.gltf'); out = GLB()
        cloth = out.material('Cloth', tex(OUTF + 'T_Ranger_BaseColor.png', 1024, 'c'), tex(OUTF + 'T_Ranger_Normal.png', 512, 'n', 90), tex(OUTF + 'T_Ranger_ORM.png', 512, 'orm'))
        for m in g.j['meshes']: out.add(m['name'], [(*prim_data(g, p), cloth) for p in m['primitives']])
        report.append((f'{s}_{key}.glb', out.save(OUT + f'/{s}_{key}.glb')))

# Hair: every style fitted to both heads (moved to the target head bone and scaled to its width)
HAIRS = {'buzzed': 'Hair_Buzzed', 'parted': 'Hair_SimpleParted', 'long': 'Hair_Long', 'buns': 'Hair_Buns',
         'buzzed_soft': 'Hair_BuzzedFemale', 'beard': 'Hair_Beard'}
for key, fname in HAIRS.items():
    g = G(HAIR + fname + '.gltf')
    src = g.joint_world('Head')[:3, 3]
    src_sex = 'm' if abs(src[1] - HEAD['m'][1]) < 1e-3 else 'f'
    tex_file = HAIR + ('T_Hair_2_BaseColor.png' if 'Hair_2' in json.dumps(g.j['materials']) else 'T_Hair_1_BaseColor.png')
    for s in SEX:
        if key == 'beard' and s == 'f': continue
        out = GLB(); hair = out.material('Hair', tex(tex_file, 512, 'hair'), None, None, 0.75)
        sc = HEAD[s + '_w'] / HEAD[src_sex + '_w']
        prims = [(*prim_data(g, p, scale=sc, center=src, offset=HEAD[s] - src), hair) for m in g.j['meshes'] for p in m['primitives']]
        out.add(key, prims)
        report.append((f'{s}_hair_{key}.glb', out.save(OUT + f'/{s}_hair_{key}.glb')))

total = 0
for n, sz in report: print(f'{n:32s} {sz/1024:8.0f} KB'); total += sz
print('TOTAL', round(total / 1048576, 1), 'MB', ' head m/f', HEAD['m'], HEAD['f'], HEAD['m_w'], HEAD['f_w'])
