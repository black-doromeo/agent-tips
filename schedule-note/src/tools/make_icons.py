#!/usr/bin/env python3
"""툭! 앱 아이콘 생성: 흰 배경에 파란 '툭!' 글자.
사용법: python3 tools/make_icons.py  (Pillow 필요: pip install pillow)
mipmap-* 폴더에 ic_launcher.png / ic_launcher_round.png를 만든다.
"""
import pathlib
from PIL import Image, ImageDraw, ImageFont

ROOT = pathlib.Path(__file__).resolve().parent.parent
SIZES = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
FONT_CANDIDATES = [
    "/usr/share/fonts/truetype/noto/NotoSansCJK-Bold.ttc",
    "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc",
    "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
    "/System/Library/Fonts/AppleSDGothicNeo.ttc",
    "C:/Windows/Fonts/malgunbd.ttf",
]

def font(size):
    for path in FONT_CANDIDATES:
        if pathlib.Path(path).exists():
            return ImageFont.truetype(path, size)
    return ImageFont.load_default()

for density, px in SIZES.items():
    img = Image.new("RGB", (px, px), "white")
    d = ImageDraw.Draw(img)
    f = font(int(px * 0.52))
    d.text((px / 2, px / 2), "툭!", font=f, fill=(30, 90, 220), anchor="mm")
    out = ROOT / "app/src/main/res" / f"mipmap-{density}"
    out.mkdir(parents=True, exist_ok=True)
    img.save(out / "ic_launcher.png")
    img.save(out / "ic_launcher_round.png")
    print("wrote", out)

# 적응형 아이콘 전경(투명 배경, 글자만)
fg = Image.new("RGBA", (432, 432), (0, 0, 0, 0))
d = ImageDraw.Draw(fg)
d.text((216, 216), "툭!", font=font(200), fill=(30, 90, 220, 255), anchor="mm")
out = ROOT / "app/src/main/res/drawable-xxxhdpi"
out.mkdir(parents=True, exist_ok=True)
fg.save(out / "ic_launcher_foreground.png")
print("wrote", out)
