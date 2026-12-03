"""生成「激光轰击中心」方块材质（16x16 像素风，红色激光发射器）。"""
from PIL import Image
import random

random.seed(11)
SIZE = 16
img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 255))
px = img.load()

# ── 1. 深色金属底板（带轻微噪点，避免大面积纯色） ──
BASE = [(40, 44, 52), (45, 50, 58), (36, 40, 47)]
for y in range(SIZE):
    for x in range(SIZE):
        c = BASE[random.randint(0, 2)]
        # 上/左受光，下/右背光
        if y == 0 or x == 0:
            c = tuple(min(255, v + 20) for v in c)
        if y == SIZE - 1 or x == SIZE - 1:
            c = tuple(max(0, v - 16) for v in c)
        px[x, y] = (*c, 255)

# ── 2. 内嵌面板边框 ──
for i in range(1, SIZE - 1):
    if i not in (7, 8):
        px[i, 1] = (62, 68, 78, 255)
        px[i, SIZE - 2] = (28, 32, 38, 255)
        px[1, i] = (62, 68, 78, 255)
        px[SIZE - 2, i] = (28, 32, 38, 255)

# ── 3. 中央红色发射透镜（同心圆，越靠中心越亮） ──
CX = CY = 7.5
for y in range(SIZE):
    for x in range(SIZE):
        d = ((x - CX) ** 2 + (y - CY) ** 2) ** 0.5
        if d <= 4.6:
            if d <= 1.2:
                c = (255, 238, 220)
            elif d <= 2.2:
                c = (255, 112, 74)
            elif d <= 3.2:
                c = (206, 30, 20)
            else:
                c = (94, 12, 10)
            px[x, y] = (*c, 255)

# 镜片高光（左上角一点点反光，让方块有体积感）
for (hx, hy) in ((5, 5), (6, 5), (5, 6)):
    px[hx, hy] = (255, 176, 150, 255)

# ── 4. 四角固定螺栓 ──
for (bx, by) in ((3, 3), (12, 3), (3, 12), (12, 12)):
    px[bx, by] = (150, 160, 172, 255)
    px[bx + 1, by] = (96, 104, 114, 255)
    px[bx, by + 1] = (96, 104, 114, 255)
    px[bx + 1, by + 1] = (68, 74, 84, 255)

# ── 5. 边缘红色瞄准刻度（提示"这是激光落点"） ──
for (tx, ty) in ((7, 0), (8, 0), (7, 15), (8, 15), (0, 7), (0, 8), (15, 7), (15, 8)):
    px[tx, ty] = (255, 58, 44, 255)

img.save(r"d:\gengxin\StarRailExpress\src\main\resources\assets\noellesroles\textures\block\laser_strike_center.png")
print("ok")
