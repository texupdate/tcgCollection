#!/usr/bin/env python3
from pathlib import Path
from PIL import Image, ImageOps, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
MAIN = ROOT / "android-offline" / "app" / "src" / "main"
SRC = MAIN / "icon_source.png"
RES = MAIN / "res"

LEGACY_SIZES = {
    "mipmap-mdpi": 48,
    "mipmap-hdpi": 72,
    "mipmap-xhdpi": 96,
    "mipmap-xxhdpi": 144,
    "mipmap-xxxhdpi": 192,
}


def ensure_dirs() -> None:
    for folder in LEGACY_SIZES:
        (RES / folder).mkdir(parents=True, exist_ok=True)
    (RES / "mipmap-anydpi-v26").mkdir(parents=True, exist_ok=True)
    (RES / "drawable").mkdir(parents=True, exist_ok=True)


def make_square_icon(src_img: Image.Image, size: int) -> Image.Image:
    canvas = Image.new("RGBA", (size, size), (12, 12, 12, 255))
    contained = ImageOps.contain(src_img, (int(size * 0.92), int(size * 0.92)), Image.Resampling.LANCZOS)
    x = (size - contained.width) // 2
    y = (size - contained.height) // 2
    canvas.paste(contained, (x, y), contained)
    return canvas


def make_foreground(src_img: Image.Image, size: int = 432) -> Image.Image:
    base = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    # Adaptive icon safe zone with margin so the rounded mask won't clip text.
    contained = ImageOps.contain(src_img, (int(size * 0.84), int(size * 0.84)), Image.Resampling.LANCZOS)
    x = (size - contained.width) // 2
    y = (size - contained.height) // 2
    base.paste(contained, (x, y), contained)

    # Subtle rounded frame to separate edges from launcher background.
    overlay = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    draw = ImageDraw.Draw(overlay)
    border = int(size * 0.015)
    draw.rounded_rectangle(
        [x, y, x + contained.width - 1, y + contained.height - 1],
        radius=int(size * 0.035),
        outline=(255, 140, 40, 180),
        width=max(border, 2),
    )
    base.alpha_composite(overlay)
    return base


def write_adaptive_xml() -> None:
    launcher_xml = """<?xml version=\"1.0\" encoding=\"utf-8\"?>
<adaptive-icon xmlns:android=\"http://schemas.android.com/apk/res/android\">
    <background android:drawable=\"@drawable/ic_launcher_background\" />
    <foreground android:drawable=\"@drawable/ic_launcher_foreground\" />
</adaptive-icon>
"""

    (RES / "mipmap-anydpi-v26" / "ic_launcher.xml").write_text(launcher_xml, encoding="utf-8")
    (RES / "mipmap-anydpi-v26" / "ic_launcher_round.xml").write_text(launcher_xml, encoding="utf-8")

    background_xml = """<?xml version=\"1.0\" encoding=\"utf-8\"?>
<shape xmlns:android=\"http://schemas.android.com/apk/res/android\" android:shape=\"rectangle\">
    <solid android:color=\"#101010\" />
</shape>
"""
    (RES / "drawable" / "ic_launcher_background.xml").write_text(background_xml, encoding="utf-8")


def main() -> None:
    if not SRC.exists():
        raise FileNotFoundError(f"Icon source not found: {SRC}")

    ensure_dirs()

    source = Image.open(SRC).convert("RGBA")

    for folder, size in LEGACY_SIZES.items():
        icon = make_square_icon(source, size)
        icon.save(RES / folder / "ic_launcher.png", format="PNG", optimize=True)
        icon.save(RES / folder / "ic_launcher_round.png", format="PNG", optimize=True)

    foreground = make_foreground(source, size=432)
    foreground.save(RES / "drawable" / "ic_launcher_foreground.png", format="PNG", optimize=True)

    write_adaptive_xml()

    print("Android icons generated successfully.")


if __name__ == "__main__":
    main()
