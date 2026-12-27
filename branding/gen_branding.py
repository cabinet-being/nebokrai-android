#!/usr/bin/env python3
"""Regenerates the Nebokrai Android branding from the PC launcher brand.

Sources (read only): <SERVER>/launcher/src/assets/{brand,bg-day.webp,clouds-*.webp,fonts}
Output: this folder (Android res layout).  The icon itself comes from <SERVER>/tools/brand_icon.py.  Needs PIL, fontTools+brotli, google-chrome (to rasterise SVG).
    python3 gen_branding.py [--server /path/to/cobblemon-1.21.1-server]
"""
import argparse, os, re, shutil, subprocess, sys, tempfile

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
ap = argparse.ArgumentParser()
ap.add_argument("--server", default="/home/cixo/Projects/games/cobblemon-1.21.1-server")
ARGS = ap.parse_args()
A = os.path.join(ARGS.server, "launcher", "src", "assets")
BRAND = os.path.join(A, "brand")
TMP = tempfile.mkdtemp(prefix="nkbrand_")
sys.path.insert(0, os.path.join(ARGS.server, "tools"))
import brand_icon as icon  # the vector drawing of the icon, shared with the PC launcher and the site

DENS = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}


def out(*p):
    path = os.path.join(HERE, *p)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    return path


