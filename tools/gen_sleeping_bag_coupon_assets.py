# -*- coding: utf-8 -*-
"""
生成「睡袋」与「折扣券」的物品贴图 + 物品模型 JSON。

- 睡袋：64x64 贴图图集（1 UV 单位 = 4px），配合 elements 立体物品模型（铺开的睡袋：绿色袋身 + 米色枕头），
  同一份模型既用于物品栏 / 手持展示，也用于玩家躺下时铺在地上的 ItemDisplay。
- 折扣券：16x16 平面贴图，generated 物品模型。

用法：python tools/gen_sleeping_bag_coupon_assets.py
"""
import json
import os

from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "src", "main",
                    "resources", "assets", "starrailexpress")
TEX_DIR = os.path.join(ROOT, "textures", "item")
MODEL_DIR = os.path.join(ROOT, "models", "item")

# 调色板
BAG_BASE = (46, 125, 91, 255)       # 袋身主色（深青绿）
BAG_DARK = (35, 100, 73, 255)       # 袋身缝线 / 阴影
BAG_LIGHT = (70, 160, 120, 255)     # 袋身高光
BAG_STRIPE = (240, 196, 96, 255)    # 袋身上的金色饰条
PILLOW_BASE = (242, 230, 201, 255)  # 枕头米色
PILLOW_SHADE = (214, 196, 158, 255)  # 枕头阴影
PILLOW_EDGE = (190, 170, 130, 255)  # 枕头边缘
BAG_BOTTOM = (30, 85, 62, 255)      # 底面（更暗）

# 票券配色
COUPON_PAPER = (255, 240, 222, 255)
COUPON_SHADE = (236, 205, 170, 255)
COUPON_EDGE = (196, 138, 60, 255)
COUPON_GOLD = (255, 196, 64, 255)
COUPON_RED = (214, 56, 72, 255)
COUPON_RED_DARK = (160, 32, 48, 255)
COUPON_INK = (92, 58, 24, 255)


def rect(draw, x0, y0, x1, y1, color):
    """在 [x0,x1) x [y0,y1) 区域填充颜色（像素坐标，右 / 下边界不含）。"""
    draw.rectangle([x0, y0, x1 - 1, y1 - 1], fill=color)


def unit(v):
    """UV 单位 -> 像素（64px 贴图 = 16 UV 单位，1 单位 = 4px）。"""
    return int(round(v * 4))


def gen_sleeping_bag():
    """
    图集布局（UV 单位，0~16）：
      - A 袋身顶面   u 0..12,  v 0..12   —— 绿色绗缝被面，靠近枕头处有金色饰条
      - B 枕头顶面   u 0..10,  v 12..16 —— 米色枕头
      - C 纯色深绿列 u 12..16, v 0..16  —— 用于底面 / 远看不见的面
    侧面（袋身 / 枕头）直接采样 A、B 的子区域，不额外占位。
    """
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    # ---- A：袋身顶面 ----
    rect(d, unit(0), unit(0), unit(12), unit(12), BAG_BASE)
    # 绗缝：方格被的缝线
    for y in range(unit(0) + 7, unit(12), 8):
        rect(d, unit(0), y, unit(12), y + 2, BAG_DARK)
    for x in range(unit(0) + 7, unit(12), 8):
        rect(d, x, unit(0), x + 2, unit(12), BAG_DARK)
    # 高光：上 / 左两条
    rect(d, unit(0), unit(0), unit(12), unit(0) + 2, BAG_LIGHT)
    rect(d, unit(0), unit(0), unit(0) + 2, unit(12), BAG_LIGHT)
    # 金色饰条：靠近枕头（v 大）一侧
    rect(d, unit(0), unit(10), unit(12), unit(10) + 3, BAG_STRIPE)
    rect(d, unit(0), unit(10) + 4, unit(12), unit(10) + 5, BAG_DARK)

    # ---- B：枕头顶面 ----
    rect(d, unit(0), unit(12), unit(10), unit(16), PILLOW_BASE)
    rect(d, unit(0), unit(12), unit(10), unit(12) + 2, PILLOW_EDGE)      # 上边
    rect(d, unit(0), unit(16) - 2, unit(10), unit(16), PILLOW_EDGE)      # 下边
    rect(d, unit(0), unit(12), unit(0) + 2, unit(16), PILLOW_EDGE)       # 左边
    rect(d, unit(10) - 2, unit(12), unit(10), unit(16), PILLOW_EDGE)     # 右边
    rect(d, unit(0) + 3, unit(13) + 2, unit(10) - 3, unit(13) + 4, PILLOW_SHADE)  # 褶皱阴影
    rect(d, unit(5), unit(12) + 3, unit(5) + 2, unit(16) - 3, PILLOW_SHADE)      # 竖向褶皱

    # ---- C：纯色深绿列（底面等）----
    rect(d, unit(12), unit(0), unit(16), unit(16), BAG_BOTTOM)

    path = os.path.join(TEX_DIR, "sleeping_bag.png")
    img.save(path)
    return path


