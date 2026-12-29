#!/usr/bin/env python3
"""Draw every RayDrive icon, banner and in-app mark from one set of vector shapes.

Run it by hand after changing the logo and commit the result. Needs rsvg-convert and Pillow.
"""
from io import BytesIO
from pathlib import Path
import subprocess

from PIL import Image, ImageChops, ImageDraw

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "android/src/main/res"
UI = ROOT / "ui/src/commonMain/composeResources/drawable"
DESKTOP = ROOT / "desktop/src/main/composeResources/drawable"
BRANDING = ROOT / "assets/branding"
WEB = ROOT / "website/assets"

CLOUD = "M293 246 A193 193 0 0 1 631 190 L428 263 L549 325 C452 398 362 446 270 448 A103 103 0 0 1 160 345 A104 104 0 0 1 293 246 Z"
STEM = "M160 441 C225 497 312 497 405 452 C355 512 331 572 331 645 V812 A98 98 0 0 1 235 910 H160 Z"
ROAD = "M558 362 C440 432 370 540 370 655 C370 748 412 826 453 910 H862 L566 638 C508 574 502 494 558 412 Z"
LANE = "M546 370 C470 432 431 510 431 602 C431 722 505 806 560 910 H709 C655 838 603 788 552 728 C462 616 468 494 546 384 Z"
SUN = "M760 297 A202 202 0 0 1 663 676 L592 612 C536 552 542 460 631 387 L708 476 Z"
WINGS = "M497 267 L765 175 L695 418 L624 335 L586 312 Z"
FOLD = "M765 175 L586 312 V383 L624 335 Z"
UNDER = "M586 383 L624 335 L634 347 Z"
WING_LEFT = "M497 267 L765 175 L586 312 Z"
WING_RIGHT = "M765 175 L695 418 L624 335 Z"
SOLID = [CLOUD, STEM, ROAD, SUN]

NIGHT = "#0D1318"
BRAND = dict(cloud="#00CFFD", stem="#0086CB", road="#FFB600", lane="#FF9A00", sun="#00CFFD",
             wings="#FFFFFF", fold="#00CFFD", under="#0A7CC0")

# The adaptive icon canvas is 108dp and launchers show the middle 72dp.
ADAPTIVE_SCALE = 0.57


def path(d, fill, extra=""):
    return f'<path d="{d}" fill="{fill}" {extra}/>'


def logo(**overrides):
    c = {**BRAND, **overrides}
    return "".join([
        path(CLOUD, c["cloud"]), path(STEM, c["stem"]), path(ROAD, c["road"]), path(LANE, c["lane"]),
        path(SUN, c["sun"]), path(WINGS, c["wings"]), path(FOLD, c["fold"]), path(UNDER, c["under"]),
    ])


def silhouette(fill="#FFFFFF", extra=""):
    return "".join(path(d, fill, extra) for d in SOLID + [WING_LEFT, WING_RIGHT])


def scaled(content, scale, cx=512, cy=512):
    """Centers the 1024 grid drawing on cx, cy."""
    return f'<g transform="translate({cx} {cy}) scale({scale}) translate(-511 -511)">{content}</g>'


def svg(content, width=1024, height=1024, defs=""):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {width} {height}">'
            f"<defs>{defs}</defs>{content}</svg>")


def render(markup, width, height=None):
    out = subprocess.run(
        ["rsvg-convert", "-w", str(width), "-h", str(height or width)],
        input=markup.encode(), stdout=subprocess.PIPE, check=True,
    ).stdout
    return Image.open(BytesIO(out)).convert("RGBA")


def save(image, target):
    target.parent.mkdir(parents=True, exist_ok=True)
    if target.suffix == ".webp":
        image.save(target, lossless=True, method=6, exact=False)
    else:
        image.save(target, optimize=True)


def rect(fill, extra=""):
    return f'<rect width="1024" height="1024" fill="{fill}" {extra}/>'


