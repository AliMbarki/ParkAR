"""
ParkAR asset generator.

Creates:
  app/src/main/assets/models/arrow.glb       placeholder 3D arrow (replace with the Blender export)
  app/src/main/assets/models/pin.glb         placeholder 3D pin   (replace with the Blender export)
  app/src/main/assets/markers/*.png          20 pillar markers (2 levels x 10 pillars) for ARCore Augmented Images
  app/src/main/assets/parkings/demo-mall.json layout of the demo parking (pillar positions in meters)
  docs/markers/markers-sheet.pdf             printable sheet: one marker per A4 page, 20 cm wide
  docs/markers/overview.png                  all markers on one image (for the report)

Run from the project root:   python tools/generate_assets.py
Needs Pillow:                pip install pillow
"""
import json
import math
import random
import struct
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
DOCS = ROOT / "docs" / "markers"

LEVELS = [-1, -2]
PILLARS_PER_LEVEL = 10
MARKER_WIDTH_M = 0.20  # printed width; must match the PDF and the JSON
MARKER_PX = 800


# --------------------------------------------------------------------------------------
# 1. Markers: high-contrast, non-repetitive random shapes = many unique feature points.
# --------------------------------------------------------------------------------------
def marker_name(level: int, index: int) -> str:
    return f"B{abs(level)}-{index:02d}"


def draw_marker(seed: int) -> Image.Image:
    rnd = random.Random(seed)
    size = MARKER_PX
    img = Image.new("L", (size, size), 255)
    d = ImageDraw.Draw(img)
    for _ in range(70):
        kind = rnd.choice(["poly", "poly", "ellipse", "line", "rect"])
        fill = rnd.choice([0, 0, 0, 60, 120])
        cx, cy = rnd.uniform(0, size), rnd.uniform(0, size)
        r = rnd.uniform(size * 0.03, size * 0.16)
        if kind == "poly":
            n = rnd.randint(3, 7)
            pts = []
            for k in range(n):
                a = 2 * math.pi * k / n + rnd.uniform(-0.4, 0.4)
                rr = r * rnd.uniform(0.5, 1.2)
                pts.append((cx + rr * math.cos(a), cy + rr * math.sin(a)))
            d.polygon(pts, fill=fill)
        elif kind == "ellipse":
            d.ellipse([cx - r, cy - r * rnd.uniform(0.4, 1), cx + r, cy + r], fill=fill)
        elif kind == "rect":
            d.rectangle([cx - r, cy - r / 2, cx + r * 0.7, cy + r], outline=fill, width=rnd.randint(6, 18))
        else:
            d.line([cx, cy, cx + rnd.uniform(-2, 2) * r, cy + rnd.uniform(-2, 2) * r],
                   fill=fill, width=rnd.randint(8, 22))
    # Thick black frame helps the user see what to aim at.
    d.rectangle([0, 0, size - 1, size - 1], outline=0, width=24)
    return img.convert("RGB")


