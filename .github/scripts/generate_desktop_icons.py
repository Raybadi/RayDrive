#!/usr/bin/env python3
"""Generate platform-native RayDrive icons from the canonical RayDrive PNG."""
from pathlib import Path
import shutil
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / "assets" / "branding" / "raydrive-icon.webp"
OUT = ROOT / "desktop" / "build" / "generated" / "icons"
OUT.mkdir(parents=True, exist_ok=True)

with Image.open(SOURCE) as source:
    image = source.convert("RGBA")
    image.save(OUT / "RayDrive.png", format="PNG")
    shutil.copy2(OUT / "RayDrive.png", ROOT / "desktop" / "src" / "main" / "composeResources" / "drawable" / "app_icon.png")
    shutil.copy2(SOURCE, ROOT / "ui" / "src" / "commonMain" / "composeResources" / "drawable" / "ic_launcher.webp")
    image.save(
        OUT / "RayDrive.ico",
        format="ICO",
        sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)],
    )
    image.save(OUT / "RayDrive.icns", format="ICNS")
print(f"Generated RayDrive desktop icons in {OUT}")
