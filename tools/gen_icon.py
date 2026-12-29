#!/usr/bin/env python3
"""Generate a borderless, transparent liquid-glass water-droplet launcher icon."""
import math
import os
import random
from PIL import Image, ImageDraw, ImageFilter

OUT_PATH = "/home/antigravity/LiquidGlassLauncher/app/src/main/res/drawable/ic_launcher_liquid.png"
os.makedirs(os.path.dirname(OUT_PATH), exist_ok=True)

SIZE = 512
img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
px = img.load()

cx = cy = SIZE / 2.0
R = SIZE * 0.44

# Crisp jewel cyan-blue-violet liquid glass sphere (no outer box/layer!)
for y in range(SIZE):
    for x in range(SIZE):
        dx = (x - cx) / R
        dy = (y - cy) / R
        d = math.sqrt(dx * dx + dy * dy)
        if d > 1.02:
            continue
        cov = max(0.0, min(1.0, (1.0 - d) * R * 0.65))
        if cov <= 0.0:
            continue
        nz = math.sqrt(max(0.0, 1.0 - min(1.0, d * d)))
        # Multi-color jewel crystal gradient echoing reference photo's vibrant translucency
        ang = math.atan2(dy, dx)  # -pi..pi
        t1 = (math.sin(ang + 1.2) + 1.0) * 0.5
        t2 = (math.cos(ang - 0.5) + 1.0) * 0.5
        r = 18 + 90 * t1 + 130 * (1.0 - nz) * 0.35
        g = 155 + 88 * t2 - 35 * (1.0 - t1)
        b = 235 + 20 * (1.0 - t1)

        # Inner darker thick-glass center + bright outer rim caustic
        lx, ly, lz = -0.52, -0.66, 0.54
        ndotl = max(0.0, dx * lx + dy * ly + nz * lz)
        rim = 0.72 + 0.28 * (1.0 - (1.0 - nz) ** 2.2)
        shade = (0.76 + 0.34 * ndotl) * rim
        r *= shade
        g *= shade
        b *= shade

        # Opposite-side bright caustic refraction glow (bottom-right)
        caustic = max(0.0, dx * 0.6 + dy * 0.75) * max(0.0, 1.0 - abs(d - 0.80) * 4.5)
        r += 90 * caustic
        g += 120 * caustic
        b += 110 * caustic

        # Fresnel icy rim
        fresnel = ((1.0 - nz) ** 2.8) * 0.68
        r += 245 * fresnel
        g += 250 * fresnel
        b += 255 * fresnel

        # Blinn-Phong studio specular
        hx, hy, hz = lx, ly, lz + 1.0
        hl = math.sqrt(hx * hx + hy * hy + hz * hz)
        ndoth = max(0.0, dx * (hx / hl) + dy * (hy / hl) + nz * (hz / hl))
        spec = (ndoth ** 26.0) * 0.82 + (ndoth ** 7.0) * 0.20
        r += 255 * spec
        g += 255 * spec
        b += 255 * spec

        # Translucent core so wallpaper peeks softly through like real liquid glass
        core_alpha = 0.86 + 0.14 * min(1.0, fresnel + spec)
        a = int(max(0, min(255, cov * core_alpha * 255)))
        px[x, y] = (int(min(255, r)), int(min(255, g)), int(min(255, b)), a)

# Inner luminous prism ring + center droplet gem
overlay = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
draw = ImageDraw.Draw(overlay)

# Curved sweeping upper-left softbox highlight arc
arc_box = [SIZE * 0.13, SIZE * 0.11, SIZE * 0.87, SIZE * 0.85]
draw.arc(arc_box, 196, 286, fill=(255, 255, 255, 165), width=28)
draw.arc([SIZE * 0.11, SIZE * 0.09, SIZE * 0.89, SIZE * 0.87], 206, 278, fill=(255, 255, 255, 215), width=9)
draw.arc([SIZE * 0.15, SIZE * 0.15, SIZE * 0.85, SIZE * 0.85], 16, 84, fill=(230, 250, 255, 120), width=14)

# Inner frosted ring motif (crystal lens)
ir = SIZE * 0.20
draw.ellipse([cx - ir, cy - ir, cx + ir, cy + ir], outline=(255, 255, 255, 185), width=14)
draw.ellipse([cx - ir * 0.62, cy - ir * 0.62, cx + ir * 0.62, cy + ir * 0.62],
             fill=(255, 255, 255, 55), outline=(255, 255, 255, 145), width=5)

overlay = overlay.filter(ImageFilter.GaussianBlur(radius=3.5))
img = Image.alpha_composite(img, overlay)

# Crisp realistic water droplets scattered across the crystal sphere
drops = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
dd = ImageDraw.Draw(drops)
rng = random.Random(2026)

def draw_drop(x, y, rad, detailed=True):
    # Underside shadow
    dd.ellipse([x - rad + rad * 0.22, y - rad + rad * 0.26,
                x + rad + rad * 0.22, y + rad + rad * 0.26],
               fill=(0, 15, 45, 95 if detailed else 65))
    # Lens body
    dd.ellipse([x - rad, y - rad, x + rad, y + rad],
               fill=(170, 238, 255, 58), outline=(0, 20, 50, 75), width=2 if detailed else 1)
    if detailed:
        dd.arc([x - rad * 0.78, y - rad * 0.78, x + rad * 0.78, y + rad * 0.78],
               26, 122, fill=(255, 255, 255, 180), width=max(2, int(rad * 0.22)))
    # Crisp white pinpoint highlight
    gr = max(1.8, rad * (0.25 if detailed else 0.30))
    dd.ellipse([x - rad * 0.36 - gr, y - rad * 0.36 - gr,
                x - rad * 0.36 + gr, y - rad * 0.36 + gr],
               fill=(255, 255, 255, 240))

for _ in range(9):
    ang = rng.uniform(0, math.tau)
    dist = rng.uniform(0.24, 0.78) * R
    draw_drop(cx + math.cos(ang) * dist, cy + math.sin(ang) * dist, rng.uniform(10, 22), True)

for _ in range(34):
    ang = rng.uniform(0, math.tau)
    dist = rng.uniform(0.14, 0.88) * R
    draw_drop(cx + math.cos(ang) * dist, cy + math.sin(ang) * dist, rng.uniform(3.2, 7.2), False)

# Clip droplets strictly inside the sphere alpha mask
mask = img.split()[3]
drops.putalpha(Image.composite(drops.split()[3], Image.new("L", (SIZE, SIZE), 0), mask))
img = Image.alpha_composite(img, drops)

img.save(OUT_PATH, "PNG")
print("Generated launcher icon:", OUT_PATH)
