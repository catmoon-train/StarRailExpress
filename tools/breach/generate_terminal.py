"""浮港悬城。python -X utf8 tools/breach/generate_terminal.py [--check]

只依赖标准库。原点为钟塔基底中心，正 Z 朝攻方，矩形含两端。高度以半砖为单位，
每列只有一层街面；断崖、房屋和掩体的补集压成雷达矩形，不让二维部署区跨层串通。
--check 不写文件，逐格解码校验内置包、台阶、路线、枪线及封烟口。
"""
import argparse
import hashlib
import io
import itertools
import json
import struct
import zlib
from collections import deque
from pathlib import Path
from random import Random

TARGET = Path(__file__).resolve().parents[2] / 'src/main/resources/breach/skyharbor.sremap'
X, Z, TOP = 52, 56, 23
SIZE = (2*X+1, TOP+1, 2*Z+1)
SEED = 0xF10A71
STONE, STRUT, DARK = 'smooth_stone', 'polished_deepslate', 'deepslate_tiles'
WHITE, IVORY, GOLD = 'smooth_quartz', 'smooth_sandstone', 'gold_block'
LIGHT, WARM = 'sea_lantern', 'ochre_froglight'
WEST, EAST, MID = 'orange_concrete', 'cyan_concrete', 'purple_concrete'
BRASS, TEAL, INK = 'waxed_cut_copper', 'waxed_oxidized_cut_copper', 'blue_terracotta'
RED, BLUE = 'red_concrete', 'blue_concrete'
A = ('.#.', '#.#', '###', '#.#', '#.#')
B = ('##.', '#.#', '##.', '#.#', '##.')
M = ('#...#', '##.##', '#.#.#', '#...#', '#...#')
# 中心 X、光幕 Z、半宽、路色。南三门，北五门；小路直入包点而非回接大路。
GATES = ((-38, 28, 3, WEST), (0, 20, 3, MID), (39, 28, 3, EAST),
         (-41, -6, 3, WEST), (-21, -10, 2, WEST), (0, -16, 3, MID),
         (20, -10, 2, EAST), (39, -6, 3, EAST))
blocks, zones, streets, lifts = {}, [], set(), {}


def rect(x, z, a, c):
    return itertools.product(range(min(x, a), max(x, a)+1), range(min(z, c), max(z, c)+1))


def zone(kind, x, y, z, a, b, c):
    zones.append([kind, min(x, a)+X, y, min(z, c)+Z, max(x, a)+X, b, max(z, c)+Z])


def fill(x, y, z, a, b, c, material):
    assert max(abs(x), abs(a)) <= X and max(abs(z), abs(c)) <= Z and 0 <= y <= b <= TOP
    for i, k in rect(x, z, a, c):
        for j in range(y, b+1):
            blocks[i, j, k] = material


def road(*boxes):
    for box in boxes:
        streets.update(rect(*box))


def cut(*boxes):
    for box in boxes:
        streets.difference_update(rect(*box))