def build_markers():
    out = ASSETS / "markers"
    out.mkdir(parents=True, exist_ok=True)
    DOCS.mkdir(parents=True, exist_ok=True)
    names, images = [], []
    for li, level in enumerate(LEVELS):
        for i in range(1, PILLARS_PER_LEVEL + 1):
            name = marker_name(level, i)
            img = draw_marker(seed=1000 * (li + 1) + i)
            img.save(out / f"{name}.png", optimize=True)
            names.append(name)
            images.append(img)

    # Printable PDF: A4 at 150 dpi, marker exactly 20 cm wide, label under it.
    dpi = 150
    a4 = (int(21.0 / 2.54 * dpi), int(29.7 / 2.54 * dpi))
    marker_px = int(MARKER_WIDTH_M * 100 / 2.54 * dpi)
    try:
        font = ImageFont.truetype("arial.ttf", 60)
        small = ImageFont.truetype("arial.ttf", 28)
    except OSError:
        font = small = ImageFont.load_default()
    pages = []
    for name, img in zip(names, images):
        page = Image.new("RGB", a4, "white")
        x = (a4[0] - marker_px) // 2
        page.paste(img.resize((marker_px, marker_px)), (x, 200))
        d = ImageDraw.Draw(page)
        level = "-" + name[1]
        d.text((a4[0] // 2, 200 + marker_px + 80), f"Pilier {name}  ·  Niveau {level}", fill="black", font=font, anchor="mm")
        d.text((a4[0] // 2, 200 + marker_px + 160),
               "ParkAR — imprimer à 100 % (ne pas ajuster) : le carré doit mesurer 20 cm",
               fill="black", font=small, anchor="mm")
        d.text((a4[0] // 2, 120), "↑ HAUT", fill="black", font=small, anchor="mm")
        pages.append(page)
    pages[0].save(DOCS / "markers-sheet.pdf", save_all=True, append_images=pages[1:], resolution=dpi)

    # Overview image (5 columns).
    thumb = 200
    cols = 5
    rows = math.ceil(len(images) / cols)
    ov = Image.new("RGB", (cols * (thumb + 20) + 20, rows * (thumb + 60) + 20), "white")
    d = ImageDraw.Draw(ov)
    for k, (name, img) in enumerate(zip(names, images)):
        cx, cy = 20 + (k % cols) * (thumb + 20), 20 + (k // cols) * (thumb + 60)
        ov.paste(img.resize((thumb, thumb)), (cx, cy))
        d.text((cx + thumb // 2, cy + thumb + 25), name, fill="black", font=small, anchor="mm")
    ov.save(DOCS / "overview.png", optimize=True)
    return names


# --------------------------------------------------------------------------------------
# 2. Parking layout: 2 rows x 5 pillars per level, 8 m apart.
#    x = meters to the right (east of the layout), y = meters forward (layout "up").
#    facingDeg = direction the printed marker faces, clockwise from layout "up".
# --------------------------------------------------------------------------------------
def build_layout():
    pillars = []
    for level in LEVELS:
        for i in range(1, PILLARS_PER_LEVEL + 1):
            row, col = (i - 1) // 5, (i - 1) % 5
            pillars.append({
                "markerName": marker_name(level, i),
                "x": col * 8.0,
                "y": row * 10.0,
                "level": level,
                "facingDeg": 180.0,
            })
    layout = {
        "parkingId": "demo-mall",
        "name": "Demo Mall — parking souterrain",
        "northOffsetDeg": 0.0,
        "markerWidthM": MARKER_WIDTH_M,
        "pillars": pillars,
    }
    out = ASSETS / "parkings"
    out.mkdir(parents=True, exist_ok=True)
    (out / "demo-mall.json").write_text(json.dumps(layout, indent=2, ensure_ascii=False), encoding="utf-8")


# --------------------------------------------------------------------------------------
# 3. Minimal glTF 2.0 binary writer (flat-shaded triangles, one unlit colour).
# --------------------------------------------------------------------------------------
def write_glb(path: Path, triangles, color):
    """triangles: list of ((x,y,z),(x,y,z),(x,y,z)) counter-clockwise when seen from outside."""
    positions, normals = [], []
    for a, b, c in triangles:
        ux, uy, uz = b[0] - a[0], b[1] - a[1], b[2] - a[2]
        vx, vy, vz = c[0] - a[0], c[1] - a[1], c[2] - a[2]
        nx, ny, nz = uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx
        ln = math.sqrt(nx * nx + ny * ny + nz * nz) or 1.0
        for p in (a, b, c):
            positions.append(p)
            normals.append((nx / ln, ny / ln, nz / ln))
    pos_bytes = b"".join(struct.pack("<3f", *p) for p in positions)
    nor_bytes = b"".join(struct.pack("<3f", *n) for n in normals)
    binary = pos_bytes + nor_bytes
    mins = [min(p[i] for p in positions) for i in range(3)]
    maxs = [max(p[i] for p in positions) for i in range(3)]
    gltf = {
        "asset": {"version": "2.0", "generator": "ParkAR generate_assets.py"},
        "extensionsUsed": ["KHR_materials_unlit"],
        "scene": 0,
        "scenes": [{"nodes": [0]}],
        "nodes": [{"mesh": 0}],
        "meshes": [{"primitives": [{"attributes": {"POSITION": 0, "NORMAL": 1}, "material": 0}]}],
        "materials": [{
            "pbrMetallicRoughness": {"baseColorFactor": color, "metallicFactor": 0.0, "roughnessFactor": 1.0},
            "extensions": {"KHR_materials_unlit": {}},
            "doubleSided": True,
        }],
        "buffers": [{"byteLength": len(binary)}],
        "bufferViews": [
            {"buffer": 0, "byteOffset": 0, "byteLength": len(pos_bytes), "target": 34962},
            {"buffer": 0, "byteOffset": len(pos_bytes), "byteLength": len(nor_bytes), "target": 34962},
        ],
        "accessors": [
            {"bufferView": 0, "componentType": 5126, "count": len(positions), "type": "VEC3", "min": mins, "max": maxs},
            {"bufferView": 1, "componentType": 5126, "count": len(normals), "type": "VEC3"},
        ],
    }
    js = json.dumps(gltf, separators=(",", ":")).encode()
    js += b" " * ((4 - len(js) % 4) % 4)
    binary += b"\0" * ((4 - len(binary) % 4) % 4)
    total = 12 + 8 + len(js) + 8 + len(binary)
    with open(path, "wb") as f:
        f.write(struct.pack("<4sII", b"glTF", 2, total))
        f.write(struct.pack("<I4s", len(js), b"JSON") + js)
        f.write(struct.pack("<I4s", len(binary), b"BIN\0") + binary)


def extrude(polygon_xz, y0, y1):
    """Extrude a convex-ish CCW (seen from +Y) polygon on the XZ plane into a prism. Fan triangulation."""
    tris = []
    n = len(polygon_xz)
    top = [(x, y1, z) for x, z in polygon_xz]
    bot = [(x, y0, z) for x, z in polygon_xz]
    for i in range(1, n - 1):
        tris.append((top[0], top[i + 1], top[i]))
        tris.append((bot[0], bot[i], bot[i + 1]))
    for i in range(n):
        j = (i + 1) % n
        tris.append((bot[i], bot[j], top[j]))
        tris.append((bot[i], top[j], top[i]))
    return tris


def build_models():
    out = ASSETS / "models"
    out.mkdir(parents=True, exist_ok=True)
    # Arrow lying flat, pointing to -Z (forward in ARCore/SceneView), 0.8 m long.
    head = [(0.0, -0.4), (-0.25, -0.05), (0.25, -0.05)]
    shaft = [(-0.1, -0.05), (-0.1, 0.4), (0.1, 0.4), (0.1, -0.05)]
    tris = extrude(head, 0.0, 0.03) + extrude(shaft, 0.0, 0.03)
    write_glb(out / "arrow.glb", tris, [1.0, 0.70, 0.0, 1.0])  # amber

    # Pin: cone pointing down (tip at origin) + octagonal "ball" on top. Height ~0.9 m.
    tris = []
    seg = 16
    for k in range(seg):
        a0, a1 = 2 * math.pi * k / seg, 2 * math.pi * (k + 1) / seg
        p0 = (0.18 * math.cos(a0), 0.55, 0.18 * math.sin(a0))
        p1 = (0.18 * math.cos(a1), 0.55, 0.18 * math.sin(a1))
        tris.append(((0, 0, 0), p1, p0))
    rings, r = 8, 0.22
    cy = 0.7
    for i in range(rings):
        t0, t1 = math.pi * i / rings, math.pi * (i + 1) / rings
        for k in range(seg):
            a0, a1 = 2 * math.pi * k / seg, 2 * math.pi * (k + 1) / seg
            def pt(t, a):
                return (r * math.sin(t) * math.cos(a), cy + r * math.cos(t), r * math.sin(t) * math.sin(a))
            tris.append((pt(t0, a0), pt(t0, a1), pt(t1, a1)))
            tris.append((pt(t0, a0), pt(t1, a1), pt(t1, a0)))
    write_glb(out / "pin.glb", tris, [0.90, 0.10, 0.10, 1.0])  # red


if __name__ == "__main__":
    names = build_markers()
    build_layout()
    build_models()
    print(f"Generated {len(names)} markers, layout, arrow.glb and pin.glb")
