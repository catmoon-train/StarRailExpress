"""从 Git HEAD 的原始 sedan.json / patrol.json 幂等升级车内内饰并做几何校验。

在 StarRailExpress 目录运行：python -X utf8 -B tools/enhance_sedan_patrol_interior.py
"""

import json
import subprocess
from pathlib import Path

from road_vehicle_models import ALLOY, AMBER, BLACK, CHROME, HOLE, ICE, MINT, RED, SIDES, STEEL, TRIM, Part, cross, sub


ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'src/main/resources/assets/noellesroles/vehicle'
LEATHER, INSERT, MAT = '2d3642', '495462', '1b212a'


def load_base(name):
    rel = f'src/main/resources/assets/noellesroles/vehicle/{name}.json'
    raw = subprocess.check_output(['git', 'show', f'HEAD:{rel}'], cwd=ROOT)
    return json.loads(raw.decode('utf-8'))


def bounds(faces):
    pts = [(f[2 + 3 * i], f[3 + 3 * i], f[4 + 3 * i]) for f in faces for i in range(4)]
    return tuple((min(a), max(a)) for a in zip(*pts))


def all_bounds(data):
    pts = [(f[2 + 3 * i], f[3 + 3 * i], f[4 + 3 * i]) for g in data.values() for f in g['faces'] for i in range(4)]
    return tuple((min(a), max(a)) for a in zip(*pts))


def enhance_door(group, index, is_front, is_patrol):
    s = SIDES[index % 2]
    p = Part(group['pivot'])
    p.faces = list(group['faces'])
    front = 0.74 if is_front else -0.25
    rear = -0.13 if is_front else -1.01
    mid = (front + rear) / 2
    length = front - rear
    # 门内扶手、镀铬内拉柄、窗控开关面板、储物门袋与扬声器格栅。
    p.box(BLACK, s * 0.768, 0.74, mid, 0.036, 0.048, length * 0.54)
    p.box(ALLOY, s * 0.748, 0.89, mid + 0.04, 0.014, 0.018, length - 0.14)
    p.box(STEEL, s * 0.746, 0.835, mid + 0.10, 0.022, 0.044, 0.13)
    p.box(CHROME, s * 0.733, 0.835, mid + 0.105, 0.012, 0.016, 0.09)
    p.box(TRIM, s * 0.750, 0.768, mid + 0.16, 0.026, 0.016, 0.075)
    p.box(MINT if not is_patrol else ICE, s * 0.738, 0.773, mid + 0.16, 0.010, 0.008, 0.026)
    p.box(BLACK, s * 0.764, 0.515, mid - 0.04, 0.032, 0.105, length * 0.56)
    p.box(HOLE, s * 0.754, 0.545, mid - 0.04, 0.022, 0.046, length * 0.50)
    spk_z = front - 0.18
    p.lathe((s * 0.744, 0.555, spk_z), 'x', -s, 10, (0, 0.062), (TRIM, 0.009, 0.062), (BLACK, 0.012, 0.050), (HOLE, 0.014, 0))
    group['faces'] = p.faces


def enhance_seat(group, index):
    p = Part(group['pivot'])
    p.faces = list(group['faces'])
    (x0, x1), (_, _), (z0, z1) = bounds(group['faces'])
    cx = (x0 + x1) / 2000
    cz = (z0 + z1) / 2000
    w = (x1 - x0) / 1000
    s = 1 if cx >= 0 else -1
    if index == 4:
        # 后排中座窄版靠背饰条与安全带扣。
        p.box(INSERT, cx, 0.618, cz + 0.04, w * 0.72, 0.016, 0.34)
        p.box(INSERT, cx, 0.90, cz - 0.155, w * 0.68, 0.36, 0.024, -8)
        p.box(RED, -0.105, 0.665, cz - 0.06, 0.024, 0.016, 0.036)
    else:
        # 侧翼护垫、双色坐垫纹路、头枕双金属立柱与安全带扣。
        p.box(INSERT, cx, 0.616, cz + 0.05, w * 0.56, 0.016, 0.34)
        for t in SIDES:
            p.box(LEATHER, cx + t * w * 0.39, 0.645, cz + 0.06, 0.072, 0.052, 0.34)
            p.box(LEATHER, cx + t * w * 0.39, 0.895, cz - 0.14, 0.068, 0.42, 0.072, -8)
            p.box(CHROME, cx + t * 0.082, 1.245, cz - 0.215, 0.018, 0.11, 0.018)
        p.box(TRIM, cx - s * (w * 0.44), 0.64, cz - 0.05, 0.032, 0.082, 0.048, -14)
        p.box(RED, cx - s * (w * 0.44), 0.684, cz - 0.055, 0.022, 0.012, 0.034)
    group['faces'] = p.faces