def landscape():
    zone(0, -X, 0, -Z, X, TOP, Z)
    # 两座渡台、跨谷分流桥和北岸回防环。两条后门与两条内廊分开接入包点。
    for s in (-1, 1):
        road((-12, 41*s, 12, 53*s), (-10, 54*s, 10, 54*s))
        zone(4 if s > 0 else 5, -10, 1, 46*s, 10, 4, 54*s)
        road((12*s, 37, 24*s, 45), (21*s, 34, 39*s, 41), (32*s, 31, 45*s, 38),
             (12*s, -47, 32*s, -41), (29*s, -43, 40*s, -37), (31*s, -37, 37*s, -34))
        cut((21*s, 40, 24*s, 45), (26*s, -47, 29*s, -45))
    road((-8, 24, 8, 41), (-3, 17, 3, 23), (-8, -41, 8, -20), (-3, -19, 3, -13),
         (-41, 23, -35, 31), (36, 24, 42, 31), (-19, -31, -8, -27), (8, -29, 19, -25))
    cut((-3, 36, 3, 40), (-8, 27, -3, 30), (3, 29, 8, 32),
        (-3, -45, 3, -41), (-8, -36, -4, -33), (3, -24, 8, -21), (-2, -31, 1, -26))
    # 西岸帆锚场。不对称双肩，长街从西南高台落下；向东的侧门贴着市集。
    road((-44, -33, -19, -14), (-48, -29, -45, -17), (-44, -13, -38, -3), (-23, -13, -19, -8))
    cut((-41, -23, -37, -20), (-27, -26, -24, -22), (-34, -17, -30, -14), (-42, -33, -38, -30))
    zone(2, -36, 1, -26, -28, 3, -18)
    # 东岸潮汐天井。后门偏心，进门遇分水墙；短桥比外沿水渠高两格。
    road((18, -33, 45, -15), (46, -33, 48, -21), (36, -14, 42, -4), (18, -14, 22, -8))
    cut((18, -33, 23, -31), (25, -22, 28, -18), (38, -27, 41, -23), (32, -30, 37, -27),
        (42, -20, 45, -15), (30, -17, 33, -15))
    zone(3, 29, 1, -26, 37, 3, -18)
    # 钟塔两侧错层，四条切入支路。北穿钟楼广场可断回防，南穿双拱可在开阔面换边。
    road((-8, -12, 7, -8), (-10, -7, 10, 14), (-8, 15, 8, 16),
         (-16, -5, -11, -1), (-16, 8, -11, 12), (11, -4, 16, 0), (11, 10, 16, 14))
    cut((-4, -4, 4, 4), (-3, 9, 1, 13), (8, 5, 10, 7))
    road((-24, -7, -16, 13), (-32, 9, -25, 13), (16, -7, 25, 14), (26, 10, 32, 14))
    cut((-24, 0, -20, 4), (16, 2, 20, 6))
    # 西路沿锚礁内折，东路在断隙外侧绕行；开幕门之间没有直线狙击缝。
    road((-47, -2, -32, 22), (32, -3, 48, 23))
    cut((-47, 6, -37, 12), (-35, 17, -32, 21), (-43, 16, -40, 19), (-35, 0, -32, 4),
        (32, 2, 42, 7), (43, 15, 48, 21), (36, 14, 39, 18), (45, -3, 48, -1), (48, 2, 48, 7))
    # 半砖铺成连续斜坡，无需连跳。每一格从本地高程直接求值，桥侧亦不产生断阶。
    mesas = [(-47, -10, -32, -2, 4), (16, -11, 24, -6, 4), (42, 3, 48, 6, 4),
             (-10, -3, -5, 4, 3), (-24, -47, -18, -41, 2), (12, -29, 15, -25, 2),
             (-24, 37, -18, 45, 3), (18, 37, 24, 45, 3)]
    for x, z in streets:
        lifts[x, z] = max(0, *(h-max(0, i-x, x-a, k-z, z-c) for i, k, a, c, h in mesas))


def walls():
    # 合并上下相同的截面；纯虚空也明确标作不可达，部署洪泛不会越过悬崖。
    running = {}
    for z in range(-Z, Z+2):
        row = []
        if z <= Z:
            for solid, group in itertools.groupby(range(-X, X+1), lambda x: (x, z) not in streets):
                if solid:
                    line = list(group)
                    row.append((line[0], line[-1]))
        for x, a in list(running):
            if (x, a) not in row:
                zone(1, x, 0, running.pop((x, a)), a, TOP, z-1)
        for span in row:
            running.setdefault(span, z)


