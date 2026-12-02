# -*- coding: utf-8 -*-
"""
物品预览渲染器（纯 PIL，无需进游戏）：
  1. 用等距投影把 elements 物品模型（立方体 + 每面 UV）渲染成 PNG；
  2. 把 16x16 平面贴图按最近邻放大；
  3. 画一个商店价格提示的示意（折扣券行 + 消耗提示 + 折后价）。

用法：python tools/render_item_model_preview.py [输出目录]
"""
import json
import math
import os
import sys

from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "src", "main", "resources",
                    "assets", "starrailexpress")
OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                                                         "build", "preview")

FONT_CANDIDATES = [r"C:\Windows\Fonts\msyh.ttc", r"C:\Windows\Fonts\msyhbd.ttc", r"C:\Windows\Fonts\simhei.ttf",
                   r"C:\Windows\Fonts\simsun.ttc"]


def font(size):
    for p in FONT_CANDIDATES:
        if os.path.exists(p):
            return ImageFont.truetype(p, size)
    return ImageFont.load_default()


# ----------------------------------------------------------------------------
# 等距投影：相机在 (+x, +y, +z) 方向，可见面为 up / south / east
# ----------------------------------------------------------------------------
COS30 = math.cos(math.radians(30.0))
SIN30 = 0.5


class Iso:
    def __init__(self, k, ox, oy):
        self.k, self.ox, self.oy = k, ox, oy

    def project(self, p):
        x, y, z = p
        X = (x - z) * COS30 * self.k + self.ox
        Y = (x + z) * SIN30 * self.k - y * self.k + self.oy
        return (X, Y)


# 每个可见面：返回 (左上, 右上, 左下) 三个三维角点（从外侧看，左上 = 贴图 (u1,v1)）
def face_corners(f, el):
    x1, y1, z1 = el["from"]
    x2, y2, z2 = el["to"]
    if f == "up":
        return (x1, y2, z1), (x2, y2, z1), (x1, y2, z2)
    if f == "south":
        return (x1, y2, z2), (x2, y2, z2), (x1, y1, z2)
    if f == "east":
        return (x2, y2, z2), (x2, y2, z1), (x2, y1, z2)
    raise ValueError(f)


SHADE = {"up": 1.0, "south": 0.8, "east": 0.6}


def render_face(canvas, tex, iso, el, face, uv, scale):
    tl, tr, bl = face_corners(face, el)
    s_tl, s_tr, s_bl = iso.project(tl), iso.project(tr), iso.project(bl)
    s_br = (s_tr[0] + s_bl[0] - s_tl[0], s_tr[1] + s_bl[1] - s_tl[1])
    u1, v1, u2, v2 = [c * scale for c in uv]
    du, dv = u2 - u1, v2 - v1
    ex = (s_tr[0] - s_tl[0], s_tr[1] - s_tl[1])
    ey = (s_bl[0] - s_tl[0], s_bl[1] - s_tl[1])
    det = ex[0] * ey[1] - ex[1] * ey[0]
    if abs(det) < 1e-9:
        return
    # 屏幕坐标 -> (α, β)，再映射到贴图坐标
    # [ex ey] 的逆矩阵：(1/det) * [[ey1, -ey0], [-ex1, ex0]]
    a00, a01 = ey[1] / det, -ey[0] / det
    a10, a11 = -ex[1] / det, ex[0] / det
    # u = u1 + α*du ; v = v1 + β*dv ; α = a00*(X - s_tl.x) + a01*(Y - s_tl.y) ...
    coeff = (a00 * du, a01 * du, u1 - (a00 * du * s_tl[0] + a01 * du * s_tl[1]),
             a10 * dv, a11 * dv, v1 - (a10 * dv * s_tl[0] + a11 * dv * s_tl[1]))
    w, h = canvas.size
    layer = tex.transform((w, h), Image.AFFINE, coeff, resample=Image.NEAREST)
    mask = Image.new("L", (w, h), 0)
    ImageDraw.Draw(mask).polygon([s_tl, s_tr, s_br, s_bl], fill=255)
    if SHADE[face] < 1.0:
        # 按原版的面明暗（顶 1.0 / 南北 0.8 / 东西 0.6）叠一层半透明黑
        overlay = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        overlay.putalpha(mask.point(lambda m: int(m * (1 - SHADE[face]))))
        layer = Image.alpha_composite(layer, overlay)
    canvas.paste(layer, (0, 0), mask)


