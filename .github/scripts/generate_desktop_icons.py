#!/usr/bin/env python3
"""Generate platform-native RayDrive icons from the canonical RayDrive app icon."""
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / "assets" / "branding" / "raydrive-app-icon.png"
OUT = ROOT / "desktop" / "build" / "generated" / "icons"
OUT.mkdir(parents=True, exist_ok=True)

with Image.open(SOURCE) as source:
    image = source.convert("RGBA")
    image.save(OUT / "RayDrive.png", format="PNG")
    image.save(
        OUT / "RayDrive.ico",
        format="ICO",
        sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)],
    )
    image.save(OUT / "RayDrive.icns", format="ICNS")
print(f"Generated RayDrive desktop icons in {OUT}")
