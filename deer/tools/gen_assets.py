#!/usr/bin/env python3
"""Single source of truth for the deer + reindeer models and all textures.

Writes the Java model meshes (DeerGeometry.java) and the textures. Shapes use Java
model space: y points down, the ground is y=24, and -z is forward.
Run:  python3 tools/gen_assets.py     (needs Pillow)
"""
import math, os, random
from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
RES = os.path.join(ROOT, "java/src/main/resources/assets/deermod")
JAVA = os.path.join(ROOT, "java/src/client/java/io/github/deermod/client/DeerGeometry.java")

# part: name, parent, pivot, rotation(rad), [ (box name, x,y,z, w,h,d, inflate) ]
def antlers(beam, upper, tines, palm):
    parts = []
    for side, s in (("left", 1), ("right", -1)):
        b = f"{side}_antler"
        parts.append((b, "antlers", (1.5 * s, -4, -1), (-0.25, 0, 0.55 * s), [("antler", -.5, -beam, -.5, 1, beam, 1, 0)]))
        parts.append((b + "_brow", b, (0, -2, 0), (1.0, 0, 0), [("antler", -.5, -3, -.5, 1, 3, 1, 0)]))
        parts.append((b + "_upper", b, (0, -beam + .5, 0), (0.55, 0, -0.75 * s), [("antler", -.5, -upper, -.5, 1, upper, 1, 0)]))
        for i in range(tines):
            parts.append((f"{b}_tine{i}", b + "_upper", (0, -1.5 - 2 * i, 0), (-0.95, 0, 0.35 * s), [("antler", -.5, -3, -.5, 1, 3, 1, 0)]))
        if palm:
            parts.append((b + "_palm", b + "_upper", (0, -upper + 1, 0), (0, 0, 0), [("antler", -.5, -3, -1.5, 1, 3, 3, 0)]))
    return parts

def legs(w, x, zf, zb, thigh):
    out = []
    for side, s in (("right", -1), ("left", 1)):
        out.append((f"{side}_front_leg", None, (x * s, 13, zf), (0, 0, 0), [("leg", -w / 2, 0, -w / 2, w, 11, w, 0)]))
        out.append((f"{side}_hind_leg", None, (x * s, 13, zb), (0, 0, 0),
                    [("leg", -w / 2, 0, -w / 2, w, 11, w, 0), ("thigh", -thigh / 2, -4, -2, thigh, 7, 4, 0)]))
    return out

def head(nz, scale):
    return [
        ("head", None, (0, 0.5, nz), (0, 0, 0), [("head", -2.5, -4, -4, 5, 5, 6, 0), ("snout", -1.5, -2, -8, 3, 3, 4, 0)]),
        ("left_ear", "head", (2, -3, 0.5), (0, 0.35, -0.35), [("ear", 0, -1, -.5, 4, 2, 1, 0)]),
        ("right_ear", "head", (-2, -3, 0.5), (0, -0.35, 0.35), [("ear", -4, -1, -.5, 4, 2, 1, 0)]),
        ("antlers", "head", (0, 0, 0), (0, 0, 0), []),
    ]

DEER = [
    ("body", None, (0, 6, 0), (0, 0, 0), [("body", -3.5, 0, -7, 7, 8, 15, 0)]),
    ("neck", None, (0, 9, -5.5), (0.5, 0, 0), [("neck", -2, -10, -2, 4, 12, 4, 0)]),
    ("tail", None, (0, 7, 7.5), (0.2, 0, 0), [("tail", -1, 0, 0, 2, 4, 1, 0)]),
] + legs(2, 2.2, -5.5, 6, 3) + head(-9.5, 1) + antlers(6, 5, 2, False)

REINDEER = [
    ("body", None, (0, 5, 0), (0, 0, 0), [("body", -4.5, 0, -8, 9, 9, 17, 0)]),
    ("neck", None, (0, 9, -6), (0.75, 0, 0), [("neck", -2.5, -10, -2.5, 5, 12, 6, 0)]),
    ("tail", None, (0, 6, 8.5), (0.2, 0, 0), [("tail", -1, 0, 0, 2, 3, 1, 0)]),
    ("saddle", None, (0, 5, 0), (0, 0, 0), [
        ("saddle", -4.5, 0, -4, 9, 9, 8, 0.4),
        ("pommel", -2.5, -2, -4.5, 5, 2, 1, 0),
        ("cantle", -3, -2, 3, 6, 2, 1, 0)]),
] + legs(3, 2.8, -6, 6.5, 4) + head(-12, 1) + antlers(8, 7, 3, True)