def render_model(model_path, tex_path, k=18, pad=24):
    model = json.load(open(model_path, encoding="utf-8"))
    tex = Image.open(tex_path).convert("RGBA")
    scale = tex.size[0] / 16.0
    extent = 16
    w = int(2 * extent * COS30 * k) + pad * 2
    h = int(2 * extent * SIN30 * k + extent * k) + pad * 2
    iso = Iso(k, w / 2, pad + extent * k)
    canvas = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    elements = sorted(model["elements"], key=lambda e: sum(e["from"][i] + e["to"][i] for i in range(3)))
    for el in elements:
        for face in ("up", "south", "east"):
            fd = el["faces"].get(face)
            if fd and "uv" in fd:
                render_face(canvas, tex, iso, el, face, fd["uv"], scale)
    return canvas


def checker(size, cell=16, a=(70, 70, 70, 255), b=(90, 90, 90, 255)):
    img = Image.new("RGBA", size, a)
    d = ImageDraw.Draw(img)
    for y in range(0, size[1], cell):
        for x in range(0, size[0], cell):
            if (x // cell + y // cell) % 2:
                d.rectangle([x, y, x + cell - 1, y + cell - 1], fill=b)
    return img


def upscale(path, factor):
    im = Image.open(path).convert("RGBA")
    return im.resize((im.size[0] * factor, im.size[1] * factor), Image.NEAREST)


def draw_tooltip(d, x, y, lines, fnt, bg=(16, 0, 16, 232), border=(80, 0, 255, 160)):
    """画一个 MC 风格的提示框：lines = [(文字, 颜色)]。返回 (宽, 高)。"""
    widths = [d.textlength(t, font=fnt) for t, _ in lines]
    w = int(max(widths)) + 20
    h = 12 * len(lines) + 6
    d.rectangle([x, y, x + w, y + h], fill=border)
    d.rectangle([x + 2, y + 2, x + w - 2, y + h - 2], fill=bg)
    for i, (t, c) in enumerate(lines):
        d.text((x + 10, y + 4 + 12 * i), t, font=fnt, fill=c)
    return w, h


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    os.makedirs(OUT, exist_ok=True)
    f_title = font(26)
    f_label = font(16)
    f_tip = font(15)

    # ---------------- 睡袋 ----------------
    bag = render_model(os.path.join(ROOT, "models", "item", "sleeping_bag.json"),
                       os.path.join(ROOT, "textures", "item", "sleeping_bag.png"), k=20)
    bag_bg = checker((max(bag.size[0] + 40, 640), bag.size[1] + 90))
    bag_bg.alpha_composite(bag, (20, 60))
    d = ImageDraw.Draw(bag_bg)
    d.text((20, 14), "睡袋 sleeping_bag · 3D 物品模型（等距预览）", font=f_title, fill=(255, 255, 255, 255))
    bag_bg.convert("RGB").save(os.path.join(OUT, "sleeping_bag_preview.png"))

    # 贴图图集
    atlas = upscale(os.path.join(ROOT, "textures", "item", "sleeping_bag.png"), 4)
    atlas_bg = checker((max(atlas.size[0] + 40, 640), atlas.size[1] + 70))
    atlas_bg.alpha_composite(atlas, (20, 50))
    d = ImageDraw.Draw(atlas_bg)
    d.text((20, 12), "sleeping_bag.png 贴图图集 64x64（放大 4 倍）", font=f_label, fill=(255, 255, 255, 255))
    atlas_bg.convert("RGB").save(os.path.join(OUT, "sleeping_bag_texture.png"))

    # ---------------- 折扣券 ----------------
    coupon = upscale(os.path.join(ROOT, "textures", "item", "discount_coupon.png"), 16)
    coupon_bg = checker((max(coupon.size[0] + 40, 640), coupon.size[1] + 90))
    coupon_bg.alpha_composite(coupon, (20, 60))
    d = ImageDraw.Draw(coupon_bg)
    d.text((20, 14), "折扣券 discount_coupon · 16x16 贴图（放大 16 倍）", font=f_title, fill=(255, 255, 255, 255))
    coupon_bg.convert("RGB").save(os.path.join(OUT, "discount_coupon_preview.png"))

    # ---------------- 商店价格提示示意 ----------------
    tip_w, tip_h = 720, 300
    tip = Image.new("RGBA", (tip_w, tip_h), (40, 44, 56, 255))
    d = ImageDraw.Draw(tip)
    global _tip_draw
    _tip_draw = d
    d.text((20, 12), "商店（LimitedInventoryScreen）购买提示示意", font=f_title, fill=(255, 255, 255, 255))
    coin = "\u25C8"
    # 没有折扣券：只有原价
    slot(40, 100, "knife")
    w1, h1 = draw_tooltip(d, 36, 100 - 4 - 18, [(coin + " 120", (255, 215, 0, 255))], f_tip)
    d.text((36 + w1 + 28, 100 + 6), "← 没有折扣券：显示原价 120 金币", font=f_label, fill=(200, 200, 200, 255))
    # 有折扣券：折扣行 + 消耗提示 + 折后价
    slot(40, 236, "knife")
    lines = [("折扣券 5 折（原价 120" + coin + "）", (255, 170, 0, 255)),
             ("购买将消耗 1 张折扣券", (170, 170, 170, 255)),
             (coin + " 60", (255, 215, 0, 255))]
    w2, h2 = draw_tooltip(d, 36, 236 - 4 - (12 * len(lines) + 6), lines, f_tip)
    d.text((36 + w2 + 28, 226), "← 持有 5 折券：显示券面折扣 + 原价 + 消耗提示，", font=f_label, fill=(200, 200, 200, 255))
    d.text((36 + w2 + 28, 250), "    价格变为折后价 60，购买后自动扣掉一张券", font=f_label, fill=(200, 200, 200, 255))
    tip.convert("RGB").save(os.path.join(OUT, "shop_tooltip_preview.png"))

    # ---------------- 合并总览（两行两列） ----------------
    names = ("sleeping_bag_preview.png", "discount_coupon_preview.png", "shop_tooltip_preview.png",
             "sleeping_bag_texture.png")
    parts = {n: Image.open(os.path.join(OUT, n)).convert("RGB") for n in names}
    gap = 24
    col_w = [max(parts[names[0]].size[0], parts[names[2]].size[0]),
             max(parts[names[1]].size[0], parts[names[3]].size[0])]
    row_h = [max(parts[names[0]].size[1], parts[names[1]].size[1]),
             max(parts[names[2]].size[1], parts[names[3]].size[1])]
    W = gap + col_w[0] + gap + col_w[1] + gap
    H = gap + row_h[0] + gap + row_h[1] + gap
    sheet = Image.new("RGB", (W, H), (28, 30, 38))
    positions = [(gap, gap), (gap + col_w[0] + gap, gap),
                 (gap, gap + row_h[0] + gap), (gap + col_w[0] + gap, gap + row_h[0] + gap)]
    for n, pos in zip(names, positions):
        sheet.paste(parts[n], pos)
    sheet.save(os.path.join(OUT, "items_preview.png"))
    print("previews written to", OUT)


def slot(x, y, name):
    """在全局 tip 画布上画一个 16x16 的占位物品格（画布由调用方的 d 提供，这里简化为独立绘制）。"""
    global _tip_draw
    d = _tip_draw
    d.rectangle([x, y, x + 31, y + 31], fill=(139, 139, 139, 255), outline=(55, 55, 55, 255))
    d.rectangle([x + 8, y + 8, x + 23, y + 23], fill=(200, 200, 210, 255))


_tip_draw = None

if __name__ == "__main__":
    main()