def gradient(name, stops, x1=0, y1=0, x2=0, y2=1024):
    marks = "".join(f'<stop offset="{o}" stop-color="{c}"/>' for o, c in stops)
    return (f'<linearGradient id="{name}" gradientUnits="userSpaceOnUse" x1="{x1}" y1="{y1}" '
            f'x2="{x2}" y2="{y2}">{marks}</linearGradient>')


def shadow(name, dy, blur, color, opacity):
    return (f'<filter id="{name}" x="-30%" y="-30%" width="160%" height="160%">'
            f'<feDropShadow dx="0" dy="{dy}" stdDeviation="{blur}" flood-color="{color}" '
            f'flood-opacity="{opacity}"/></filter>')


def variants():
    """name -> (background, foreground, defs), all on the 1024 adaptive canvas."""
    fit = lambda content: scaled(content, ADAPTIVE_SCALE)
    result = {}

    result["light"] = (
        rect("url(#b)"),
        fit(f'<g filter="url(#s)">{logo(cloud="#19B5F1", sun="#19B5F1", wings="#0F2A47", fold="#5CCBF5", under="#0A5E98")}</g>'),
        gradient("b", [(0, "#FFFFFF"), (1, "#E6EEF7")]) + shadow("s", 10, 12, "#0F2A47", 0.22),
    )
    result["midnight"] = (
        rect("#000000"),
        fit(logo(cloud="#3C5B8C", stem="#22375C", road="#8FA9D6", lane="#7590C2", sun="#3C5B8C",
                 wings="#EAF0FB", fold="#7590C2", under="#22375C")),
        "",
    )
    result["glass"] = (
        rect("#3A5BD9") + '<g filter="url(#blur)"><circle cx="230" cy="260" r="300" fill="#2F7DF6"/>'
        '<circle cx="800" cy="240" r="290" fill="#A855F7"/><circle cx="780" cy="820" r="310" fill="#06B6D4"/>'
        '<circle cx="240" cy="800" r="270" fill="#6366F1"/></g>',
        fit("".join(path(d, "#FFFFFF", 'fill-opacity="0.30" stroke="#FFFFFF" stroke-opacity="0.75" stroke-width="6"')
                    for d in (CLOUD, STEM, SUN))
            + path(ROAD, "#FFFFFF", 'fill-opacity="0.62" stroke="#FFFFFF" stroke-opacity="0.9" stroke-width="6"')
            + path(WINGS, "#FFFFFF") + path(FOLD, "#B9C6FF") + path(UNDER, "#8093E8")),
        '<filter id="blur" x="-50%" y="-50%" width="200%" height="200%"><feGaussianBlur stdDeviation="90"/></filter>',
    )
    clay = "".join(
        f'<g filter="url(#{f})">{path(d, c)}</g>' for d, c, f in [
            (CLOUD, "#7CC4F2", "c"), (STEM, "#5B8FD9", "c"), (ROAD, "#FFC56E", "c"), (SUN, "#7CC4F2", "c"),
            (WINGS, "#FFF8F0", "c"),
        ]) + path(FOLD, "#A9D8F5")
    result["clay"] = (
        rect("url(#b)"), fit(clay),
        gradient("b", [(0, "#FCE4D8"), (1, "#F3C9BE")])
        + '<filter id="c" x="-30%" y="-30%" width="160%" height="160%">'
          '<feGaussianBlur in="SourceAlpha" stdDeviation="16" result="b"/>'
          '<feOffset in="b" dx="-10" dy="-14" result="o1"/>'
          '<feComposite in="SourceAlpha" in2="o1" operator="out" result="lo"/>'
          '<feFlood flood-color="#5A2E3A" flood-opacity="0.38"/><feComposite in2="lo" operator="in" result="lo2"/>'
          '<feOffset in="b" dx="10" dy="14" result="o2"/>'
          '<feComposite in="SourceAlpha" in2="o2" operator="out" result="hi"/>'
          '<feFlood flood-color="#FFFFFF" flood-opacity="0.75"/><feComposite in2="hi" operator="in" result="hi2"/>'
          '<feOffset in="b" dx="0" dy="16" result="o3"/>'
          '<feFlood flood-color="#8A4B48" flood-opacity="0.35"/><feComposite in2="o3" operator="in" result="drop"/>'
          '<feMerge><feMergeNode in="drop"/><feMergeNode in="SourceGraphic"/><feMergeNode in="lo2"/>'
          '<feMergeNode in="hi2"/></feMerge></filter>',
    )
    tubes = "".join(
        path(d, "none", f'stroke="{c}" stroke-width="16" stroke-linejoin="round"') for d, c in [
            (CLOUD, "#22E3FF"), (STEM, "#4D8BFF"), (ROAD, "#FFC02E"), (SUN, "#22E3FF"),
            (WINGS, "#FF5CD6"),
        ])
    result["neon"] = (
        rect("url(#b)"),
        fit(f'<g filter="url(#g)">{tubes}</g>'
            + tubes.replace('stroke-width="16"', 'stroke-width="5" stroke-opacity="0.95"')
              .replace("#22E3FF", "#E4FCFF").replace("#4D8BFF", "#E3ECFF")
              .replace("#FFC02E", "#FFF6DE").replace("#FF5CD6", "#FFE6F8")),
        '<radialGradient id="b" cx="0.5" cy="0.5" r="0.6"><stop offset="0" stop-color="#1B1240"/>'
        '<stop offset="1" stop-color="#07060F"/></radialGradient>'
        '<filter id="g" x="-30%" y="-30%" width="160%" height="160%"><feGaussianBlur stdDeviation="26" result="a"/>'
        '<feGaussianBlur in="SourceGraphic" stdDeviation="9" result="b"/><feMerge><feMergeNode in="a"/>'
        '<feMergeNode in="b"/><feMergeNode in="SourceGraphic"/></feMerge></filter>',
    )
    grid = "".join(
        f'<path d="M{p} 0V1024M0 {p}H1024" stroke="#FFFFFF" stroke-opacity="{0.26 if p % 128 == 0 else 0.11}" '
        f'stroke-width="{3 if p % 128 == 0 else 2}"/>' for p in range(0, 1025, 32))
    guides = ('<g stroke="#FFFFFF" stroke-opacity="0.55" stroke-width="4" stroke-dasharray="16 12" fill="none">'
              '<circle cx="475" cy="306" r="193"/><circle cx="661" cy="476" r="202"/>'
              '<path d="M110 910H912M160 80V950"/></g>')
    result["blueprint"] = (
        rect("#1557B0") + grid,
        fit(guides + "".join(
            path(d, "#FFFFFF", f'fill-opacity="{o}" stroke="#FFFFFF" stroke-width="11" stroke-linejoin="round"')
            for d, o in [(CLOUD, 0.12), (STEM, 0.12), (ROAD, 0.26), (SUN, 0.12), (WINGS, 0.9)])
            + path(FOLD, "#1557B0", 'fill-opacity="0.55"')),
        "",
    )
    paper = "".join(f'<g filter="url(#p)">{path(d, c)}</g>' for d, c in [
        (CLOUD, "#5DB7DE"), (STEM, "#2F6F9F"), (SUN, "#5DB7DE"), (ROAD, "#F2B441"), (LANE, "#E8952F"),
        (WINGS, "#FFFDF7")]) + path(FOLD, "#CFE3EA") + path(UNDER, "#9DBBC6")
    result["paper"] = (
        rect("#F4EBDC") + path("M0 700 C220 620 420 780 640 690 S920 640 1024 700 V1024 H0 Z", "#EADCC5")
        + path("M0 820 C240 760 460 880 700 800 S940 780 1024 820 V1024 H0 Z", "#DFCDB0"),
        fit(paper), shadow("p", 12, 9, "#4B3A22", 0.42),
    )
    result["sunset"] = (
        rect("url(#b)"),
        fit(f'<g filter="url(#s)">{logo(cloud="#FFFFFF", stem="#FFE1D2", road="#7A1F5C", lane="#94306C", sun="#FFD66B", fold="#FFB08A", under="#D96A6A")}</g>'),
        gradient("b", [(0, "#FFB25E"), (0.5, "#FF6B6B"), (1, "#B83280")]) + shadow("s", 10, 14, "#5B123F", 0.3),
    )
    result["aurora"] = (
        rect("url(#b)"),
        fit("".join(path(d, "url(#a)") for d in (CLOUD, STEM, SUN)) + path(ROAD, "url(#r)")
            + path(WINGS, "#FFFFFF") + path(FOLD, "#BFD6FF") + path(UNDER, "#8EA6F0")),
        '<radialGradient id="b" cx="0.5" cy="0.45" r="0.6"><stop offset="0" stop-color="#143B4F"/>'
        '<stop offset="1" stop-color="#081420"/></radialGradient>'
        + gradient("a", [(0, "#5EEAD4"), (0.5, "#6AA8FF"), (1, "#C084FC")], 160, 200, 862, 800)
        + gradient("r", [(0, "#F9A8D4"), (1, "#C084FC")], 450, 362, 800, 910),
    )
    result["gold"] = (
        rect("url(#b)"),
        fit(f'<g filter="url(#s)">' + "".join(path(d, "url(#m)") for d in (CLOUD, STEM, SUN))
            + path(ROAD, "url(#n)") + path(WINGS, "#FFF6DA") + path(FOLD, "#D9A93A") + path(UNDER, "#9C6F16")
            + "</g>"),
        gradient("b", [(0, "#2B2318"), (1, "#0F0C08")])
        + gradient("m", [(0, "#FBE7A1"), (0.45, "#D9A93A"), (1, "#9C6F16")], 200, 113, 800, 910)
        + gradient("n", [(0, "#FFF3C4"), (0.5, "#F0C75E"), (1, "#C08A1E")], 400, 362, 800, 910)
        + shadow("s", 8, 10, "#000000", 0.55),
    )
    return result


