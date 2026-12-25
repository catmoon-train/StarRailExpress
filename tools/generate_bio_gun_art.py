"""生成枪械 4×4 图集（Pillow），--check 只读校验，--preview FILE 烘焙实模预览（JDK 21 + NumPy）。"""
import argparse
from pathlib import Path
import json
import os
import re
import subprocess
from tempfile import TemporaryDirectory

from PIL import Image, ImageDraw, ImageFont

ASSETS = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/noellesroles'
JAVA = ASSETS.parents[2] / 'java/org/agmas/noellesroles/game/modes/biohazard'
SPEC = JAVA / 'combat/BiohazardGunSpec.java'
# 外甲、撞色、光带；与客户端 BioGunModel 的材质槽对应。
FINISHES = {
    'pistol': 'aac6d5 328599 72ffdd', 'ak47': '923937 e3944a ffbe55',
    'smg': '4c647d cbdc42 e3ff68', 'shotgun': 'bd572f e4b484 ffd675',
    'heavy_rifle': '8996ae 29405a a6f4ff', 'magnum': 'dbc49e 854451 ff587c',
    'm4a1': 'd3ddd3 338e86 7cfdeb', 'lmg': '768770 e8ab3e ffe255',
    'plasma_rifle': '6944a7 bca9fa 63fbff', 'spark': 'ffd249 e85429 fff9a1',
    'duet': '9f4057 ffc1ac ffa26a', 'flux': '449bb5 12295f 64ffff',
    'veil': '555474 938fc4 c9a0ff', 'rook': 'd7d5d1 8b212f ff4f41',
    'crown': '6b337a e2b656 fff496', 'zip': 'ef6a44 872945 ffc258',
    'whisper': '315969 8fbaad 6cffe2', 'drift': 'bddbf4 4361b7 8adfff',
    'forge': 'a0472a f79220 ffe377', 'hound': 'bd985e 453731 ff713c',
    'beacon': 'e3ece2 3887c2 8cf7ff', 'mist': '558b81 8cddb9 b2ffd1',
    'rift': '553d9b e34880 ff8ad8', 'crest': '143b73 eac376 fff499',
    'kite': 'bde1de 1b8d81 85ffc4', 'twin': '973050 ed8d68 ffdb96',
    'eclipse': '393451 a188c5 ff89f2', 'tide': '2565a4 98dada 58fff6',
    'titan': 'acacb0 eb692c ffba33',
}
FINISHES.update(airforce_smg=FINISHES['smg'], airforce_amr=FINISHES['heavy_rifle'])


DIGITS = ('75557', '26227', '71747', '71717', '55711', '74717', '74757', '71122', '75757', '75717')


def badge(pen, name, shell, trim, neon):
    # 专属铭牌只映射到机匣两侧 112×48 的外表，中心 28×12 像素不被其他零件截取。
    pen.rectangle((18, 26, 45, 37), fill='#1b2a3c')
    pen.line((20, 26, 42, 26), fill='#52677b')
    pen.line((19, 36, 29, 36, 31, 34, 33, 34), fill='#' + shell)
    pen.line((32, 36, 41, 36), fill='#' + trim)
    if name.startswith('airforce_'):
        for i in range(3):
            pen.line((20 + i, 29 + i*2, 31 - i, 29 + i*2), fill='#c0d5ec')
        pen.polygon([(26, 27), (29, 31), (26, 35), (23, 31)], fill='#' + trim)
        pen.point((26, 31), fill='#' + neon)
    else:
        pen.polygon([(19, 34), (23, 27), (33, 27), (29, 34)], fill='#' + shell)
        for i in range(3):
            pen.line((21 + i*3, 33, 24 + i*3, 28), fill='#' + trim, width=2)
        pen.line((21, 28, 23, 28), fill='#' + neon)
    for i, digit in enumerate(f'{list(FINISHES).index(name) + 1:02}'):
        for y, row in enumerate(DIGITS[int(digit)]):
            for x in range(3):
                if int(row) & (4 >> x):
                    pen.point((35 + i*4 + x, 29 + y), fill='#d9e6ec')
    for x, y in [(20, 35), (43, 28)]:
        pen.point((x, y), fill='#98b4ce')
        pen.point((x, y + 1), fill='#0c1423')