# ---------------------------------------------------------------- UV packing
def pack(model, tw, th):
    sizes = {}
    for _, _, _, _, boxes in model:
        for b in boxes:
            n, w, h, d = b[0], b[4], b[5], b[6]
            key = (n, w, h, d)
            sizes[key] = (2 * (w + d), h + d)
    uv, x, y, row = {}, 0, 0, 0
    for key, (w, h) in sorted(sizes.items(), key=lambda kv: -kv[1][1]):
        if x + w > tw:
            x, y, row = 0, y + row, 0
        assert x + w <= tw and y + h <= th, ("texture too small", key)
        uv[key] = (x, y)
        x += w; row = max(row, h)
    return uv

def faces(u, v, w, h, d):
    """box-UV layout: face -> (x, y, w, h)"""
    return {"up": (u + d, v, w, d), "down": (u + d + w, v, w, d), "west": (u, v + d, d, h),
            "north": (u + d, v + d, w, h), "east": (u + d + w, v + d, d, h), "south": (u + 2 * d + w, v + d, w, h)}

# ---------------------------------------------------------------- painting
def shade(c, f): return tuple(max(0, min(255, round(k * f))) for k in c)
def mix(a, b, t): return tuple(round(p + (q - p) * t) for p, q in zip(a, b))

def paint(model, uv, tw, th, pal, seed, spots=False):
    rnd = random.Random(seed)
    img = Image.new("RGBA", (tw, th), (0, 0, 0, 0))
    for (name, w, h, d), (u, v) in uv.items():
        for face, (fx, fy, fw, fh) in faces(u, v, w, h, d).items():
            for j in range(fh):
                for i in range(fw):
                    t = (j + .5) / fh
                    side = face in ("west", "east")
                    c = pal["coat"]
                    if name == "body":
                        if face == "up": c = pal["back"] if 0 < i < fw - 1 else pal["coat"]
                        elif face == "down": c = pal["belly"]
                        elif face == "south": c = pal["belly"] if 1 < i < fw - 2 and j > 0 else pal["coat"]
                        else:
                            c = pal["back"] if j == 0 else mix(pal["coat"], pal["flank"], t)
                            if j == fh - 1: c = pal["belly"]
                            if spots and side and 1 <= j <= 4 and (i * 2 + j * 3) % 7 == 0: c = pal["spot"]
                        if spots and face == "up" and j % 3 == 1 and i in (1, fw - 2): c = pal["spot"]
                    elif name == "neck":
                        c = pal["neck"]
                        if face == "north" and j < 9: c = pal["throat"]
                        if pal.get("ruff") and face == "north": c = pal["throat"]
                        if pal.get("ruff") and side and (j + i) % 3 == 0: c = shade(c, .93)
                    elif name == "leg":
                        c = mix(pal["coat"], pal["leg"], min(1, t * 1.6))
                        if face == "down" or j >= fh - 2 and face != "up": c = pal["hoof"]
                    elif name == "thigh": c = mix(pal["coat"], pal["leg"], t * .6)
                    elif name == "tail": c = pal["back"] if face == "south" and j < fh - 1 else pal["tail"]
                    elif name == "ear": c = pal["ear"] if face == "north" and 0 < i < fw - 1 else pal["coat"]
                    elif name == "head":
                        c = pal["face"]
                        if face == "down": c = pal["throat"]
                        if face == "up": c = pal["back"]
                        # eyes sit toward the front of each side of the head
                        if side:
                            k = i if face == "east" else fw - 1 - i   # k=0 is the front edge
                            if j in (1, 2) and k == 1: c = pal["eye"]
                            elif j == 1 and k == 2: c = pal["eye"]
                            elif j in (0, 3) and k in (1, 2): c = pal["eyering"]
                    elif name == "snout":
                        c = pal["muzzle"] if j >= 1 or face == "up" else pal["face"]
                        if face == "up" and j < 2: c = pal["nose"]
                        if face == "up" and j >= 2: c = pal["face"]
                        if face == "north": c = pal["nose"] if j < 2 else pal["throat"]
                        if face == "down": c = pal["throat"]
                    elif name == "antler":
                        c = mix(pal["antler_tip"], pal["antler"], t)
                    elif name in ("saddle", "pommel", "cantle"):
                        c = pal["leather"]
                        if name == "saddle":
                            if face in ("north", "south", "down"):   # only the girth strap wraps underneath
                                if face != "down" or not 3 <= j <= 4: continue
                                c = pal["strap"]
                            elif side:
                                if j >= 5:
                                    if not 3 <= i <= 4: continue
                                    c = pal["iron"] if j in (6, 7) else pal["strap"]
                                elif j == 4 or i in (0, fw - 1): c = pal["trim"]
                            elif j in (0, fh - 1): c = pal["trim"]
                        else: c = pal["trim"]
                    c = shade(c, 1 + rnd.uniform(-.055, .055)) if c not in (pal["eye"], pal["nose"]) else c
                    img.putpixel((fx + i, fy + j), c + (255,))
    return img