def pixel_layers(size):
    """The pixel icon is the logo drawn on a coarse grid with a hard outline."""
    cells = 54
    big = render(svg(scaled(logo(), ADAPTIVE_SCALE * 1.03)), cells * 16)
    small = Image.new("RGBA", (cells, cells))
    palette = [tuple(int(v[i:i + 2], 16) for i in (1, 3, 5)) for v in set(BRAND.values())]
    for y in range(cells):
        for x in range(cells):
            box = big.crop((x * 16, y * 16, x * 16 + 16, y * 16 + 16)).resize((1, 1), Image.BOX)
            r, g, b, a = box.getpixel((0, 0))
            if a > 127:
                near = min(palette, key=lambda p: sum((u - v) ** 2 for u, v in zip(p, (r, g, b))))
                small.putpixel((x, y), (*near, 255))
    ground = Image.new("RGBA", (cells, cells))
    for y in range(cells):
        for x in range(cells):
            ground.putpixel((x, y), (30, 27, 75, 255) if (x // 2 + y // 2) % 2 else (36, 33, 88, 255))
    return ground.resize((size, size), Image.NEAREST), small.resize((size, size), Image.NEAREST)


def round_preview(background, foreground, size=256):
    """What a launcher shows: the middle 72 of 108, in a circle."""
    full = Image.alpha_composite(background, foreground)
    edge = full.width
    inset = edge // 6
    shown = full.crop((inset, inset, edge - inset, edge - inset)).resize((size, size), Image.LANCZOS)
    mask = Image.new("L", (size * 4, size * 4))
    ImageDraw.Draw(mask).ellipse((0, 0, size * 4 - 1, size * 4 - 1), fill=255)
    shown.putalpha(ImageChops.multiply(shown.getchannel("A"), mask.resize((size, size), Image.LANCZOS)))
    return shown


def app_icon(size, radius=0.0, scale=0.86):
    plate = f'<rect width="1024" height="1024" rx="{1024 * radius}" fill="{NIGHT}"/>'
    return render(svg(plate + scaled(logo(), scale)), size)


def wordmark(height):
    source = Image.open(UI / "raydrive_wordmark.webp").convert("RGBA")
    return source.resize((round(source.width * height / source.height), height), Image.LANCZOS)


def lockup(canvas, x, center_y, logo_height):
    mark = render(svg(logo()), round(logo_height * 1024 / 797))
    mark = mark.crop(mark.getbbox())
    canvas.alpha_composite(mark, (x, center_y - mark.height // 2))
    text = wordmark(round(logo_height * 0.62))
    canvas.alpha_composite(text, (x + mark.width + round(logo_height * 0.28), center_y - round(text.height * 0.40)))


def vector_drawable():
    parts = "\n".join(
        f'        <path\n            android:fillColor="@color/launcher_monet_{color}"\n'
        f'            android:pathData="{d}" />'
        for d, color in [(CLOUD, "cloud"), (STEM, "stem"), (ROAD, "road"), (LANE, "lane"), (SUN, "cloud"),
                         (WINGS, "plane"), (FOLD, "fold")])
    offset = 512 - 511 * ADAPTIVE_SCALE
    return f"""<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="1024"
    android:viewportHeight="1024">
    <group
        android:scaleX="{ADAPTIVE_SCALE}"
        android:scaleY="{ADAPTIVE_SCALE}"
        android:translateX="{offset:.2f}"
        android:translateY="{offset:.2f}">
{parts}
    </group>
</vector>
"""


def main():
    (BRANDING / "raydrive-logo.svg").write_text(svg(logo()).replace("<defs></defs>", "") + "\n")
    save(app_icon(512, radius=0.22, scale=0.8), BRANDING / "raydrive-app-icon.png")

    save(render(svg(scaled(logo(), ADAPTIVE_SCALE)), 432), RES / "drawable-nodpi/raydrive_launcher.webp")
    (RES / "drawable/ic_launcher_monet_foreground.xml").write_text(vector_drawable())
    save(app_icon(512, scale=0.8), ROOT / "android/src/main/ic_launcher-playstore.png")
    save(app_icon(512, radius=0.22, scale=0.8), UI / "ic_launcher.webp")

    mono = svg(scaled(silhouette(), ADAPTIVE_SCALE))
    for density, factor in [("mdpi", 1), ("hdpi", 1.5), ("xhdpi", 2), ("xxhdpi", 3), ("xxxhdpi", 4)]:
        save(render(mono, round(108 * factor)), RES / f"mipmap-{density}/ic_launcher_monochrome.webp")
        save(render(svg(scaled(silhouette(), 1.14)), round(24 * factor)),
             RES / f"drawable-{density}/ic_notification.webp")
    save(render(mono, 432), UI / "ic_launcher_monochrome.webp")

    layers = {name: (render(svg(back, defs=defs), 432), render(svg(front, defs=defs), 432))
              for name, (back, front, defs) in variants().items()}
    layers["pixel"] = pixel_layers(432)
    for name, (back, front) in layers.items():
        save(back, RES / f"mipmap-xxxhdpi/ic_launcher_{name}_background.webp")
        save(front, RES / f"mipmap-xxxhdpi/ic_launcher_{name}_foreground.webp")
        save(round_preview(back, front), DESKTOP / f"launcher_icon_{name}.png")
    save(app_icon(512, radius=0.22, scale=0.8), DESKTOP / "app_icon.png")

    for density, width, height in [("xhdpi", 320, 180), ("xxhdpi", 480, 270)]:
        banner = Image.new("RGBA", (width * 2, height * 2), NIGHT)
        lockup(banner, round(width * 0.24), height, round(height * 0.72))
        save(banner.resize((width, height), Image.LANCZOS).convert("RGB"),
             RES / f"drawable-{density}/tv_banner.webp")

    for size in (32, 64):
        save(app_icon(size, radius=0.22, scale=0.95), WEB / f"icon-{size}.png")
    save(app_icon(180, scale=0.82), WEB / "icon-180.png")
    save(app_icon(192, radius=0.22, scale=0.82), WEB / "icon-192.png")


if __name__ == "__main__":
    main()