def tone(color, step):
    tint = bytes.fromhex(color)
    target = (207, 231, 251) if step > 0 else (8, 14, 27)
    return tuple((c * (100 - abs(step)) + end * abs(step)) // 100 for c, end in zip(tint, target))


def palette(name, finish):
    shell, trim, neon = finish.split()
    colors = ['233346', '526c83', '273445', '9db6c8', shell, trim, '101827', 'd8a664',
              shell, '344355', neon, 'ddffff', 'ff624d', '1b2a3c', 'ecf4f6', '080b14']
    image = Image.new('RGB', (256, 256))
    for slot, color in enumerate(colors):
        tile = Image.new('RGB', (64, 64), '#' + color)
        pen = ImageDraw.Draw(tile)
        if slot == 13:
            badge(pen, name, shell, trim, neon)
        elif slot in (10, 11, 12):
            pen.rectangle((0, 21, 63, 27), fill=tone(color, 28))
            pen.rectangle((0, 48, 63, 63), fill=tone(color, -10))
        else:
            metal = slot in (1, 3, 7, 14)
            pen.rectangle((0, 0, 63, 13), fill=tone(color, 11 if metal else 5))
            pen.rectangle((0, 41, 63, 55), fill=tone(color, -8))
            pen.rectangle((0, 56, 63, 63), fill=tone(color, -17))
            if metal:
                pen.polygon([(5, 46), (30, 0), (48, 0), (22, 46)], fill=tone(color, 9))
                pen.line((34, 11, 22, 33), fill=tone(color, 18))
                pen.line((34, 39, 59, 39), fill=tone(color, 13))
            elif slot in (2, 9):
                for y in (9, 17, 25, 33, 41, 49):
                    pen.line((7, y, 23, y, 29, y + 3, 54, y + 3), fill=tone(color, -15))
                    pen.line((32, y + 4, 51, y + 4), fill=tone(color, 4))
            elif slot in (4, 8):
                pen.polygon([(0, 10), (18, 10), (32, 24), (63, 24), (63, 0), (0, 0)], fill=tone(color, 8))
                pen.line((3, 11, 18, 11, 31, 24, 48, 24), fill=tone(color, 15))
                pen.line((4, 51, 23, 51, 32, 42, 60, 42), fill=tone(color, -22))
                if slot == 8:
                    pen.line((3, 31, 14, 31, 21, 38, 38, 38, 51, 25), fill=tone(color, -32), width=2)
                    pen.line((4, 32, 14, 32), fill=tone(color, 18))
                    pen.line((42, 44, 55, 44), fill='#' + trim, width=2)
        for lo, hi in ((0, 2), (62, 61)):
            tile.paste(tile.crop((hi, 0, hi + 1, 64)).resize((2, 64)), (lo, 0))
            tile.paste(tile.crop((0, hi, 64, hi + 1)).resize((64, 2)), (0, lo))
        image.paste(tile, ((slot % 4)*64, (slot // 4)*64))
    return image


def generate(check, models):
    specs = re.findall(r'^    ([A-Z0-9_]+)\(', SPEC.read_text(encoding='utf-8'), re.M)
    if [spec.lower() for spec in specs] != list(FINISHES):
        raise ValueError('BiohazardGunSpec 与 FINISHES 不一致，检查新增项与铭牌编号')
    textures = {}
    for name, finish in FINISHES.items():
        item = name if name.startswith('airforce_') else 'bio_' + name
        model = {'parent': 'noellesroles:item/bio_gun_base', 'textures': {'particle': 'noellesroles:item/' + item}}
        reference = ASSETS / 'models/item' / (item + '.json')
        if models:
            reference.write_text(json.dumps(model, indent=2) + '\n', encoding='utf-8', newline='\n')
        if json.loads(reference.read_text(encoding='utf-8')) != model:
            raise ValueError(f'{reference}: 模型或粒子引用不匹配')
        path = ASSETS / 'textures/item' / (item + '.png')
        atlas = palette(name, finish)
        if not check:
            atlas.save(path)
        with Image.open(path) as saved:
            if saved.mode != 'RGB' or saved.size != atlas.size or saved.tobytes() != atlas.tobytes():
                raise ValueError(f'{path}: 图集与生成器不一致')
            textures[item] = saved.copy()
    print(f'{len(textures)} 套图集与模型引用一致，256×256，4×4 分区')
    return textures


def geometry():
    # 只截去游戏纹理句柄和逐帧动画入口，复用 Java 的构造、分组、坐标和 UV，避免维护第二套枪模。
    import numpy as np
    model = (JAVA / 'client/BioGunModel.java').read_text(encoding='utf-8')
    rules = (JAVA / 'BiohazardRules.java').read_text(encoding='utf-8')
    pressure = re.search(r'double RANGED_PRESSURE\s*=\s*([^;]+);', rules)[1]
    spec = SPEC.read_text(encoding='utf-8')
    spec = spec.replace('org.agmas.noellesroles.game.modes.biohazard.BiohazardRules.RANGED_PRESSURE', f'({pressure})')
    core = model[model.index('final class BioGunModel'):model.index('    void render(')]
    core = re.sub(r'^ +(?:final ResourceLocation texture;|texture = Noellesroles.id.+)$', '', core, flags=re.M)
    dump = '''
    public static void main(String[] args) {
        for (var spec : BiohazardGunSpec.values()) {
            BioGunModel gun = of(spec);
            System.out.println("#" + spec.itemId);
            var batches = new ArrayList<>(gun.groups.values());
            batches.addAll(gun.indicators);
            for (var batch : batches) for (Face f : batch) {
                var row = new StringBuilder().append(f.mat).append(' ').append(f.shade);
                row.append(' ').append(f.nx).append(' ').append(f.ny).append(' ').append(f.nz);
                for (Vertex p : List.of(f.a, f.b, f.c, f.d)) {
                    row.append(' ').append(p.x).append(' ').append(p.y).append(' ').append(p.z);
                    row.append(' ').append(p.u * 256).append(' ').append(p.v * 256);
                }
                System.out.println(row);
            }
        }
    }
}
'''
    with TemporaryDirectory(dir=os.getenv('PI_SCRATCH_DIR')) as tmp:
        path = Path(tmp) / 'BioGunModel.java'
        path.write_text('import java.util.*;\n' + core + dump + spec[spec.index('enum BiohazardGunSpec'):], encoding='utf-8')
        data = subprocess.check_output(['java', '-Dfile.encoding=UTF-8', str(path)], cwd=tmp, text=True)
    guns = {}
    for batch in data.split('#')[1:]:
        item, rows = batch.split('\n', 1)
        faces = np.fromstring(rows, sep=' ').reshape(-1, 25)
        vertices = faces[:, 5:].reshape(-1, 4, 5)
        uv = vertices[:, :, 3:]
        if not np.isfinite(faces).all() or uv.min() < 2 or uv.max() > 62 or (faces[:, 0] == 13).sum() != 6:
            raise ValueError(f'{item}: 非法面或 UV 越界')
        # 四边与两条对角线的缩放率必须一致，斜切端盖也不能有剪切。
        delta = np.concatenate([vertices - np.roll(vertices, step, axis=1) for step in (1, 2)], axis=1)
        scale = np.linalg.norm(delta[:, :, 3:], axis=2) / np.linalg.norm(delta[:, :, :3], axis=2)
        if not np.allclose(scale, scale[:, :1], rtol=0.0002) or not np.allclose(np.linalg.norm(faces[:, 2:5], axis=1), 1):
            raise ValueError(f'{item}: UV 拉伸或法向量错误')
        guns[item] = faces
    print(f'{len(guns)} 把枪，{sum(map(len, guns.values()))} 个四边面：法线、等比 UV、边界、铭牌检查通过')
    return guns


def raster(faces, texture, w, h):
    import numpy as np
    atlas = np.asarray(texture)
    vertices = faces[:, 5:].reshape(-1, 4, 5).copy()
    vertices[:, :, 3] += (faces[:, 0:1] % 4)*64
    vertices[:, :, 4] += (faces[:, 0:1] // 4)*64
    eye = np.array([1., .29, -.31])
    eye /= np.linalg.norm(eye)
    right = np.cross([0, 1, 0], eye)
    right /= np.linalg.norm(right)
    xyz = vertices[:, :, :3]
    xyz[:] = xyz @ np.stack((right, np.cross(right, eye), eye), axis=1)
    xy = xyz[:, :, :2]
    xy -= xy.min(axis=(0, 1))
    span = xy.max(axis=(0, 1))
    xy[:] = (xy - span / 2) * min((w - 24)/span[0], (h - 18)/span[1]) + [w/2, h/2]
    depth = np.full((h, w), -np.inf)
    canvas = np.full((h, w, 3), [17, 24, 35], dtype='uint8')
    for face, quad in zip(faces, vertices):
        if face[2:5] @ eye <= 0:
            continue
        for a, b, c in ((quad[0], quad[1], quad[2]), (quad[0], quad[2], quad[3])):
            x0, y0 = np.ceil(np.minimum(np.minimum(a[:2], b[:2]), c[:2])).astype(int)
            x1, y1 = np.floor(np.maximum(np.maximum(a[:2], b[:2]), c[:2])).astype(int)
            if x0 > x1 or y0 > y1:
                continue
            p, q = b - a, c - a
            det = p[0]*q[1] - p[1]*q[0]
            if abs(det) < 1e-7:
                continue
            y, x = np.ogrid[y0:y1+1, x0:x1+1]
            u = ((x - a[0])*q[1] - (y - a[1])*q[0]) / det
            v = ((y - a[1])*p[0] - (x - a[0])*p[1]) / det
            z = a[2] + u*p[2] + v*q[2]
            buf = depth[y0:y1+1, x0:x1+1]
            mask = (u >= -1e-7) & (v >= -1e-7) & (u + v <= 1.0000001) & (z > buf)
            if not mask.any():
                continue
            buf[mask] = z[mask]
            tx = (a[3] + u[mask]*p[3] + v[mask]*q[3]).astype(int)
            ty = (a[4] + u[mask]*p[4] + v[mask]*q[4]).astype(int)
            canvas[y0:y1+1, x0:x1+1][mask] = atlas[ty, tx] * (face[1] / 255)
    return Image.fromarray(canvas)


def preview(textures, path):
    guns = geometry()
    if textures.keys() != guns.keys():
        raise ValueError('Java 物品 ID 与图集不一致')
    w, h = 570, 273
    sheet = Image.new('RGB', (4*w, ((len(guns) + 3)//4)*h), '#0c121e')
    draw = ImageDraw.Draw(sheet)
    font = ImageFont.load_default(size=16)
    for i, (item, faces) in enumerate(guns.items()):
        x, y = i % 4 * w, i // 4 * h
        sheet.paste(raster(faces, textures[item], w-4, h-38), (x, y+33))
        draw.text((x+13, y+7), f'{i+1:02}   {item.upper()}', font=font, fill='#dce6ef')
        for j, color in enumerate(list(FINISHES.values())[i].split()):
            draw.rectangle((x+w-86+j*23, y+13, x+w-66+j*23, y+19), fill='#' + color)
    path.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(path)
    print(path)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument('--check', action='store_true', help='只校验 PNG 与模型引用，不覆盖资源')
    mode.add_argument('--models', action='store_true', help='同时重建模型 JSON；默认只写 PNG')
    parser.add_argument('--preview', type=Path, metavar='FILE.png', help='另校验真实几何和 UV 并输出静态预览')
    args = parser.parse_args()
    textures = generate(args.check, args.models)
    if args.preview:
        preview(textures, args.preview)