def chrome_png(html_body, w, h, png):
    chrome = shutil.which("google-chrome") or shutil.which("chromium")
    if not chrome:
        sys.exit("need google-chrome/chromium")
    html = os.path.join(TMP, "x%d.html" % abs(hash(png)))
    with open(html, "w") as fh:
        fh.write(f'<html><body style="margin:0;background:transparent;overflow:hidden">{html_body}</body></html>')
    # Headless Chrome keeps a part of a low window for itself, so the shot is taken in a taller one and cut.
    subprocess.run([chrome, "--headless=new", "--disable-gpu", *(["--no-sandbox"] if os.geteuid() == 0 else []), "--hide-scrollbars", "--no-first-run",
                    f"--user-data-dir={TMP}/ud", "--default-background-color=00000000",
                    "--force-device-scale-factor=1", f"--window-size={max(w, 600)},{max(h, 600) + 200}", f"--screenshot={png}",
                    f"file://{html}"], check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    return Image.open(png).convert("RGBA").crop((0, 0, w, h))


# ------------------------------------------------------------------ adaptive icon layers (432 px = 108 dp @ xxxhdpi)
CANVAS = 432            # px for 108dp
CONTENT = 66 * 4 * 0.96  # the slabs fill the 66 dp safe zone; no mask of any phone cuts them
SLABS = (179, 130, 887, 1068)   # box of the slabs with the vines, in the icon's units
BACK = "#1f1528"


def layer(body, name):
    """Drawing of the icon's slabs centred in the 108 dp canvas; the tile itself is the background layer."""
    x, y, w, h = SLABS
    # a circle around the hexagon, not the box, has to fit the safe zone
    unit = max(w, h) / (CONTENT * 0.97)
    side = CANVAS * unit
    view = (x + w / 2 - side / 2, y + h / 2 - side / 2, side, side)
    p = os.path.join(TMP, name + ".svg")
    with open(p, "w", encoding="utf-8") as fh:
        fh.write(icon.svg(body, view, CANVAS))
    return chrome_png(f'<img src="file://{p}" style="display:block">', CANVAS, CANVAS, os.path.join(TMP, name + ".png"))


def fg_layer():
    return layer(icon.slabs(), "fg")


def bg_layer():
    return Image.new("RGBA", (CANVAS, CANVAS), BACK)


def mono_layer():
    return layer(icon.mono(), "mono")


def squircle_mask(size, radius_frac=0.22, ss=4):
    m = Image.new("L", (size * ss, size * ss), 0)
    ImageDraw.Draw(m).rounded_rectangle([0, 0, size * ss - 1, size * ss - 1], radius=size * ss * radius_frac, fill=255)
    return m.resize((size, size), Image.LANCZOS)


def circle_mask(size, ss=4):
    m = Image.new("L", (size * ss, size * ss), 0)
    ImageDraw.Draw(m).ellipse([0, 0, size * ss - 1, size * ss - 1], fill=255)
    return m.resize((size, size), Image.LANCZOS)


def make_icons():
    fg, bg, mono = fg_layer(), bg_layer(), mono_layer()
    full = Image.alpha_composite(bg, fg)  # 432 = 108 dp
    for d, f in DENS.items():
        n = round(108 * f)
        fg.resize((n, n), Image.LANCZOS).save(out("res", f"drawable-{d}", "ic_launcher_foreground.png"), optimize=True)
        mono.resize((n, n), Image.LANCZOS).save(out("res", f"drawable-{d}", "ic_launcher_monochrome.png"), optimize=True)
        bg.convert("RGB").resize((n, n), Image.LANCZOS).save(out("res", f"drawable-{d}", "ic_launcher_background.png"), optimize=True)
        # legacy: central 80dp of the composition, masked
        crop_dp = 80
        box = [int((108 - crop_dp) / 2 * 4)] * 2 + [int((108 + crop_dp) / 2 * 4)] * 2
        leg = full.crop(box)
        s = round(48 * f)
        leg = leg.resize((s, s), Image.LANCZOS)
        sq = leg.copy(); sq.putalpha(squircle_mask(s))
        rd = leg.copy(); rd.putalpha(circle_mask(s))
        sq.save(out("res", f"mipmap-{d}", "ic_launcher.png"), optimize=True)
        rd.save(out("res", f"mipmap-{d}", "ic_launcher_round.png"), optimize=True)
    # Play Store: 512 full-bleed square (store applies its own mask)
    box = [int((108 - 76) / 2 * 4)] * 2 + [int((108 + 76) / 2 * 4)] * 2
    full.crop(box).convert("RGB").resize((512, 512), Image.LANCZOS).save(out("ic_launcher-playstore.png"), optimize=True)
    adaptive = '''<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background"/>
    <foreground android:drawable="@drawable/ic_launcher_foreground"/>
    <monochrome android:drawable="@drawable/ic_launcher_monochrome"/>
</adaptive-icon>
'''
    for n in ("ic_launcher.xml", "ic_launcher_round.xml"):
        open(out("res", "mipmap-anydpi-v26", n), "w").write(adaptive)
    return fg, bg, mono, full


# ------------------------------------------------------------------ home background 2400x1080
def smooth(t):
    return t * t * (3 - 2 * t)


def make_background():
    W, H = 2400, 1080
    src = Image.open(os.path.join(A, "bg-day.webp")).convert("RGB")      # 2000x1280
    cw = 1800                      # crop width in source px -> scale 1.333
    ch = round(cw * H / W)         # 810
    x0, y0 = 40, 175
    im = src.crop((x0, y0, x0 + cw, y0 + ch)).resize((W, H), Image.LANCZOS).convert("RGBA")
    # a few drifting clouds in the sky (the PC launcher's parallax layers, flattened)
    far = Image.open(os.path.join(A, "clouds-day-far.webp")).convert("RGBA")
    near = Image.open(os.path.join(A, "clouds-day-near.webp")).convert("RGBA")
    lay = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    lay.alpha_composite(far.resize((2400, 504), Image.LANCZOS), (0, -150))
    lay.alpha_composite(near.crop((0, 100, 1000, 420)).resize((1100, 352), Image.LANCZOS), (1450, 20))
    # keep clouds out of the castle's box, fade them out towards the cloud sea
    ex = Image.new("L", (W, H), 255)
    ImageDraw.Draw(ex).ellipse([820, 120, 1750, 760], fill=0)
    ex = ex.filter(ImageFilter.GaussianBlur(70))
    fade = Image.linear_gradient("L").resize((W, H)).point(lambda v: 255 - min(255, int(v * 2.4)))
    al = ImageChops.multiply(ImageChops.multiply(lay.getchannel("A").point(lambda v: int(v * 0.7)), ex), fade)
    lay.putalpha(al)
    im.alpha_composite(lay)
    base = im.convert("RGB")
    # blur: progressive towards left and bottom (where text, logo and the button live)
    blur = base.filter(ImageFilter.GaussianBlur(16))
    # build mask with numpy-free separable gradients
    mx = Image.linear_gradient("L").rotate(-90).resize((W, H))         # 255 at left -> 0 at right
    mx = mx.point(lambda v: int(255 * smooth(min(1, max(0, (v / 255 - 0.12) / 0.7)))))
    my = Image.linear_gradient("L").resize((W, H)).point(lambda v: int(255 * smooth(min(1, max(0, (v / 255 - 0.45) / 0.55)))))
    mk = ImageChops.lighter(mx.point(lambda v: int(v * 0.9)), my.point(lambda v: int(v * 0.8)))
    im = Image.composite(blur, base, mk).convert("RGBA")
    # darken with a deep ink-violet scrim: strong bottom-left, soft elsewhere (readable white text + big button)
    sc = Image.new("L", (W, H), 0)
    gx = Image.linear_gradient("L").rotate(-90).resize((W, H)).point(lambda v: int(255 * smooth(min(1, max(0, (v / 255 - 0.0) / 1.0))) ))
    gy = Image.linear_gradient("L").resize((W, H))
    # radial-ish: product of horizontal falloff and vertical growth plus a base
    ax = gx.point(lambda v: int(v * 0.78))
    ay = gy.point(lambda v: int(40 + v * 0.55))
    sc = ImageChops.multiply(ax, ay).point(lambda v: min(255, int(v * 1.25 + 0)))
    scrim = Image.new("RGBA", (W, H), (24, 16, 36, 0))
    scrim.putalpha(sc.point(lambda v: min(225, int(v * 1.45))))
    im.alpha_composite(scrim)
    # global vignette + faint top shade so status bar area is calm
    top = Image.linear_gradient("L").rotate(180).resize((W, H)).point(lambda v: int(255 * 0.2 * smooth(max(0.0, (v / 255 - 0.5) / 0.5))))
    topl = Image.new("RGBA", (W, H), (20, 12, 34, 0)); topl.putalpha(top)
    im.alpha_composite(topl)
    rgb = im.convert("RGB")
    p = out("res", "drawable-nodpi", "nebokrai_bg.webp")
    for q in (94, 88, 82, 76, 70):
        rgb.save(p, "WEBP", quality=q, method=6)
        if os.path.getsize(p) <= 380_000:
            break
    return rgb


def make_logo():
    svg = os.path.join(BRAND, "logo-cyr-light.svg")
    w = 1200
    with open(svg, encoding="utf-8") as fh:
        vb = [float(v) for v in re.search(r'viewBox="([^"]+)"', fh.read()).group(1).split()]
    h = round(w * vb[3] / vb[2])
    img = chrome_png(f'<img src="file://{svg}" width="{w}" height="{h}" style="display:block">', w, h,
                     os.path.join(TMP, "logo.png"))
    img.save(out("res", "drawable-nodpi", "nebokrai_logo.png"), optimize=True)
    return img


# ------------------------------------------------------------------ fonts (woff2 variable -> static TTF)
def make_fonts():
    from fontTools.ttLib import TTFont
    from fontTools.varLib import instancer
    spec = [("Unbounded-Variable.woff2", "unbounded", [(600, "semibold"), (800, "extrabold")]),
            ("Nunito-Variable.woff2", "nunito", [(500, "medium"), (700, "bold"), (800, "extrabold")])]
    for fn, fam, weights in spec:
        for wt, name in weights:
            f = TTFont(os.path.join(A, "fonts", fn))
            axes = {"wght": wt}
            if "wdth" in [a.axisTag for a in f["fvar"].axes]:
                axes["wdth"] = 100
            inst = instancer.instantiateVariableFont(f, axes, inplace=False)
            inst.flavor = None
            fam_name = {"unbounded": "Unbounded", "nunito": "Nunito"}[fam]
            full = f"{fam_name} {name.capitalize() if name != 'extrabold' else 'ExtraBold'}".replace("Semibold", "SemiBold")
            nm = inst["name"]
            for rec in list(nm.names):
                if rec.nameID in (16, 17, 25):
                    nm.removeNames(nameID=rec.nameID)
            nm.setName(full, 1, 3, 1, 0x409); nm.setName("Regular", 2, 3, 1, 0x409)
            nm.setName(full, 4, 3, 1, 0x409); nm.setName(full.replace(" ", "") + "-Static", 6, 3, 1, 0x409)
            nm.setName(full, 3, 3, 1, 0x409)
            inst["OS/2"].usWeightClass = wt
            inst.save(out("fonts", f"{fam}_{name}.ttf"))
    for n in ("OFL-Unbounded.txt", "OFL-Nunito.txt"):
        shutil.copy(os.path.join(A, "fonts", n), out("fonts", n))


# ------------------------------------------------------------------ preview
def font(name, size):
    return ImageFont.truetype(out("fonts", name), size)


def text_c(d, xy, s, f, fill, anchor="mm"):
    d.text(xy, s, font=f, fill=fill, anchor=anchor)


def make_preview(fg, bg, mono, full, bgim, logo):
    W, H = 1800, 1900
    sheet = Image.new("RGB", (W, H), (15, 18, 34))
    d = ImageDraw.Draw(sheet)
    lab = font("nunito_bold.ttf", 22)
    # --- icon row
    d.rounded_rectangle([40, 40, W - 40, 420], 26, fill=(24, 28, 48), outline=(48, 54, 86))
    d.text((70, 60), "ADAPTIVE ICON  (square mask / round mask / squircle / themed monochrome)", font=lab, fill=(155, 161, 189))
    sizes = 240
    def masked(mask, size=sizes):
        m = full.resize((size, size), Image.LANCZOS)
        # visible area of the adaptive icon is the central 72dp of 108
        k = int(size * 72 / 108); o = (size - k) // 2
        c = m.crop((o, o, o + k, o + k)).resize((size, size), Image.LANCZOS)
        c.putalpha(mask(size)); return c
    x = 80
    for mk in (lambda s: Image.new("L", (s, s), 255), circle_mask, lambda s: squircle_mask(s, 0.3)):
        sheet.paste(masked(mk), (x, 120), masked(mk)); x += sizes + 40
    # themed icon: monochrome tinted on a pale-lavender circle (Material You look)
    ms = sizes
    bgc = Image.new("RGBA", (ms, ms), (216, 226, 255, 255))
    mm = mono.resize((ms, ms), Image.LANCZOS)
    tint = Image.new("RGBA", (ms, ms), (36, 48, 110, 255)); tint.putalpha(mm.getchannel("A"))
    k = int(ms * 72 / 108); o = (ms - k) // 2
    t = Image.alpha_composite(bgc, tint).crop((o, o, o + k, o + k)).resize((ms, ms), Image.LANCZOS)
    t.putalpha(circle_mask(ms)); sheet.paste(t, (x, 120), t); x += ms + 40
    # layers + small sizes
    for im_, bgc2 in ((fg, (60, 70, 110)), (mono, (200, 210, 235))):
        lyr = Image.new("RGBA", (sizes, sizes), bgc2 + (255,)); lyr.alpha_composite(im_.resize((sizes, sizes), Image.LANCZOS))
        # safe-zone guide
        g = ImageDraw.Draw(lyr); s = sizes * 66 / 108; o2 = (sizes - s) / 2
        g.ellipse([o2, o2, o2 + s, o2 + s], outline=(255, 255, 255, 140), width=1)
        sheet.paste(lyr, (x, 120)); x += sizes + 20
    d.text((80, 372), "square", font=lab, fill=(155, 161, 189)); d.text((360, 372), "round", font=lab, fill=(155, 161, 189))
    d.text((640, 372), "squircle", font=lab, fill=(155, 161, 189)); d.text((920, 372), "themed", font=lab, fill=(155, 161, 189))
    d.text((1200, 372), "foreground + safe zone", font=lab, fill=(155, 161, 189))
    d.text((1480, 372), "monochrome", font=lab, fill=(155, 161, 189))
    # legacy small sizes
    x = 1480 - 0
    # --- background mock, shown at 1720 x 774
    bw = W - 80; bh = round(bw * 1080 / 2400)
    mock = bgim.convert("RGBA").resize((bw, bh), Image.LANCZOS)
    sc = bw / 2400
    # logo top-left, big button bottom-left (coordinates in the 2400x1080 frame)
    lw = int(1000 * sc)
    lg = logo.resize((lw, round(lw * logo.height / logo.width)), Image.LANCZOS)
    sh = Image.new("RGBA", lg.size, (8, 10, 30, 0)); sh.putalpha(lg.getchannel("A").filter(ImageFilter.GaussianBlur(6)).point(lambda v: int(v * 0.6)))
    lx, ly = int(140 * sc), int(150 * sc)
    mock.alpha_composite(sh, (lx, ly + 6)); mock.alpha_composite(lg, (lx, ly))
    md = ImageDraw.Draw(mock)
    bx, by, bw2, bh2 = int(140 * sc), int(660 * sc), int(640 * sc), int(150 * sc)
    glow = Image.new("RGBA", mock.size, (0, 0, 0, 0)); gd = ImageDraw.Draw(glow)
    gd.rounded_rectangle([bx, by + 10, bx + bw2, by + bh2 + 10], bh2 // 2, fill=(104, 195, 252, 120))
    mock.alpha_composite(glow.filter(ImageFilter.GaussianBlur(18)))
    grad = Image.new("RGBA", (bw2, bh2)); gp = ImageDraw.Draw(grad)
    for yy in range(bh2):
        t = yy / bh2
        c = tuple(int(a + (b - a) * min(1, t / 0.55)) for a, b in zip((143, 212, 255), (104, 195, 252))) if t < 0.55 else tuple(int(a + (b - a) * ((t - 0.55) / 0.45)) for a, b in zip((104, 195, 252), (51, 141, 205)))
        gp.line([0, yy, bw2, yy], fill=c + (255,))
    mk2 = Image.new("L", (bw2, bh2), 0); ImageDraw.Draw(mk2).rounded_rectangle([0, 0, bw2 - 1, bh2 - 1], bh2 // 2, fill=255)
    grad.putalpha(mk2); mock.alpha_composite(grad, (bx, by))
    md = ImageDraw.Draw(mock)
    md.rounded_rectangle([bx + 1, by + 1, bx + bw2 - 2, by + bh2 - 2], bh2 // 2, outline=(255, 255, 255, 60), width=2)
    bf = font("unbounded_extrabold.ttf", int(64 * sc * 1.0 * 1.0))
    md.text((bx + bw2 // 2, by + bh2 // 2 + 2), "Грати", font=bf, fill=(31, 21, 40), anchor="mm")
    sf = font("nunito_bold.ttf", int(30 * sc))
    md.text((bx + 10, by + bh2 + int(46 * sc)), "Неофіційна модифікована версія Zalith Launcher", font=sf, fill=(207, 209, 226))
    d.text((40, 440), "HOME BACKGROUND  nebokrai_bg.webp  2400x1080  (mock: logo + big button)", font=lab, fill=(155, 161, 189))
    sheet.paste(mock.convert("RGB"), (40, 475))
    # corner rounding for the mock
    y = 475 + bh + 36
    d.text((40, y), "LOGO  nebokrai_logo.png  1200 px, transparent (light wordmark for dark backgrounds)", font=lab, fill=(155, 161, 189))
    d.rounded_rectangle([40, y + 40, 1100, y + 40 + 200], 20, fill=(24, 28, 48), outline=(48, 54, 86))
    lg2 = logo.resize((900, round(900 * logo.height / logo.width)), Image.LANCZOS)
    sheet.paste(lg2, (70, y + 40 + (200 - lg2.height) // 2), lg2)
    # legacy sizes: squares row + rounds row
    d.text((1140, y), "LEGACY  mdpi..xxxhdpi", font=lab, fill=(155, 161, 189))
    for row, nm in enumerate(("ic_launcher.png", "ic_launcher_round.png")):
        xx = 1140
        for dn in DENS:
            ic = Image.open(out("res", f"mipmap-{dn}", nm))
            sheet.paste(ic, (xx, y + 50 + row * 206), ic); xx += ic.width + 14
    sheet.crop((0, 0, W, y + 480)).save(out("preview.png"), optimize=True)


if __name__ == "__main__":
    fg, bg, mono, full = make_icons()
    bgim = make_background()
    logo = make_logo()
    make_fonts()
    make_preview(fg, bg, mono, full, bgim, logo)
    shutil.rmtree(TMP, ignore_errors=True)
    print("ok")
