"""Genera las imágenes de marca de The AI Director a partir del logo (branding/source/logo_art.png).

Uso (desde la raíz del proyecto):  python tools/branding/make_branding.py

Salidas:
  branding/curseforge_avatar_400.jpg   avatar del proyecto en CurseForge (ligero, cuadrado)
  branding/curseforge_avatar_512.png   el mismo en PNG por si CurseForge pide PNG
  branding/banner_1920x640.png         banner para la descripción de CurseForge
  branding/banner_1200x400.png         el banner a tamaño más pequeño
  src/main/resources/aidirector_logo.png   logo apaisado de la lista de mods de Minecraft

Todo es original: el logo es el del autor y la horda son siluetas de bloques dibujadas aquí.
"""
import math
import os
import random

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SRC = os.path.join(ROOT, 'branding', 'source', 'logo_art.png')
OUT = os.path.join(ROOT, 'branding')
MOD_LOGO = os.path.join(ROOT, 'src', 'main', 'resources', 'aidirector_logo.png')

FONTS = os.environ.get('WINDIR', r'C:\Windows') + r'\Fonts'
TITLE_FONT = os.path.join(FONTS, 'impact.ttf')
TEXT_FONT = os.path.join(FONTS, 'bahnschrift.ttf')

RED = (214, 18, 24)
DEEP = (60, 0, 4)
YELLOW = (255, 210, 31)
INK = (10, 10, 12)


def font(path, size, variation=None):
    f = ImageFont.truetype(path, size)
    if variation:
        try:
            f.set_variation_by_name(variation)
        except (OSError, ValueError):
            pass
    return f


def radial_glow(size, center, radius, color, strength=1.0):
    """Capa RGBA con un resplandor circular que se apaga hacia fuera."""
    w, h = size
    glow = Image.new('L', (w, h), 0)
    d = ImageDraw.Draw(glow)
    steps = 60
    for i in range(steps, 0, -1):
        r = radius * i / steps
        a = int(255 * strength * (1 - i / steps) ** 1.6)
        d.ellipse([center[0] - r, center[1] - r, center[0] + r, center[1] + r], fill=a)
    glow = glow.filter(ImageFilter.GaussianBlur(radius / 10))
    layer = Image.new('RGBA', (w, h), color + (0,))
    layer.putalpha(glow)
    return layer