DEER_PAL = dict(coat=(160, 104, 58), back=(128, 80, 44), flank=(176, 122, 74), belly=(236, 224, 204), neck=(154, 100, 56),
    throat=(238, 228, 210), leg=(148, 98, 58), hoof=(44, 34, 28), tail=(248, 244, 236), ear=(222, 190, 170), face=(150, 96, 54),
    eye=(20, 14, 12), eyering=(216, 190, 156), muzzle=(120, 78, 48), nose=(30, 24, 24), antler=(142, 110, 76),
    antler_tip=(226, 208, 176), spot=(246, 234, 212), leather=(0, 0, 0), strap=(0, 0, 0), trim=(0, 0, 0), iron=(0, 0, 0))
FAWN_PAL = {**DEER_PAL, "coat": (182, 116, 64), "back": (160, 98, 54), "flank": (194, 134, 82), "neck": (178, 116, 66), "face": (172, 112, 64)}
REIN_PAL = {**DEER_PAL, "coat": (118, 100, 88), "back": (92, 76, 66), "flank": (138, 122, 110), "belly": (222, 216, 208), "neck": (214, 206, 196),
    "throat": (240, 236, 230), "leg": (78, 64, 58), "face": (98, 80, 70), "muzzle": (186, 174, 164), "nose": (62, 50, 48), "tail": (240, 238, 234),
    "ear": (170, 152, 142), "eyering": (134, 118, 106), "antler": (120, 96, 74), "antler_tip": (214, 198, 172), "ruff": True,
    "leather": (142, 52, 44), "strap": (86, 54, 36), "trim": (222, 176, 72), "iron": (190, 194, 200)}
CALF_PAL = {**REIN_PAL, "coat": (138, 106, 84), "back": (116, 86, 68), "neck": (168, 140, 118), "face": (116, 88, 70)}

# ---------------------------------------------------------------- item art
def meat(cooked):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0)); rnd = random.Random(5)
    edge, dark, mid, light, band = ((58, 30, 18), (104, 58, 32), (136, 80, 44), (170, 108, 62), (78, 42, 24)) if cooked else \
        ((84, 14, 26), (128, 26, 38), (158, 38, 50), (188, 62, 70), (232, 206, 204))
    a = math.radians(-38)
    def inside(x, y, g=0.0):   # a tapered backstrap lying on the diagonal
        dx, dy = x - 7.5, y - 7.5
        p, q = dx * math.cos(a) - dy * math.sin(a), dx * math.sin(a) + dy * math.cos(a)
        r = 3.9 + 0.13 * p
        return (p / (8.2 - g)) ** 2 + (q / (r - g)) ** 2 <= 1, p, q
    for y in range(16):
        for x in range(16):
            ok, p, q = inside(x, y)
            if not ok: continue
            if not inside(x, y, 1.0)[0]: c = edge
            elif cooked: c = band if round(p) % 4 == 0 else (light if q < -1 else mid if q < 1.4 else dark)
            else: c = band if -2.6 < q < -1.5 else (light if q < -1 else mid if q < 1.4 else dark)
            img.putpixel((x, y), shade(c, 1 + rnd.uniform(-.05, .05)) + (255,))
    return img