def enhance_body(group, is_patrol):
    p = Part(group['pivot'])
    p.faces = list(group['faces'])
    # 中央扶手箱软垫、双杯架、手刹拉杆、后排空调出风口。
    p.box(TRIM, 0, 0.695, -0.02, 0.195, 0.145, 0.36)
    p.box(LEATHER, 0, 0.778, -0.02, 0.180, 0.026, 0.31)
    p.beam(BLACK, (0.06, 0.73, 0.19), (0.06, 0.835, 0.09), 0.020)
    p.box(ALLOY, 0.06, 0.848, 0.08, 0.026, 0.022, 0.044)
    for s in SIDES:
        p.lathe((s * 0.046, 0.752, 0.26), 'y', 1, 8, (0, 0.032), (BLACK, 0.010, 0.032), (HOLE, 0.013, 0.023))
    p.box(BLACK, 0, 0.71, -0.21, 0.14, 0.075, 0.022)
    for s in SIDES:
        p.box(STEEL, s * 0.035, 0.71, -0.224, 0.046, 0.042, 0.012)
    # 副驾手套箱面板、拉手与中控左右空调出风口。
    p.box(TRIM, -0.44, 0.785, 0.60, 0.44, 0.16, 0.034)
    p.box(CHROME, -0.44, 0.825, 0.578, 0.10, 0.018, 0.014)
    for s in SIDES:
        p.box(HOLE, s * 0.62, 0.94, 0.58, 0.13, 0.062, 0.024)
        for j in range(3):
            p.box(STEEL, s * 0.62, 0.922 + j * 0.018, 0.564, 0.11, 0.008, 0.010)
    # 金属踏板、四块防滑脚垫、内后视镜、左右遮阳板与阅读灯。
    for u in (0.35, 0.52):
        p.beam(STEEL, (u, 0.66, 0.68), (u, 0.52, 0.54), 0.018)
        p.box(ALLOY, u, 0.52, 0.535, 0.068, 0.068, 0.022, -18)
    for s in SIDES:
        p.box(MAT, s * 0.435, 0.492, 0.34, 0.36, 0.012, 0.32)
        p.box(MAT, s * 0.435, 0.492, -0.58, 0.34, 0.012, 0.28)
        p.box(BLACK, s * 0.42, 1.455, 0.32, 0.34, 0.018, 0.13, -18)
    p.box(BLACK, 0, 1.385, 0.36, 0.21, 0.058, 0.028)
    p.box(ALLOY, 0, 1.385, 0.342, 0.175, 0.042, 0.010)
    p.box(TRIM, 0, 1.425, 0.37, 0.026, 0.064, 0.022)
    p.box(ICE, 0, 1.472, 0.16, 0.14, 0.016, 0.062)
    if is_patrol:
        # 警用 MDT 车载终端、对讲手麦与前后排镂空隔离栏（不遮挡后门看后排座椅）。
        p.beam(STEEL, (0.04, 0.80, 0.41), (0.04, 0.96, 0.41), 0.024)
        p.box(BLACK, 0.04, 1.00, 0.37, 0.24, 0.16, 0.028, -14)
        p.box('1f5588', 0.04, 1.00, 0.352, 0.205, 0.125, 0.010, -14)
        p.box(AMBER, 0.09, 0.955, 0.344, 0.042, 0.018, 0.008, -14)
        p.box(BLACK, -0.14, 0.88, 0.46, 0.052, 0.088, 0.036)
        p.box(RED, -0.14, 0.91, 0.438, 0.018, 0.018, 0.010)
        for x in (-0.64, -0.32, 0.0, 0.32, 0.64):
            p.beam(STEEL, (x, 0.56, -0.30), (x, 1.38, -0.30), 0.018)
        for y in (0.98, 1.24, 1.38):
            p.beam(STEEL, (-0.64, y, -0.30), (0.64, y, -0.30), 0.020)
    group['faces'] = p.faces


def verify(name, base, data):
    assert set(base) == set(data), set(base) ^ set(data)
    assert all_bounds(base) == all_bounds(data), (name, all_bounds(base), all_bounds(data))
    seen_new = set()
    screens = 0
    for gname, g in data.items():
        assert g['pivot'] == base[gname]['pivot'], (name, gname)
        orig_count = len(base[gname]['faces'])
        for idx, f in enumerate(g['faces']):
            assert len(f) == 14 and all(type(v) is int for v in f)
            assert 0 < f[0] <= 0xFFFFFFFF and f[0] & 255
            q = tuple(zip(f[2::3], f[3::3], f[4::3]))
            a, b, c, d = q
            n = cross(sub(b, a), sub(c, a))
            assert any(n) and (c == d or sum(u * v for u, v in zip(n, cross(sub(c, a), sub(d, a)))) > 0), (name, gname, f)
            if idx >= orig_count:
                key = tuple(sorted(q))
                assert key not in seen_new, (name, gname, f)
                seen_new.add(key)
            if f[1] == 5:
                screens += 1
    assert screens == 1, (name, 'screens', screens)
    total = sum(len(g['faces']) for g in data.values())
    print(f'{name}: {len(data)} groups, {total} faces (+{len(seen_new)} interior), bounds={all_bounds(data)}')


def main():
    for name in ('sedan', 'patrol'):
        base = load_base(name)
        data = json.loads(json.dumps(base))
        is_patrol = name == 'patrol'
        for i in range(4):
            enhance_door(data[f'door{i}'], i, i < 2, is_patrol)
        for i in range(5):
            enhance_seat(data[f'seat{i}'], i)
        enhance_body(data['body'], is_patrol)
        verify(name, base, data)
        text = '{\n' + ',\n'.join(f'"{k}":' + json.dumps(v, separators=(',', ':')) for k, v in data.items()) + '\n}\n'
        (OUT / f'{name}.json').write_bytes(text.encode('utf-8'))


if __name__ == '__main__':
    main()
