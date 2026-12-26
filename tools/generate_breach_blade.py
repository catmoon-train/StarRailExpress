"""生成裂隙短刃的 4×4 材质图集，顺序与 BladeRenderer 对应。"""
from pathlib import Path
from random import Random

from PIL import Image, ImageColor


COLORS = (
    '#111927', '#344761', '#809eb8', '#dbf3ff',
    '#222046', '#7965da', '#2197ba', '#e9ffff',
    '#142037', '#45516d', '#ff985f', '#ffffff',
    '#182839', '#5e779a', '#b2daef', '#102435',
)


def generate():
    rng = Random(413)
    atlas = Image.new('RGB', (64, 64))
    for i, color in enumerate(COLORS):
        rgb = ImageColor.getrgb(color)
        for y in range(16):
            for x in range(16):
                shine = 1.12 - y * .018 + rng.uniform(-.03, .03)
                if i == 8:  # 交织纹
                    shine = .66 if (x + y) % 6 < 2 or (x - y) % 6 < 2 else 1.28
                elif i in (3, 5, 6, 7, 11, 14):  # 晶面高光
                    shine += .22 if 12 <= x + y <= 16 else -.08
                elif i in (1, 2, 9, 13) and (x == 2 or y == 13):
                    shine *= .73
                pixel = tuple(min(255, round(c * shine)) for c in rgb)
                atlas.putpixel((i % 4 * 16 + x, i // 4 * 16 + y), pixel)
    output = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/noellesroles/textures/item/breach_blade.png'
    atlas.save(output)


if __name__ == '__main__':
    generate()