def gen_sleeping_bag_model():
    body = {
        "from": [2, 6, 1],
        "to": [14, 8, 12.5],
        "faces": {
            "up": {"uv": [0, 0, 12, 11.5], "texture": "#bag"},
            "down": {"uv": [12, 0, 16, 16], "texture": "#bag"},
            # 南北侧面取 A 最下面两条（绿 + 金色饰条）
            "north": {"uv": [0, 9.5, 12, 11.5], "texture": "#bag"},
            "south": {"uv": [0, 9.5, 12, 11.5], "texture": "#bag"},
            "west": {"uv": [0.25, 9.5, 11.75, 11.5], "texture": "#bag"},
            "east": {"uv": [0.25, 9.5, 11.75, 11.5], "texture": "#bag"},
        },
    }
    pillow = {
        "from": [3, 6, 12],
        "to": [13, 8.5, 16],
        "faces": {
            "up": {"uv": [0, 12, 10, 16], "texture": "#bag"},
            "down": {"uv": [12, 0, 16, 16], "texture": "#bag"},
            # 枕头侧面取 B 最上面两条半（边框 + 米色）
            "north": {"uv": [0, 12, 10, 14.5], "texture": "#bag"},
            "south": {"uv": [0, 12, 10, 14.5], "texture": "#bag"},
            "west": {"uv": [3, 12, 7, 14.5], "texture": "#bag"},
            "east": {"uv": [3, 12, 7, 14.5], "texture": "#bag"},
        },
    }
    model = {
        "credit": "StarRail Express",
        "textures": {"bag": "starrailexpress:item/sleeping_bag", "particle": "starrailexpress:item/sleeping_bag"},
        "elements": [body, pillow],
        "display": {
            "gui": {"rotation": [28, 218, 0], "translation": [0, 1.5, 0], "scale": [1.0, 1.0, 1.0]},
            "ground": {"translation": [0, 3, 0], "scale": [0.5, 0.5, 0.5]},
            "head": {"rotation": [0, 180, 0], "translation": [0, 13, 7]},
            "thirdperson_righthand": {"rotation": [70, 0, 0], "translation": [0, 2.5, 0], "scale": [0.7, 0.7, 0.7]},
            "thirdperson_lefthand": {"rotation": [70, 0, 0], "translation": [0, 2.5, 0], "scale": [0.7, 0.7, 0.7]},
            "firstperson_righthand": {"rotation": [0, -40, 0], "translation": [0, 2, 0], "scale": [0.55, 0.55, 0.55]},
            "firstperson_lefthand": {"rotation": [0, 40, 0], "translation": [0, 2, 0], "scale": [0.55, 0.55, 0.55]},
        },
    }
    path = os.path.join(MODEL_DIR, "sleeping_bag.json")
    with open(path, "w", encoding="utf-8") as f:
        json.dump(model, f, indent=2, ensure_ascii=False)
        f.write("\n")
    return path


def gen_coupon():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    px = img.load()

    # 票券主体：x 1..15, y 2..14，左右各留 1px 透明
    rect(d, 1, 2, 15, 14, COUPON_PAPER)
    # 外框（金边）
    rect(d, 1, 2, 15, 3, COUPON_EDGE)
    rect(d, 1, 13, 15, 14, COUPON_EDGE)
    rect(d, 1, 2, 2, 14, COUPON_EDGE)
    rect(d, 14, 2, 15, 14, COUPON_EDGE)
    # 左右两侧的半圆缺口（票券撕口）
    for y in (7, 8):
        px[1, y] = (0, 0, 0, 0)
        px[14, y] = (0, 0, 0, 0)
    px[2, 7] = (0, 0, 0, 0)
    px[13, 7] = (0, 0, 0, 0)
    px[2, 8] = (0, 0, 0, 0)
    px[13, 8] = (0, 0, 0, 0)
    # 内部浅色底纹 + 左侧金色竖条（像票根）
    rect(d, 2, 3, 4, 13, COUPON_GOLD)
    rect(d, 3, 3, 4, 13, COUPON_EDGE)
    # 右侧红色圆形徽章（中间写「%」）
    rect(d, 9, 5, 14, 12, COUPON_RED)
    px[9, 5] = (0, 0, 0, 0)
    px[13, 5] = (0, 0, 0, 0)
    px[9, 11] = (0, 0, 0, 0)
    px[13, 11] = (0, 0, 0, 0)
    px[9, 6] = COUPON_RED_DARK
    px[13, 6] = COUPON_RED_DARK
    px[9, 10] = COUPON_RED_DARK
    px[13, 10] = COUPON_RED_DARK
    # 百分号：斜线 + 两个白点
    rect(d, 11, 6, 12, 7, (255, 255, 255, 255))
    rect(d, 12, 7, 13, 8, (255, 255, 255, 255))
    rect(d, 10, 8, 11, 9, (255, 255, 255, 255))
    px[10, 6] = (255, 255, 255, 255)
    px[12, 10] = (255, 255, 255, 255)
    # 左上角的几行「小字」
    rect(d, 5, 4, 8, 5, COUPON_INK)
    rect(d, 5, 6, 8, 7, COUPON_SHADE)
    rect(d, 5, 9, 8, 10, COUPON_INK)
    rect(d, 5, 11, 8, 12, COUPON_SHADE)

    path = os.path.join(TEX_DIR, "discount_coupon.png")
    img.save(path)

    model = {
        "parent": "minecraft:item/generated",
        "textures": {"layer0": "starrailexpress:item/discount_coupon"}
    }
    mpath = os.path.join(MODEL_DIR, "discount_coupon.json")
    with open(mpath, "w", encoding="utf-8") as f:
        json.dump(model, f, indent=2, ensure_ascii=False)
        f.write("\n")
    return path, mpath


if __name__ == "__main__":
    os.makedirs(TEX_DIR, exist_ok=True)
    os.makedirs(MODEL_DIR, exist_ok=True)
    print("sleeping_bag texture:", gen_sleeping_bag())
    print("sleeping_bag model  :", gen_sleeping_bag_model())
    print("discount_coupon      :", gen_coupon())