def grain(img, amount=14, seed=3):
    """Grano de película sutil."""
    rnd = random.Random(seed)
    noise = Image.effect_noise(img.size, 64).point(lambda v: 128 + (v - 128) * amount // 64)
    noise = Image.merge('RGB', (noise, noise, noise))
    return ImageChops.overlay(img.convert('RGB'), noise) if rnd.random() >= 0 else img


def splatter(size, seed, count, color, max_r):
    """Salpicaduras de sangre: gotas, manchas y regueros."""
    w, h = size
    rnd = random.Random(seed)
    layer = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    for _ in range(count):
        x, y = rnd.uniform(0, w), rnd.uniform(0, h)
        r = rnd.uniform(1, max_r) ** 1.0
        a = rnd.randint(90, 230)
        d.ellipse([x - r, y - r, x + r, y + r], fill=color + (a,))
        if rnd.random() < 0.25:                 # reguero hacia abajo
            length = rnd.uniform(r * 2, r * 9)
            d.rounded_rectangle([x - r * 0.35, y, x + r * 0.35, y + length], radius=r * 0.35, fill=color + (a,))
            d.ellipse([x - r * 0.6, y + length - r * 0.6, x + r * 0.6, y + length + r * 0.6], fill=color + (a,))
    return layer.filter(ImageFilter.GaussianBlur(0.6))


def hazard_band(size, p0, p1, thickness, stripe=46, color=YELLOW):
    """Franja de peligro amarilla y negra de p0 a p1 (como la de la cinemática de la última resistencia)."""
    w, h = size
    length = int(math.dist(p0, p1))
    band = Image.new('RGBA', (length, thickness + 12), (0, 0, 0, 0))
    d = ImageDraw.Draw(band)
    d.rectangle([0, 0, length, thickness + 12], fill=INK + (255,))
    d.rectangle([0, 0, length, 4], fill=color + (255,))
    d.rectangle([0, thickness + 8, length, thickness + 12], fill=color + (255,))
    for x in range(-thickness, length + thickness, stripe):
        d.polygon([(x, 6 + thickness), (x + stripe // 2, 6 + thickness), (x + stripe // 2 + thickness, 6), (x + thickness, 6)],
                  fill=color + (255,))
    angle = math.degrees(math.atan2(p1[1] - p0[1], p1[0] - p0[0]))
    rotated = band.rotate(-angle, expand=True, resample=Image.BICUBIC)
    layer = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    cx, cy = (p0[0] + p1[0]) / 2, (p0[1] + p1[1]) / 2
    layer.alpha_composite(rotated, (int(cx - rotated.width / 2), int(cy - rotated.height / 2)))
    return layer


def zombie(d, x, ground, scale, color, rnd, rim=None, facing=-1):
    """Silueta de infectado de bloques de perfil, en la pose de siempre: brazos estirados al frente."""
    s = scale
    f = facing
    stride = rnd.uniform(1.5, 3.5) * s
    # Piernas (una adelantada, otra atrasada).
    d.rectangle([x - 2 * s + f * stride * 0.5, ground - 12 * s, x + 2 * s + f * stride * 0.5, ground], fill=color)
    d.rectangle([x - 2 * s - f * stride * 0.5, ground - 12 * s, x + 2 * s - f * stride * 0.5, ground], fill=color)
    # Torso algo inclinado hacia delante.
    lean = f * rnd.uniform(0.5, 2.0) * s
    top = ground - 24 * s
    d.polygon([(x - 2 * s, ground - 12 * s), (x + 2 * s, ground - 12 * s), (x + 2 * s + lean, top), (x - 2 * s + lean, top)], fill=color)
    # Brazo estirado al frente (algo caído o levantado).
    droop = rnd.uniform(-1.5, 2.5) * s
    ax = x + lean
    ex = ax + f * 12 * s
    d.polygon([(ax, top + 0.5 * s), (ex, top + droop), (ex, top + droop + 4 * s), (ax, top + 4.5 * s)], fill=color)
    # Cabeza.
    hx = x + lean + f * rnd.uniform(0.5, 1.5) * s
    d.rectangle([hx - 4 * s, top - 8 * s, hx + 4 * s, top], fill=color)
    if rim:
        r = max(1, int(s * 0.7))
        d.rectangle([hx - 4 * s, top - 8 * s, hx + 4 * s, top - 8 * s + r], fill=rim)
        d.polygon([(ax, top + 0.5 * s), (ex, top + droop), (ex, top + droop + r), (ax, top + 0.5 * s + r)], fill=rim)


def horde(size, ground, seed=11):
    """Tres filas de infectados avanzando hacia la izquierda entre la niebla: los de atrás, más pequeños y difuminados."""
    w, h = size
    rnd = random.Random(seed)
    layers = []
    for depth, (scale, count, shade, blur, rim) in enumerate([
            (2.4, 36, (40, 3, 7), 1.4, None),
            (3.6, 22, (16, 1, 3), 0.4, (120, 10, 14, 255)),
            (5.4, 10, (0, 0, 0), 0, (235, 40, 40, 255))]):
        layer = Image.new('RGBA', (w, h), (0, 0, 0, 0))
        d = ImageDraw.Draw(layer)
        g = ground - (2 - depth) * 22
        for x in sorted(rnd.uniform(-40, w + 40) for _ in range(count)):
            zombie(d, x, g + rnd.uniform(-5, 5), scale * rnd.uniform(0.9, 1.1), shade + (255,), rnd, rim=rim)
        if blur:
            layer = layer.filter(ImageFilter.GaussianBlur(blur))
        layers.append(layer)
    return layers


def text_with_glow(base, xy, text, fnt, fill=(255, 255, 255), glow=RED, glow_radius=14, anchor='ls', stroke=0):
    w, h = base.size
    glow_layer = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    ImageDraw.Draw(glow_layer).text(xy, text, font=fnt, fill=glow + (255,), anchor=anchor, stroke_width=stroke + 4,
                                    stroke_fill=glow + (255,))
    glow_layer = glow_layer.filter(ImageFilter.GaussianBlur(glow_radius))
    base.alpha_composite(glow_layer)
    base.alpha_composite(glow_layer)
    d = ImageDraw.Draw(base)
    d.text((xy[0] + 5, xy[1] + 5), text, font=fnt, fill=(0, 0, 0, 200), anchor=anchor, stroke_width=stroke)
    d.text(xy, text, font=fnt, fill=fill + (255,), anchor=anchor, stroke_width=stroke, stroke_fill=(0, 0, 0, 255))


def circle_logo(logo, size, ring=RED):
    """El logo recortado en círculo con un aro rojo."""
    art = logo.resize((size, size), Image.LANCZOS).convert('RGBA')
    mask = Image.new('L', (size, size), 0)
    ImageDraw.Draw(mask).ellipse([0, 0, size - 1, size - 1], fill=255)
    out = Image.new('RGBA', (size + 24, size + 24), (0, 0, 0, 0))
    d = ImageDraw.Draw(out)
    d.ellipse([0, 0, size + 23, size + 23], fill=INK + (255,))
    d.ellipse([3, 3, size + 20, size + 20], outline=ring + (255,), width=6)
    art.putalpha(mask)
    out.alpha_composite(art, (12, 12))
    return out


def chip(d, x, y, text, fnt, color=RED):
    w = d.textlength(text, font=fnt)
    d.rectangle([x, y, x + w + 28, y + 40], fill=(0, 0, 0, 170), outline=color + (255,), width=2)
    d.rectangle([x, y, x + 5, y + 40], fill=color + (255,))
    d.text((x + 16, y + 21), text, font=fnt, fill=(235, 235, 235, 255), anchor='lm')
    return x + w + 40


def banner(logo, w=1920, h=640):
    img = Image.new('RGBA', (w, h), INK + (255,))
    img.alpha_composite(radial_glow((w, h), (w * 0.8, h * 0.45), h * 0.85, RED, 0.45))
    img.alpha_composite(radial_glow((w, h), (w * 0.35, h * 1.0), h * 0.8, (120, 4, 10), 0.5))
    img.alpha_composite(splatter((w, h), 5, 120, (110, 0, 6), 8))
    # Niebla roja a ras de suelo, entre las filas de atrás y la de delante.
    fog = Image.new('L', (w, h), 0)
    fd = ImageDraw.Draw(fog)
    for y in range(h - 150, h):
        fd.line([(0, y), (w, y)], fill=int(90 * ((y - (h - 150)) / 150) ** 1.6))
    fog_layer = Image.new('RGBA', (w, h), (110, 0, 8, 0))
    fog_layer.putalpha(fog)
    layers = horde((w, h), h + 4)
    for layer in layers[:2]:
        img.alpha_composite(layer)
    img.alpha_composite(fog_layer)
    img.alpha_composite(layers[2])
    # Viñeta: bordes oscuros.
    vig = Image.new('L', (w, h), 0)
    ImageDraw.Draw(vig).ellipse([-w * 0.15, -h * 0.6, w * 1.15, h * 1.5], fill=255)
    vig = vig.filter(ImageFilter.GaussianBlur(140)).point(lambda v: 255 - v)
    dark = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    dark.putalpha(vig.point(lambda v: int(v * 0.85)))
    img.alpha_composite(dark)

    # Franja de peligro diagonal, de la esquina inferior izquierda hacia arriba.
    img.alpha_composite(hazard_band((w, h), (-80, h * 1.02), (w * 0.36, h * 0.8), 30))

    # Logo a la derecha.
    lg = circle_logo(logo, int(h * 0.72))
    img.alpha_composite(radial_glow((w, h), (int(w * 0.8), int(h * 0.48)), h * 0.55, RED, 0.75))
    img.alpha_composite(lg, (int(w * 0.8 - lg.width / 2), int(h * 0.48 - lg.height / 2)))

    # Textos.
    small = font(TEXT_FONT, 30, 'Bold')
    d = ImageDraw.Draw(img)
    d.text((96, 128), 'A  COOPERATIVE  SURVIVAL  HORROR  MOD', font=small, fill=(255, 205, 205, 255), anchor='ls')
    text_with_glow(img, (90, 300), 'THE AI DIRECTOR', font(TITLE_FONT, 176), glow_radius=16)
    d = ImageDraw.Draw(img)
    d.rectangle([96, 322, 96 + 760, 328], fill=RED + (255,))
    d.text((96, 372), 'Forge 1.20.1   ·   TaCZ firearms   ·   Best with friends', font=font(TEXT_FONT, 32, 'SemiBold'),
           fill=(225, 225, 225, 255), anchor='ls')
    chips = font(TEXT_FONT, 22, 'Bold')
    x = 96
    for t in ['ADAPTIVE AI DIRECTOR', '8 SPECIAL INFECTED', 'SAFE ROOMS', 'LANDMARKS & METRO', 'LAST STAND']:
        x = chip(d, x, 404, t, chips)

    out = grain(img.convert('RGB'), 10)
    return out


def mod_list_logo(logo, w=1024, h=256):
    """Logo apaisado para la lista de mods de Forge (se ve a 50 px de alto, así que pocos elementos y grandes)."""
    img = Image.new('RGBA', (w, h), INK + (255,))
    img.alpha_composite(radial_glow((w, h), (h // 2, h // 2), h * 0.9, RED, 0.9))
    img.alpha_composite(radial_glow((w, h), (int(w * 0.6), h // 2), h * 1.4, DEEP, 0.8))
    img.alpha_composite(splatter((w, h), 9, 60, (120, 0, 6), 6))
    art = logo.resize((h - 20, h - 20), Image.LANCZOS).convert('RGBA')
    d = ImageDraw.Draw(img)
    d.rectangle([6, 6, h - 6, h - 6], fill=RED + (255,))
    img.alpha_composite(art, (10, 10))
    size = 118
    while size > 40 and ImageDraw.Draw(img).textlength('THE AI DIRECTOR', font=font(TITLE_FONT, size)) > w - h - 56:
        size -= 2
    text_with_glow(img, (h + 24, 150), 'THE AI DIRECTOR', font(TITLE_FONT, size), glow_radius=10)
    d = ImageDraw.Draw(img)
    d.text((h + 28, 208), 'COOPERATIVE SURVIVAL HORROR', font=font(TEXT_FONT, 34, 'Bold'), fill=(255, 190, 190, 255), anchor='ls')
    img.alpha_composite(hazard_band((w, h), (h + 10, h - 10), (w + 40, h - 10), 10, stripe=24))
    return img.convert('RGB')


def main():
    logo = Image.open(SRC).convert('RGB')
    os.makedirs(OUT, exist_ok=True)

    avatar = logo.resize((400, 400), Image.LANCZOS)
    avatar.save(os.path.join(OUT, 'curseforge_avatar_400.jpg'), quality=90, optimize=True, progressive=False)
    logo.resize((512, 512), Image.LANCZOS).save(os.path.join(OUT, 'curseforge_avatar_512.png'), optimize=True)

    big = banner(logo)
    big.save(os.path.join(OUT, 'banner_1920x640.png'), optimize=True)
    big.resize((1200, 400), Image.LANCZOS).save(os.path.join(OUT, 'banner_1200x400.png'), optimize=True)

    mod_list_logo(logo).save(MOD_LOGO, optimize=True)
    for name in ['curseforge_avatar_400.jpg', 'curseforge_avatar_512.png', 'banner_1920x640.png', 'banner_1200x400.png']:
        p = os.path.join(OUT, name)
        print(f'{name:28s} {os.path.getsize(p) // 1024:5d} KB')
    print(f'{"aidirector_logo.png":28s} {os.path.getsize(MOD_LOGO) // 1024:5d} KB')


if __name__ == '__main__':
    main()