def egg(base, spot, line):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    antler = ["#.#...#.#", "#.#...#.#", ".##...##.", "..#...#..", "...###..."]
    for y in range(16):
        for x in range(16):
            r = 5.6 if y > 8.5 else 5.0
            e = ((x - 7.5) / r) ** 2 + ((y - 8.5) / (7.6 if y < 8.5 else 6.4)) ** 2
            if e > 1: continue
            c = shade(base, .55) if e > .78 else shade(base, 1.12 if x + y < 13 else .95)
            if e <= .78:
                if 0 <= y - 5 < 5 and 0 <= x - 3 < 9 and antler[y - 5][x - 3] == "#": c = spot
                elif y == 12 and x % 3 == 0: c = line
            img.putpixel((x, y), c + (255,))
    return img

# ---------------------------------------------------------------- java output
def f(x):
    s = f"{x:.4f}".rstrip("0").rstrip(".")
    return (s if s not in ("-0", "") else "0") + ("F" if "." in s else ".0F")

def java_mesh(model, uv, tw, th, fn):
    out = [f"\tpublic static LayerDefinition {fn}() {{", "\t\tMeshDefinition mesh = new MeshDefinition();", "\t\tPartDefinition root = mesh.getRoot();"]
    names = {}
    for name, parent, piv, rot, boxes in model:
        var = "".join(p.capitalize() if i else p for i, p in enumerate(name.split("_"))); names[name] = var
        cb = "CubeListBuilder.create()"
        for n, x, y, z, w, h, d, inf in boxes:
            u, v = uv[(n, w, h, d)]
            cb += f"\n\t\t\t\t.texOffs({u}, {v}).addBox({f(x)}, {f(y)}, {f(z)}, {f(w)}, {f(h)}, {f(d)}" + (f", new CubeDeformation({f(inf)}))" if inf else ")")
        p = ", ".join(map(f, piv))
        pose = f"PartPose.offset({p})" if not any(rot) else f"PartPose.offsetAndRotation({p}, {', '.join(map(f, rot))})"
        used = any(q[1] == name for q in model)
        decl = f"PartDefinition {var} = " if used else ""
        out.append(f"\t\t{decl}{names[parent] if parent else 'root'}.addOrReplaceChild(\"{name}\", {cb},\n\t\t\t\t{pose});")
    out += [f"\t\treturn LayerDefinition.create(mesh, {tw}, {th});", "\t}"]
    return "\n".join(out)

def save(img, path):
    path = os.path.join(RES, path); os.makedirs(os.path.dirname(path), exist_ok=True); img.save(path)

DEER_UV, REIN_UV = pack(DEER, 64, 64), pack(REINDEER, 128, 64)

def main():
    save(paint(DEER, DEER_UV, 64, 64, DEER_PAL, 1), "textures/entity/deer/deer.png")
    save(paint(DEER, DEER_UV, 64, 64, FAWN_PAL, 2, spots=True), "textures/entity/deer/fawn.png")
    save(paint(REINDEER, REIN_UV, 128, 64, REIN_PAL, 3), "textures/entity/reindeer/reindeer.png")
    save(paint(REINDEER, REIN_UV, 128, 64, CALF_PAL, 4), "textures/entity/reindeer/calf.png")
    save(meat(False), "textures/item/venison.png"); save(meat(True), "textures/item/cooked_venison.png")
    save(egg((168, 112, 66), (242, 228, 200), (104, 64, 36)), "textures/item/deer_spawn_egg.png")
    rein = egg((206, 214, 222), (92, 74, 64), (120, 160, 200))
    save(rein, "textures/item/reindeer_spawn_egg.png")
    save(rein.resize((128, 128), Image.NEAREST), "icon.png")
    os.makedirs(os.path.dirname(JAVA), exist_ok=True)
    with open(JAVA, "w") as fh:
        fh.write("package io.github.deermod.client;\n\n" + "\n".join(f"import net.minecraft.client.model.geom.{c};" for c in (
            "PartPose", "builders.CubeDeformation", "builders.CubeListBuilder", "builders.LayerDefinition", "builders.MeshDefinition", "builders.PartDefinition"))
            + "\n\n/** Generated by tools/gen_assets.py. Edit the shapes there, not here. */\nfinal class DeerGeometry {\n\tprivate DeerGeometry() {\n\t}\n\n"
            + java_mesh(DEER, DEER_UV, 64, 64, "deer") + "\n\n" + java_mesh(REINDEER, REIN_UV, 128, 64, "reindeer") + "\n}\n")

if __name__ == "__main__":
    main()
