"""极光转运站蓝图。python -X utf8 tools/breach/generate_terminal.py [--check]

只依赖标准库。以地板中心为原点，正 Z 朝攻方。所有矩形含两端。
--check 只读现有包，解码、逐格比对并检查实际可达性。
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

TARGET = Path(__file__).resolve().parents[2] / 'src/main/resources/breach/aurora_terminal.sremap'
X, Z, TOP = 52, 56, 13
SIZE = (105, 14, 113)
STEEL, EDGE, LIGHT = 'polished_deepslate', 'smooth_quartz', 'sea_lantern'
WEST, EAST, MID = 'orange_concrete', 'cyan_concrete', 'purple_concrete'
COPPER, JADE = 'waxed_cut_copper', 'dark_prismarine'
A, B, M = ('.#.', '#.#', '###', '#.#', '#.#'), ('##.', '#.#', '##.', '#.#', '##.'), ('#...#', '##.##', '#.#.#', '#...#', '#...#')
BIG, SMALL = ('..#..', '#####', '..#..', '.#.#.', '#...#'), ('..#..', '..#..', '#.#.#', '#.#.#', '.##..')
blocks, zones = {}, []


def rect(x, z, a, c):
    return itertools.product(range(min(x, a), max(x, a)+1), range(min(z, c), max(z, c)+1))


def zone(kind, x, y, z, a, b, c):
    zones.append([kind, min(x, a)+X, y, min(z, c)+Z, max(x, a)+X, b, max(z, c)+Z])


def fill(x, y, z, a, b, c, material):
    assert max(abs(x), abs(a)) <= X and max(abs(z), abs(c)) <= Z and 0 <= y <= b <= TOP
    for i, k in rect(x, z, a, c):
        for j in range(y, b+1):
            blocks[i, j, k] = material


def floor(x, z, a, c, material):
    fill(x, 0, z, a, 0, c, material)


def wall(x, z, a, c, paint=STEEL):
    # 封到穹顶，深色票窗、楼层腰线、竖向灯肋均嵌在实墙内，不留夹层。
    zone(1, x, 1, z, a, TOP, c)
    for i, k in rect(x, z, a, c):
        rib = (i % 7 == 0 and x != a) or (k % 7 == 0 and z != c)
        layers = (STEEL, paint, EDGE if rib else STEEL, LIGHT if rib else 'black_concrete',
                  EDGE, paint, STEEL, STEEL if rib else 'blue_terracotta',
                  STEEL if rib else 'blue_terracotta', LIGHT if rib else paint, STEEL, STEEL, STEEL)
        for y, mat in enumerate(layers, 1):
            blocks[i, y, k] = mat


def pod(x, z, a, c, paint, height=3):
    # 货箱或温室基座，四角防撞包边。全部落地、不可跳上。
    zone(1, x, 1, z, a, height, c)
    fill(x, 1, z, a, height, c, paint)
    fill(x, 1, z, a, 1, c, STEEL)
    for i in (x, a):
        for k in (z, c):
            fill(i, 1, k, i, height, k, 'chiseled_deepslate')
            blocks[i, height, k] = LIGHT
    if paint == JADE:
        for i, k in rect(x, z, a, c):
            if i not in (x, a) and k not in (z, c):
                blocks[i, height, k] = 'moss_block'
                if (i+k) % 3 == 0:
                    blocks[i, height+1, k] = 'amethyst_block'


def sign(x, z, paint, *glyphs, facing=0):
    # 横向换乘口的站牌沿 Z 排字；从中路和外线读到的字都朝正向。
    dx, dz = (0, facing) if facing else (1, 0)
    w = sum(len(g[0])+1 for g in glyphs) // 2
    fill(x-dx*w, 5, z-dz*w, x+dx*w, 11, z+dz*w, paint)
    left = 1-w
    for glyph in glyphs:
        for row, line in enumerate(glyph):
            for col, pixel in enumerate(line):
                if pixel == '#':
                    blocks[x+dx*(left+col), 10-row, z+dz*(left+col)] = LIGHT
        left += len(glyph[0])+1


def gate(center, radius, z, paint, *label):
    # 光幕上方有完整实心门楣；双面站牌分别朝向等待区与通道。
    lo, hi = center-radius, center+radius
    zone(6, lo, 1, z, hi, 4, z)
    fill(lo, 5, z, hi, TOP, z, STEEL)
    floor(lo, z, hi, z, LIGHT)
    for side in (-1, 1):
        sign(center, z+side, paint, *label)
        fill(lo, 5, z+side, hi, 5, z+side, EDGE)
        for x in (lo-1, hi+1):
            fill(x, 1, z, x, 5, z, LIGHT)


def station():
    zone(0, -X, 0, -Z, X, TOP, Z)
    for x, z in rect(-X, -Z, X, Z):
        grid = x % 8 == 0 or z % 8 == 0
        blocks[x, 0, z] = ('stone_bricks' if grid else 'smooth_stone') if x % 8 or z % 8 else LIGHT
        blocks[x, TOP, z] = STEEL if grid else 'light_blue_stained_glass'
    for s in (-1, 1):
        paint = WEST if s < 0 else EAST
        wall(s*X, -Z, s*X, Z, paint)
        wall(1-X, s*Z, X-1, s*Z, EDGE)
        for t in range(-49, 50, 7):
            fill(s*X, 3, t+1, s*X, 11, t+5, 'cyan_stained_glass')
            fill(t-2, 4, s*Z, t+2, 9, s*Z, 'light_blue_stained_glass')
        zone(4 if s > 0 else 5, -10, 1, 46*s, 10, 4, 54*s)
        team = 'red_concrete' if s > 0 else 'blue_concrete'
        for x in range(-10, 11):
            floor(x, 46*s, x, 54*s, STEEL if abs(x) < 10 else team)
            for z in (46, 54):
                floor(x, z*s, x, z*s, LIGHT if x % 5 == 0 else team)
            y = 7 + (10-abs(x))//3
            fill(x, y, 44*s, x, y, 55*s, LIGHT if x % 5 == 0 else 'white_stained_glass')
            for z in (44, 50, 55):
                fill(x, y-1, z*s, x, y, z*s, team)
        for i in range(-2, 3):
            floor(i, s*(48+abs(i)), i, s*(48+abs(i)), team)


def wing(s):
    paint, letter, material = (WEST, A, COPPER) if s < 0 else (EAST, B, JADE)
    # 北侧回防厅只有一条横向换乘线。每个包点仅一个回防入口。
    wall(12*s, -55, 51*s, -41, paint)
    wall(37*s, -40, 51*s, -30, paint)
    wall(15*s, -34, 24*s, -30, paint)
    # 两端封到穹顶：北侧包点与南侧出生厅均不能直入小路。
    wall(10*s, -34, 14*s, 5, paint)
    wall(10*s, 13, 14*s, 22, paint)
    wall(15*s, -6, 33*s, -2, paint)
    wall(10*s, 23, 33*s, 40, paint)
    # 南侧分流站台：交错的站务亭打断横向通视，不开侧门。
    wall(28*s, 48, 33*s, 55, paint)
    wall(44*s, 47, 51*s, 55, paint)
    floor(5*s, 44, 39*s, 44, paint)
    floor(5*s, -38, 30*s, -38, paint)
    floor(30*s, -38, 30*s, -25, paint)
    floor(38*s, 44, 38*s, 31, paint)
    # 外线：全景装卸月台，九格宽门，通道在挡舱外沿绕行。
    for z in (-2, 26):
        wall(43*s, z-2, 51*s, z+2, paint)
        gate(38*s, 4, z, paint, letter, BIG)
    wall(34*s, 9, 43*s, 15, paint)
    pod(45*s, 33, 51*s, 38, material)
    for z in (3, 7, 17, 21, 31, 40):
        fill(34*s, 8, z, 51*s, 8, z, STEEL)
        fill(37*s, 7, z, 48*s, 7, z, LIGHT if z % 2 else paint)
    for x in (46*s, 48*s):
        floor(x, 1, x, 23, 'iron_block')
    # 小路完全位于光幕之间。中路横穿钟座南侧，两翼各有两个错开的七格宽外线口。
    wall(22*s, 6, 33*s, 15, paint)
    for inner, outer, z, facing in ((10, 14, 9, s), (33, 28, 2, -s), (33, 28, 19, -s)):
        fill(inner*s, 5, z-3, outer*s, TOP, z+3, STEEL)
        sign(inner*s, z, paint, letter, SMALL, facing=facing)
        floor(inner*s, z-3, inner*s, z+3, LIGHT)
        floor(inner*s, z, 18*s, z, paint)
    floor(18*s, 2, 18*s, 19, paint)
    for z in range(-1, 23):
        edge = 21 if 6 <= z <= 15 else 27
        fill(15*s, 6, z, edge*s, 6, z, paint if z % 4 == 0 else STEEL)
        blocks[18*s, 6, z] = LIGHT
    # 包点两侧成组货柜 / 晶圃，中央保留整块可用地面。
    zone(2 if s < 0 else 3, 27*s, 1, -23, 37*s, 3, -13)
    floor(27*s, -23, 37*s, -13, paint)
    floor(28*s, -22, 36*s, -14, STEEL)
    for row, line in enumerate(letter):
        for col, pixel in enumerate(line):
            if pixel == '#':
                blocks[32*s+col-1, 0, row-20] = paint
    for i in (27, 37):
        for z in (-23, -13):
            blocks[i*s, 0, z] = LIGHT
    pod(21*s, -21, 26*s, -16, material, 4)
    pod(38*s, -18, 44*s, -13, material, 4)
    pod(30*s, -12, 34*s, -7, paint)
    pod(45*s, -29, 51*s, -23, material)
    sign(32*s, -29, paint, letter)
    fill(24*s, 11, -29, 37*s, 12, -29, STEEL)
    if s < 0:
        # 西货场：跨线桥吊、轨梁、条纹吊具和两束吊索。
        for x in (-24, -41):
            fill(x, 5, -18, x, 10, -16, WEST)
            fill(x, 10, -26, x, 11, -9, STEEL)
        fill(-44, 10, -19, -21, 11, -17, WEST)
        for x in (-35, -29):
            fill(x, 6, -18, x, 9, -18, 'iron_block')
        for x in range(-36, -27):
            blocks[x, 6, -18] = 'black_concrete' if x % 2 else 'shroomlight'
            blocks[x, 10, -18] = LIGHT
    else:
        # 东星穹圃：拱肋玻璃顶、晶簇和悬浮的同心灯环。
        for x in range(16, 51):
            y = 11-abs(33-x)//4
            fill(x, y, -28, x, y, -9, 'cyan_stained_glass')
            for z in (-27, -22, -17, -12):
                fill(x, y-1, z, x, y, z, EDGE)
        for i, k in rect(-6, -6, 6, 6):
            r = round((i*i+k*k)**0.5)
            if r in (3, 6):
                blocks[32+i, 6+r//3, -18+k] = LIGHT if i*k == 0 else 'purple_stained_glass'


def clock_hall():
    for z in (-14, 15):
        for s in (-1, 1):
            wall(5*s, z-2, 9*s, z+2, MID)
        gate(0, 4, z, MID, M)
    # 双向钟面、机芯刻度、穿堂双轨。中央钟座切断两扇门的直视线。
    wall(-4, -4, 4, 4, MID)
    for s in (-1, 1):
        for i, y in rect(-3, 3, 3, 9):
            d = i*i+(y-6)**2
            if d <= 11:
                blocks[i, y, s*4] = COPPER if d >= 8 else LIGHT
        fill(0, 6, 4*s, 0, 8, 4*s, STEEL)
        fill(0, 6, 4*s, 2, 6, 4*s, STEEL)
        for x in (6*s, 8*s):
            floor(x, -11, x, 12, 'iron_block')
        for z in (-23, 25, 37):
            fill(9*s, 7, z, 0, 8, z, STEEL)
            fill(7*s, 7, z, 2*s, 7, z, LIGHT)
        pod(3*s, -26, 9*s, -22, MID, 4)
        pod(3*s, 24, 9*s, 29, MID, 4)
    pod(-3, 35, 3, 40, MID, 4)


def plan():
    blocks.clear()
    zones.clear()
    station()
    wing(-1)
    wing(1)
    clock_hall()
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
        sections[key][y << 8 | (z & 15) << 4 | (x & 15)] = ids[mat]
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
    box = dict(minX=0, minY=0, minZ=0, maxX=104, maxY=13, maxZ=112)
    data = dict(schemaVersion=1, id='aurora_terminal', coordinateSpace='LOCAL',
                defaultOrigin=dict(x=99948, y=100, z=99944), blockSize=dict(x=105, y=14, z=113),
                vote=dict(displayName='极光转运站', canSelect=False, minCount=2), gameModes=['breach'],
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
    return manifest['breachZones'], result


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
    layout, tiles = decode(blob)
    assert layout == zones and tiles == blocks and len(layout) <= 256
    areas = [set() for _ in range(7)]
    gates = []
    glass = 0
    for kind, x, y, z, a, b, c in layout:
        cells = set(rect(x-X, z-Z, a-X, c-Z))
        areas[kind].update(cells)
        if kind == 6:
            assert y == 1 and b == 4 and z == c
            gates.append(cells)
            glass += len(cells)*b
            for i, k in cells:
                assert all(((i, j, k) in tiles) == (j > b) for j in range(1, TOP+1))
    assert len(gates) == 6 and glass <= 1024
    for x, z in areas[0]:
        assert (x, 0, z) in tiles and (x, TOP, z) in tiles
        if abs(x) == X or abs(z) == Z:
            assert all((x, y, z) in tiles for y in range(1, TOP+1))
    walk = {(x, z) for x, z in areas[0] if (x, 1, z) not in tiles and (x, 2, z) not in tiles}
    assert areas[1] == areas[0]-walk and areas[6] <= walk
    # 所有道路均可正常跳跃；雷达中的墙体和掩体落地且不能借一级台阶翻过。
    assert all((x, y, z) in tiles for x, z in areas[1] for y in range(1, 4))
    assert all((x, y, z) not in tiles for x, z in walk for y in (3, 4))
    assert walk == {(-x, z) for x, z in walk} and areas[6] == {(-x, z) for x, z in areas[6]}
    closed = walk-areas[6]
    attack, defense = reach((0, 50), closed), reach((0, -50), closed)
    assert areas[4] <= attack.keys() and areas[2] | areas[3] | areas[5] <= defense.keys()
    assert not attack.keys() & defense.keys()
    neutral = closed-attack.keys()-defense.keys()
    assert reach((0, 9), closed).keys() == neutral
    assert set(rect(-21, 6, 21, 12)) <= neutral
    mid = set(rect(-9, -14, 9, 15))
    for s in (-1, 1):
        big = set(rect(34*s, -2, 51*s, 26))
        small = walk & set(rect(10*s, -1, 33*s, 22))
        assert small <= neutral
        for z in (2, 19):
            assert set(rect(18*s, z-3, 38*s, z+3)) <= neutral
        # 只切断同侧大路和中路，另一侧及两家、两包点全部保留，仍不能进入小路。
        assert reach((18*s, 9), walk-mid-big).keys() == small
    print(f'zones={len(layout)} blocks={len(tiles)} walls={len(areas[1])} glass={glass} walk={len(walk)}')
    print('closed attack/defense:', len(attack), len(defense), 'sites:', len(areas[2]), len(areas[3]))
    print('defense to site centers:', defense[-32, -18], defense[32, -18])
    ordered = sorted(gates, key=lambda g: (min(g)[0], min(g)[1]))
    for name, dg, ag in zip(('A大', '中路', 'B大'), ordered[::2], ordered[1::2]):
        (dx, dz), (ax, az) = sorted(dg)[len(dg)//2], sorted(ag)[len(ag)//2]
        # 每条主路都能独立走通，不靠横道绕过挡舱。
        lane = reach((dx, dz+1), neutral & mid if dx == 0 else {p for p in neutral if abs(p[0]) >= 34})
        assert (ax, az-1) in lane
        assert all((x, z-1) in defense and (x, z+1) in lane for x, z in dg)
        assert all((x, z+1) in attack and (x, z-1) in lane for x, z in ag)
        assert not any(all((round(x+(t-x)*i/((az-dz)*4)), round(dz+i/4)) in walk
                           for i in range((az-dz)*4+1)) for x, _ in dg for t, _ in ag)
        print(name, 'gap:', az-dz-1, 'attack/defense to gate:',
              attack[ax, az+1], defense[dx, dz-1])
    assert reach((0, 50), walk).keys() == walk
    print('open: 1 component; closed: 3 components; neutral:', len(neutral), 'sha256:', hashlib.sha256(blob).hexdigest())


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true')
    options = parser.parse_args()
    if not __debug__:
        raise RuntimeError('校验需要启用 assert，请勿使用 -O')
    plan()
    package = encode()
    if options.check:
        package = TARGET.read_bytes()
        assert package == encode(), '内置地图与生成器不一致'
    verify(package)
    if not options.check:
        TARGET.write_bytes(package)