def pave():
    rng = Random(SEED)
    for x, z in sorted(streets):
        h = lifts[x, z]
        rim = any((x+i, z+k) not in streets for i, k in ((1, 0), (-1, 0), (0, 1), (0, -1)))
        stone, accent, lamp = (IVORY, BRASS, WARM) if x < -10 else (STONE, TEAL if x > 10 else INK, LIGHT)
        mat = stone if rng.randrange(13) else ('cut_sandstone' if stone == IVORY else 'polished_andesite')
        if rim:
            mat = lamp if (x+z) % 7 == 0 else accent
        elif x % 6 == 0 and z % 6 == 0:
            mat = 'chiseled_sandstone' if x < -10 else 'chiseled_quartz_block'
        if h % 2:
            mat = 'smooth_sandstone_slab' if x < -10 else 'smooth_quartz_slab'
        fill(x, 0, z, x, (h+1)//2, z, STRUT)
        blocks[x, (h+1)//2, z] = mat
        # 透空栈桥的玻璃贯穿整个桥面厚度，保留横梁和实心路肩；不改变任何格的落脚高度。
        window = (14 <= abs(x) <= 24 and -45 <= z <= -43
                  or 26 <= abs(x) <= 31 and abs(z-(11 if x < 0 else 12)) <= 1)
        aqueduct = 44 <= x <= 46 and 3 <= z <= 6
        if h % 2 == 0 and ((window and x % 4) or (aqueduct and z != 5)):
            fill(x, 0, z, x, h//2, z, 'orange_stained_glass' if x < 0 else 'light_blue_stained_glass')
    for s, cx, paint, letter in ((-1, -32, WEST, A), (1, 33, EAST, B)):
        # 包点嵌双色罗盘、十字刻度和大字，边界与可安装范围完全重合。
        for i, k in rect(-4, -4, 4, 4):
            r = max(abs(i), abs(k))
            mat = (LIGHT if not i*k or abs(i*k) == 16 else paint) if r == 4 else DARK if r == 3 else STRUT
            blocks[cx+i, 0, -22+k] = mat
        for row, line in enumerate(letter):
            for col, pixel in enumerate(line):
                if pixel == '#':
                    blocks[cx+col-1, 0, row-24] = paint
        # 出生区地毯上的三向脊线分别指向同色门，前端菱形留给核心。
        team = RED if s > 0 else BLUE
        for i, k in rect(-10, -4, 10, 4):
            mat = 'polished_blackstone' if abs(i) < 10 and abs(k) < 4 else team
            if abs(k) == 4 and i % 5 == 0:
                mat = LIGHT
            if abs(i)+abs(k+1) == 3:
                mat = WHITE
            blocks[i, 0, (50+k)*s] = mat
        for i in range(-2, 3):
            blocks[i, 0, (44+abs(i))*s] = MID
            for t in (-1, 1):
                blocks[(8-abs(i))*t, 0, 49*s+i] = WEST if t < 0 else EAST
    for x, z in rect(-10, -9, 10, 9):
        if (x, z) in streets and 48 <= x*x+z*z <= 62 and lifts[x, z] % 2 == 0:
            blocks[x, lifts[x, z]//2, z] = GOLD if not x*z else MID


def tenement(x, z, a, c, height, paint, roof):
    # 逐栋起檐：石砌基脚、带拱窗框的灰泥墙、窄腰线、错落金属坡顶和屋脊灯。
    along = a-x > c-z
    warm = paint in (WEST, RED)
    base, lamp = (IVORY, WARM) if warm else (WHITE, LIGHT)
    stucco = {WEST: 'yellow_terracotta', EAST: 'light_blue_terracotta', MID: 'purple_terracotta',
              RED: 'red_terracotta', BLUE: INK}[paint]
    for i, k in rect(x, z, a, c):
        assert (i, k) not in streets, (i, k)
        side = i in (x, a) or k in (z, c)
        u = i-x if k in (z, c) else k-z
        rib = (i in (x, a) and k in (z, c)) or u % 5 == 0
        for y in range(height+1):
            mat = base
            if y <= 1:
                mat = STRUT
            elif y in (2, 6, height-1):
                mat = roof if not rib else 'chiseled_quartz_block'
            elif side:
                if rib:
                    mat = 'quartz_pillar'
                elif u % 5 in (2, 3) and y in (4, 5, 8, 9, 12, 13):
                    mat = lamp if (u+y) % 7 == 0 else INK if warm else DARK
                elif y not in (3, 7, height):
                    mat = stucco
            blocks[i, y, k] = mat
        rise = min(3, k-z, c-k) if along else min(3, i-x, a-i)
        fill(i, height+1, k, i, height+1+rise, k, roof)
        if i in (x, a) and k in (z, c):
            blocks[i, height+2, k] = lamp


def quarter():
    for s, color, roof in ((-1, WEST, BRASS), (1, EAST, TEAL)):
        for lo, z, hi, c, h, coat in (
                (9, -40, 17, -32, 12, BLUE), (4, -19, 8, -13, 11, MID),
                (11, -17, 15, -6, 14, color), (11, 1, 15, 7, 11, MID),
                (4, 17, 8, 23, 12, MID), (9, 23, 15, 36, 10, RED),
                (26, -13, 31, -5, 11, color), (26, -4, 31, 7, 15, color),
                (27, 15, 31, 25, 10, color), (32, 24, 34, 30, 12, color),
                (44, 24, 48, 30, 10, color)):
            tenement(min(s*lo, s*hi), z, max(s*lo, s*hi), c, h, coat, roof)
    tenement(-47, -13, -45, -5, 11, WEST, BRASS)
    tenement(-37, -13, -32, -4, 14, WEST, BRASS)
    tenement(32, -14, 35, -5, 10, EAST, TEAL)
    tenement(43, -14, 48, -4, 14, EAST, TEAL)
    tenement(-44, 6, -37, 12, 9, WEST, BRASS)
    tenement(32, 2, 42, 7, 10, EAST, TEAL)
    tenement(-24, 0, -20, 4, 10, WEST, BRASS)
    tenement(16, 2, 20, 6, 12, EAST, TEAL)


def kiosk(x, z, a, c, h, color):
    # 石座货亭、百叶箱和切角花坛。中矮掩体可被升空技能利用，顶面没有空洞。
    warm = color in (WEST, RED)
    rim, body, lamp = (BRASS, 'cut_sandstone', WARM) if warm else (TEAL, 'prismarine_bricks', LIGHT)
    for i, k in rect(x, z, a, c):
        assert (i, k) not in streets
        corner = i in (x, a) and k in (z, c)
        fill(i, 0, k, i, h, k, STRUT if corner else body)
        blocks[i, 1, k] = DARK
        blocks[i, h-1, k] = lamp if corner else color
        blocks[i, h, k] = rim if i in (x, a) or k in (z, c) else 'moss_block'
    if h >= 4:
        for i in (x, a):
            for k in (z, c):
                fill(i, h+1, k, i, h+3, k, 'quartz_pillar')
        for i in range(x-1, a+2):
            y = h+4+min(i-x+1, a+1-i, 2)
            fill(i, y, z-1, i, y, c+1, color if i % 2 else WHITE)


def markets():
    for x, z, a, c, h, tint in (
            (-3, 36, 3, 40, 4, RED), (-8, 27, -3, 30, 3, MID), (3, 29, 8, 32, 4, RED),
            (-3, -45, 3, -41, 4, BLUE), (-8, -36, -4, -33, 3, BLUE), (3, -24, 8, -21, 4, MID),
            (-41, -23, -37, -20, 4, WEST), (-27, -26, -24, -22, 3, WEST),
            (-34, -17, -30, -14, 4, WEST), (-42, -33, -38, -30, 3, WEST),
            (25, -22, 28, -18, 4, EAST), (38, -27, 41, -23, 3, EAST), (32, -30, 37, -27, 4, EAST),
            (42, -20, 45, -15, 4, EAST), (30, -17, 33, -15, 3, EAST),
            (-3, 9, 1, 13, 3, MID), (8, 5, 10, 7, 4, MID), (-35, 17, -32, 21, 4, WEST),
            (-2, -31, 1, -26, 4, BLUE),
            (-43, 16, -40, 19, 3, WEST), (-35, 0, -32, 4, 4, WEST), (36, 14, 39, 18, 4, EAST)):
        kiosk(x, z, a, c, h, tint)
    for s in (-1, 1):
        kiosk(21*s, 40, 24*s, 45, 5, RED)
        kiosk(26*s, -47, 29*s, -45, 4, BLUE)


def arch(x, z, r, color, rise=0, across=False):
    # 两侧肩石沉入非道路格；街口拱脚净高最少四格，不在通道内塞细柱。
    for t in range(-r-1, r+2):
        i, k = (x, z+t) if across else (x+t, z)
        d = r-abs(t)
        if d < 0:
            assert (i, k) not in streets, (i, k)
            fill(i, 0, k, i, 8+rise, k, 'quartz_pillar')
            for y, mat in ((1, STRUT), (4, color), (5, GOLD), (8, LIGHT)):
                blocks[i, y+rise, k] = mat
        else:
            y = 5+rise+min(2, d)
            fill(i, y, k, i, 8+rise, k, WHITE)
            blocks[i, y, k] = LIGHT if t == 0 else color


def portals():
    for x, z, r, color in GATES:
        h = lifts[x, z]//2
        zone(6, x-r, h+1, z, x+r, h+4, z)
        arch(x, z, r, color, h)
        fill(x-r, h, z, x+r, h, z, LIGHT)
        fill(x-r, h+5, z, x+r, h+11, z, color)
        # 区域字标正反各排一次，避免从北边看 B 是反字。长门双金钉，短门单金钉。
        letter = A if x < 0 else B if x > 0 else M
        for s in (-1, 1):
            arch(x, z+s, r, color, h)
            fill(x-r, h+7, z+s, x+r, h+12, z+s, DARK)
            fill(x-r, h+12, z+s, x+r, h+12, z+s, color)
            for row, line in enumerate(letter):
                for col, pixel in enumerate(line):
                    if pixel == '#':
                        blocks[x+(col-len(line)//2)*s, h+11-row, z+s] = WARM if x < 0 else LIGHT
            for i in range(r-1):
                blocks[x+r*s, h+8+2*i, z+s] = GOLD
    for x in (-30, -27):
        arch(x, 11, 2, WEST, across=True)
    for x in (27, 30):
        arch(x, 12, 2, EAST, across=True)
    for s, color in ((-1, WEST), (1, EAST)):
        for x in (11, 14):
            arch(s*x, -3 if s < 0 else -2, 2, color, 2, True)
            arch(s*x, 10 if s < 0 else 12, 2, color, 0, True)
            arch(s*x, -29 if s < 0 else -27, 2, color, 1, True)
        for x in (15, 19):
            arch(s*x, 41, 4, RED, 2, True)
            arch(s*x, -44, 3, BLUE, 1, True)
    for z in (3, 5, 7):
        arch(45, z, 2, EAST, 2)


def clock():
    # 四面机械钟，连拱飞扶壁、明暗相间的铜刻度、叠涩穹顶与悬针。
    fill(-4, 0, -4, 4, 17, 4, 'quartz_bricks')
    for y in (1, 7, 9, 17):
        fill(-4, y, -4, 4, y, 4, INK)
    for i, k in itertools.product((-4, 4), repeat=2):
        fill(i, 2, k, i, 17, k, 'quartz_pillar')
        for y in (3, 8, 16):
            blocks[i, y, k] = WARM
    for s in (-1, 1):
        for swap in (False, True):
            def face(t, y, mat):
                i, k = (4*s, -t*s) if swap else (t*s, 4*s)
                blocks[i, y, k] = mat
            for t, j in rect(-4, -4, 4, 4):
                d = t*t+j*j
                if d <= 18:
                    face(t, 13+j, WARM if d <= 10 else GOLD if not t*j else BRASS)
            for i, j in ((-2, 2), (-1, 1), (0, 0), (1, 0), (2, 1), (3, 1)):
                face(i, 13+j, DARK)
            for t in range(-2, 3):
                for y in range(2, 7-abs(t)):
                    face(t, y, BRASS if y == 6-abs(t) else LIGHT if t == 0 else MID)
        for z in (2, 4):
            for i in range(5, 12):
                y = 8+min(2, i-5, 11-i)
                fill(i*s, y, z, i*s, y+1, z, WHITE)
                blocks[i*s, y, z] = WARM if i == 8 else BRASS
    for y, r in enumerate((5, 4, 4, 3, 2, 0), 18):
        for x, z in rect(-r, -r, r, r):
            if x*x+z*z <= r*r+1:
                blocks[x, y, z] = LIGHT if not r else GOLD if not x*z else TEAL


def moorings():
    # 西翼飞艇：两条气囊束带、浮舱、尾翼和逐段下垂的缆绳，透过栈桥护栏能看见船底。
    for i, k in rect(-5, -10, 5, 10):
        for j in range(-4, 5):
            if 16*i*i+4*k*k+25*j*j <= 400:
                mat = BRASS if abs(k) in (4, 8) else IVORY if j in (0, 1) else 'yellow_concrete' if j > 1 else WEST
                blocks[-46+i, 16+j, 9+k] = mat
    fill(-48, 9, 6, -45, 10, 12, 'dark_oak_planks')
    for i, k in itertools.product((-48, -45), (6, 12)):
        fill(i, 10, k, i, 13, k, STRUT)
        blocks[i, 9, k] = WARM
    for d in range(5):
        fill(-46, 16, 17+d, -46, 18+d, 17+d, RED if d % 2 else WHITE)
        blocks[-45+d, 8-d//2, 9] = STRUT
    # 帆锚场的双桅反曲风帆，风帆中脊仅在垂直投影上经过安装区。
    for x in (-40, -25):
        fill(x, 4, -22, x, 17, -22, 'stripped_dark_oak_log')
        fill(x, 18, -22, x+2, 18, -22, RED)
    for i in range(16):
        for k in range(-min(5, i+1, 16-i), min(5, i+1, 16-i)+1):
            y = 11+abs(8-i)//2+abs(k)//3
            blocks[i-40, y, k-22] = WEST if (i+k) % 5 == 0 else IVORY
    # 东岸双轴潮汐仪：脚下水纹、悬挂水滴、赤道白环和倾斜刻度盘。玻璃水帘不引入流体。
    for i, k in rect(-8, -8, 8, 8):
        d = i*i+k*k
        if 52 <= d <= 69:
            blocks[33+i, 13, -22+k] = TEAL if i*k else LIGHT
        if 32 <= d <= 43:
            blocks[33+i, 14+k, -22+k//2] = GOLD if i*k else LIGHT
        if d <= 6:
            for y in range(11+d//2, 18-d//2):
                blocks[33+i, y, -22+k] = 'cyan_stained_glass' if d else LIGHT
    for x, z in ((27, -20), (35, -28), (40, -25)):
        fill(x, 4, z, x, 13, z, 'dark_prismarine')
        blocks[x, 14, z] = LIGHT
    for z in (3, 5, 7):
        fill(39, 9, z, 42, 9, z, TEAL)
        fill(39, 1, z, 39, 8, z, 'light_blue_stained_glass')


def skyline():
    # 两岸边界外独立的浮石宅岛。底部收尖、窗灯和风车叶片可从桥上辨认方向。
    for s, t in itertools.product((-1, 1), repeat=2):
        x, z = 45*s, 49*t
        color, roof = (WEST, BRASS) if s < 0 else (EAST, TEAL)
        for y in range(1, 7):
            for i, k in rect(-y, -y, y, y):
                if i*i+k*k <= y*y:
                    blocks[x+i, y, z+k] = 'moss_block' if y == 6 else 'tuff_bricks' if y > 3 else DARK
        fill(x-3, 7, z-3, x+3, 13, z+3, IVORY if s < 0 else WHITE)
        for i in (-2, 0, 2):
            fill(x+i, 9, z-3*t, x+i, 10, z-3*t, WARM)
        for i in range(5):
            fill(x-4+i, 14+i, z-4, x+4-i, 14+i, z+4, roof)
        for i in (-1, 1):
            for j in range(1, 6):
                blocks[x+j*i, 14+i*(j//3), z-5*t] = color
                blocks[x-i*(j//3), 14+j*i, z-5*t] = color
        fill(x, 14, z-5*t, x, 14, z, GOLD)
    for s in (-1, 1):
        # 出生渡台背后的阶梯式帆棚，三角肋从侧墩升起。
        team = RED if s > 0 else BLUE
        for i in range(-12, 13):
            y = 12-abs(i)//2
            fill(i, y, 46*s, i, y, 54*s, 'white_stained_glass')
            for k in (46, 50, 54):
                blocks[i, y, k*s] = team if i % 4 else LIGHT
        for i in (-13, 13):
            for k in (46, 50, 54):
                fill(i, 5 if k == 46 and s < 0 else 0, k*s, i, 7, k*s, team)
                blocks[i, 8, k*s] = WARM


def wayfinding():
    # 从交叉口看向下一座拱门。折线地插和悬吊灯箱分别照顾平视与俯视的玩家。
    for x, z, dx, dz, color in ((-38, 34, 0, -1, WEST), (39, 34, 0, -1, EAST),
                                (0, 25, 0, -1, MID), (0, -22, 0, 1, MID),
                                (-21, -4, 0, -1, WEST), (20, -5, 0, -1, EAST),
                                (-8, 10, -1, 0, WEST), (7, 12, 1, 0, EAST),
                                (-7, -29, -1, 0, WEST), (6, -27, 1, 0, EAST)):
        for i in range(-2, 3):
            p = x+dz*i-dx*abs(i), z+dx*i-dz*abs(i)
            h = lifts[p]
            if not h % 2:
                blocks[p[0], h//2, p[1]] = LIGHT if not i else color
    for x, z, r, color in ((-28, 11, 0, WEST), (28, 12, 0, EAST), (-13, -3, 2, WEST),
                            (13, -2, 2, EAST), (-13, 10, 0, WEST), (13, 12, 0, EAST)):
        fill(x-2, 9+r, z, x+2, 9+r, z, BRASS)
        fill(x, 6+r, z, x, 8+r, z, color)
        blocks[x, 5+r, z] = WARM if x < 0 else LIGHT
    # 缆桥张索和短旗。旗面按桥段重复路色，缆绳在桥中间自然下垂。
    for s, paint in ((-1, WEST), (1, EAST)):
        for z in (-47, -41, 37, 45):
            for i in range(13, 22):
                y = 9+abs(i-17)//2
                blocks[i*s, y, z] = DARK
                if i % 4 == 1:
                    fill(i*s, y-2, z, i*s, y-1, z, paint)
                    blocks[i*s, y-3, z] = GOLD
    # 斜生的花木伸出石缝，枝叶以稳定的实心拼色块表现，不用会腐烂或扩散的树叶。
    for x, z, s in ((-18, -21, 1), (-25, 15, -1), (25, 17, 1), (27, -34, -1)):
        fill(x, 1, z, x, 7, z, 'stripped_dark_oak_log')
        for i, k in rect(-3, -3, 3, 3):
            d = i*i+k*k
            if d <= 10:
                fill(x+i, 8, z+k, x+i, 10-d//4, z+k,
                     'pink_concrete' if s > 0 and d > 5 else 'moss_block')
        for i in (-1, 1):
            blocks[x+2*i, 7, z] = WARM


def cliff():
    # 不填满包围盒。断面外真空，紧贴街沿设可见石栏与玻璃，之上封到顶防升空越界。
    # 矮掩体也纳入护边范围，防止技能登顶后从背面掉出去。
    ledges = streets | {(x, z) for x, z in rect(-X, -Z, X, Z)
                        if (x, 0, z) in blocks and (x, 6, z) not in blocks}
    edge = {(x+i, z+k) for x, z in ledges for i, k in rect(-1, -1, 1, 1)} - ledges
    for x, z in sorted(edge):
        if (x, 0, z) not in blocks:
            h = max(lifts.get(p, 0) for p in rect(x-1, z-1, x+1, z+1))
            base = 1+(h+1)//2
            fill(x, 0, z, x, base, z, STRUT)
            blocks[x, base, z] = BRASS if x < -10 else TEAL
            for y in range(base+1, 7):
                # 面向外海只留一格高的玻璃栏板，内部断隙保留整扇防弹玻璃。
                outer = abs(x) > 46 or abs(z) > 48
                blocks.setdefault((x, y, z), 'barrier' if outer and y > base+1 else 'glass')
            if (x+z) % 6 == 0:
                blocks[x, base+1, z] = LIGHT
        for y in range(7, TOP+1):
            blocks.setdefault((x, y, z), 'barrier')


def plan():
    blocks.clear()
    zones.clear()
    streets.clear()
    lifts.clear()
    landscape()
    walls()
    pave()
    quarter()
    markets()
    portals()
    clock()
    moorings()
    wayfinding()
    skyline()
    cliff()
    zones.sort(key=lambda row: row[0])


def pack(fmt, *values):
    return struct.pack('>'+fmt, *values)


def varint(n):
    return bytes([n]) if n < 128 else bytes([128 | (n & 127)]) + varint(n >> 7)


def encode():
    palette = ['air'] + sorted(set(blocks.values()))
    ids = {name: i for i, name in enumerate(palette)}
    sections = {}
    for (x, y, z), mat in blocks.items():
        x, z = x+X, z+Z
        key = x >> 4, y >> 4, z >> 4
        if key not in sections:
            sections[key] = [0]*4096
        sections[key][(y & 15) << 8 | (z & 15) << 4 | (x & 15)] = ids[mat]
    raw = bytearray(pack('4i', *SIZE, len(palette)))
    for mat in palette:
        name = ('minecraft:'+mat).encode()
        raw += pack('H', len(name)) + name
    raw += pack('i', len(sections))
    for key, cells in sorted(sections.items()):
        runs = [(v, len(list(g))) for v, g in itertools.groupby(cells)]
        raw += pack('3hB', *key, 1) + varint(len(runs))
        raw += b''.join(varint(v)+varint(n) for v, n in runs)
    raw += pack('i', 0)
    box = dict(minX=0, minY=0, minZ=0, maxX=2*X, maxY=TOP, maxZ=2*Z)
    data = dict(schemaVersion=1, id=TARGET.stem, coordinateSpace='LOCAL',
                defaultOrigin=dict(x=99948, y=100, z=99944), blockSize=dict(zip('xyz', SIZE)),
                vote=dict(displayName='浮港悬城', canSelect=False, minCount=2), gameModes=['breach'],
                playArea=box, resetPasteArea=box, roomCount=2,
                roomPositions={'1': dict(x=52.5, y=1, z=106.5), '2': dict(x=52.5, y=1, z=6.5)},
                spectatorSpawnPos=dict(x=52.5, y=5, z=88.5), breachZones=zones)
    manifest = json.dumps(data, separators=(',', ':')).encode()
    a, b = zlib.compress(manifest, 6), zlib.compress(raw, 6)
    return (pack('4sHH', b'SREM', 1, 1) + hashlib.sha256(a+b).digest() +
            pack('ii', len(manifest), len(a)) + a + pack('ii', len(raw), len(b)) + b)


def decode(blob):
    f = io.BytesIO(blob)

    def read(fmt):
        return struct.unpack('>'+fmt, f.read(struct.calcsize('>'+fmt)))

    def vi():
        n = f.read(1)[0]
        return n if n < 128 else (n & 127) + (vi() << 7)

    assert read('4sHH') == (b'SREM', 1, 1)
    digest = f.read(32)
    ma, n = read('ii')
    a = f.read(n)
    mb, n = read('ii')
    b = f.read(n)
    assert not f.read() and hashlib.sha256(a+b).digest() == digest
    assert len(zlib.decompress(a)) == ma and len(zlib.decompress(b)) == mb
    manifest = json.loads(zlib.decompress(a))
    f = io.BytesIO(zlib.decompress(b))
    assert read('3i') == SIZE
    palette = [f.read(read('H')[0]).decode().removeprefix('minecraft:') for _ in range(read('i')[0])]
    result = {}
    for _ in range(read('i')[0]):
        sx, sy, sz, mode = read('3hB')
        assert mode == 1
        index = 0
        for _ in range(vi()):
            mat, count = palette[vi()], vi()
            if mat != 'air':
                for i in range(index, index+count):
                    result[sx*16+(i & 15)-X, sy*16+(i >> 8), sz*16+((i >> 4) & 15)-Z] = mat
            index += count
        assert index == 4096
    assert read('i') == (0,) and not f.read()
    return manifest, result


def reach(start, allowed):
    assert start in allowed
    distance = {start: 0}
    q = deque([start])
    while q:
        x, z = q.popleft()
        for p in ((x+1, z), (x-1, z), (x, z+1), (x, z-1)):
            if p in allowed and p not in distance:
                distance[p] = distance[x, z]+1
                q.append(p)
    return distance


def verify(blob):
    manifest, tiles = decode(blob)
    layout = manifest['breachZones']
    assert manifest['id'] == 'skyharbor' and tuple(manifest['blockSize'].values()) == SIZE
    assert layout == zones and tiles == blocks and len(layout) <= 256
    assert all(abs(x) <= X and 0 <= y <= TOP and abs(z) <= Z for x, y, z in tiles)
    areas = [set() for _ in range(7)]
    gates, glass = [], 0
    for kind, x, y, z, a, b, c in layout:
        assert 0 <= x <= a <= 2*X and 0 <= y <= b <= TOP and 0 <= z <= c <= 2*Z
        cells = set(rect(x-X, z-Z, a-X, c-Z))
        if kind >= 2:
            assert all(not cells & prev for prev in areas[1:])
        areas[kind].update(cells)
        if kind == 6:
            assert z == c and b-y == 3 and a-x in (4, 6)
            gates.append(cells)
            glass += len(cells)*(b-y+1)
            for i, k in cells:
                assert tiles[i, y-1, k] == LIGHT and (i, b+1, k) in tiles
                assert all((i, j, k) not in tiles for j in range(y, b+1))
            for i in (x-X-1, a-X+1):
                assert all((i, j, z-Z) in tiles for j in range(y, b+1))
    assert len(gates) == 8 and glass <= 1024
    # 由包内实际方块反推街面，独立检查雷达墙、半砖、跳跃净空、临空护栏以及部署洪泛边界。
    walk = {(x, z) for x, z in areas[0] if (x, 0, z) in tiles and (x, 3, z) not in tiles}
    assert areas[0]-areas[1] == walk == streets and len(areas[0]) == SIZE[0]*SIZE[2]
    assert sum((x, 0, z) not in tiles for x, z in areas[1]) > 3000
    for x, z in walk:
        y = max(j for j in (0, 1, 2) if (x, j, z) in tiles)
        assert all((x, j, z) in tiles for j in range(y+1))
        assert 2*y-int(tiles[x, y, z].endswith('_slab')) == lifts[x, z]
        assert all((x, j, z) not in tiles for j in range(y+1, y+5))
        for i, k in rect(x-1, z-1, x+1, z+1):
            if (i, k) in walk:
                assert abs(lifts[x, z]-lifts[i, k]) <= 1
            else:
                assert all((i, j, k) in tiles for j in range(max(4, y+2))), (i, k)
    assert set(lifts.values()) == set(range(5))
    assert all(lifts[p] == 0 for area in areas[2:6] for p in area)
    assert [len(cells) for cells in areas[2:6]] == [81, 81, 189, 189]
    assert (0, 46) in areas[4]
    closed = walk-areas[6]
    attack, defense, neutral = (reach(p, closed) for p in ((0, 50), (0, -50), (0, 7)))
    assert len(attack)+len(defense)+len(neutral) == len(closed)
    assert attack.keys() | defense.keys() | neutral.keys() == closed
    assert areas[4] <= attack.keys() and areas[2] | areas[3] | areas[5] <= defense.keys()
    for gate in gates:
        for x, z in gate:
            assert (x, z+1) in (attack if z > 0 else neutral)
            assert (x, z-1) in (neutral if z > 0 else defense)
    assert reach((0, 50), walk).keys() == walk
    # 球烟半径 4，横烟半长 7。门心瞄点留在实际玩家视线高，南北门间不留开幕直枪线。
    for south, north in itertools.product(gates[:3], gates[3:]):
        for (x, z), (i, k) in itertools.product(south, north):
            n = 4*max(abs(i-x), z-k)
            eye = 2.62+lifts[x, z]/2
            dy = (lifts[i, k]-lifts[x, z])/2
            assert any((round(x+(i-x)*t/n), int(eye+dy*t/n), round(z+(k-z)*t/n)) in tiles
                       for t in range(n+1))
    for x, z, r, _ in GATES:
        assert r+.5 <= 4 and x*x+(z-50)**2+4 <= 80**2
        assert all((i, 2+lifts[x, z]//2, z) not in tiles for i in range(x-r, x+r+1))
    # 每边独立长路、从钟楼切入的短路及两条回防路；封死其他入口再验证，杜绝绕路假阳性。
    a, b = (-32, -22), (33, -22)
    assert b in reach(a, {p for p in defense if p[1] >= -33})
    for x, z in ((-14, -29), (14, -27)):
        assert set(rect(x, z-2, x, z+2)) <= defense.keys()
    assert b in reach(a, defense.keys()-set(rect(-17, -33, 17, -20)))
    pairs = []
    for s, site, ag, lg, sg in ((-1, a, 0, 3, 4), (1, b, 2, 7, 6)):
        lane = {p for p in walk if p[0]*s >= 32 and p[1] >= -33}
        lateral = {p for p in walk if -10 <= p[0]*s <= 31 and -33 <= p[1] <= 20}
        lane |= areas[2 if s < 0 else 3]
        lateral |= areas[2 if s < 0 else 3]
        long_start = GATES[ag][:2]
        long_path = reach(long_start, lane)
        short_path = reach((0, 20), lateral-gates[5])
        assert GATES[lg][:2] in long_path and GATES[sg][:2] in short_path
        assert site not in reach(long_start, lane-gates[lg])
        assert site not in reach((0, 20), lateral-gates[5]-gates[sg])
        assert GATES[sg][:2] in reach(long_start, {p for p in walk if p[0]*s >= 11 and p[1] >= -10}-gates[lg])
        pairs.append((long_path[site], short_path[site], defense[site]))
    assert all(abs(i-j) <= 6 for i, j in zip(*pairs)), pairs
    print(f'zones={len(layout)} blocks={len(tiles)} walls={len(areas[1])} glass={glass} walk={len(walk)}')
    print('open: 1 component; closed attack/defense/neutral:', len(attack), len(defense), len(neutral))
    print('A/B (long gate, mid via short, defense) steps:', pairs, 'sha256:', hashlib.sha256(blob).hexdigest())


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true')
    options = parser.parse_args()
    if not __debug__:
        raise RuntimeError('校验需要启用 assert，请勿使用 -O')
    plan()
    package = encode()
    if options.check:
        assert TARGET.read_bytes() == package, '内置地图与生成器不一致'
    verify(package)
    if not options.check:
        TARGET.write_bytes(package)
