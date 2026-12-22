"""生成两款肩扛发射筒。模型以筒轴中点为原点，-Z 是筒口，Y 向上。"""
import json
import math
from pathlib import Path
from random import Random

from PIL import Image, ImageDraw


ASSETS = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/noellesroles'
MATERIALS = ('iron', 'black', 'steel', 'rubber', 'hull', 'shade', 'trim', 'grip',
             'stripe', 'vents', 'bore', 'badge', 'glow', 'scope', 'safety', 'bolts')


def texture(name, guided):
    """每块 32 像素。不同表面有独立磨边、铆钉、条纹和徽记，不用外部素材或字体。"""
    colors = ['344154', '161c28', '8394a4', '292736', 'e1e5d8', '35518b', 'ff9736', '293861',
              'fa9c36', '25334b', '222a34', '29497a', '4ed9f1', '113a58', 'fa5030', '586c83'] if guided else [
              '393f41', '191d22', '899188', '302d2e', '808348', '4e583a', 'c88c42', '9c5433',
              'f6b441', '313938', '262923', '484f30', 'd7ec68', '295345', 'dc4527', '697163']
    atlas = Image.new('RGB', (128, 128))
    rng = Random(762 if guided else 707)
    for i, (material, color) in enumerate(zip(MATERIALS, colors)):
        base = tuple(bytes.fromhex(color))
        tile = Image.new('RGB', (32, 32))
        for y in range(32):
            line = rng.randint(-4, 4)
            for x in range(32):
                light = 13 - y + line + rng.randint(-5, 5)
                if min(x, y) == 0:
                    light += 33
                if max(x, y) == 31:
                    light -= 39
                if material == 'grip' and not guided:
                    light += int(12 * math.sin(1.7 * y + .9 * math.sin(x * .35)))
                if material == 'rubber' or material == 'grip' and guided:
                    light += (12, 5, 0, -15)[y % 4]
                if material == 'stripe' and (x + y) % 16 < 8:
                    light -= 184
                tile.putpixel((x, y), tuple(max(0, min(255, v + light)) for v in base))
        d = ImageDraw.Draw(tile)
        if material in ('iron', 'hull', 'shade', 'steel', 'trim'):
            for _ in range(7):
                x, y = rng.randrange(28), rng.randrange(1, 30)
                d.line((x, y, x + rng.randrange(1, 5), y - 1), tuple(min(255, c + 28) for c in base))
        if material in ('bolts', 'badge', 'scope', 'vents'):
            d.rectangle((1, 1, 30, 30), outline='#1b2127')
            for x in (3, 26):
                for y in (3, 26):
                    d.rectangle((x, y, x + 2, y + 2), '#13191d')
                    d.point((x + 1, y), '#deded3')
        if material == 'vents':
            for x in range(4, 29, 5):
                d.line((x, 24, x + 3, 8), '#9bafb3', 3)
                d.line((x, 23, x + 3, 7), '#080f17', 3)
        if material == 'badge':
            if guided:
                # 对折飞鸟、铜喙与流星尾迹
                d.polygon([(3, 8), (15, 14), (18, 10), (29, 7), (22, 15), (28, 14),
                           (17, 21), (12, 26), (13, 19), (5, 16), (11, 16)], '#eaf4ef')
                d.polygon([(14, 14), (24, 16), (17, 18)], '#ff982f')
                d.line((6, 24, 11, 21), '#69f0fd', 2)
            else:
                d.polygon([(15, 4), (27, 15), (15, 27), (4, 15)], '#e5b85b')
                d.polygon([(15, 7), (24, 15), (15, 24), (7, 15)], '#343b27')
                d.polygon([(17, 8), (10, 17), (15, 17), (13, 23), (21, 13), (16, 13)], '#ffe3a6')
        if material == 'bore':
            for r, fill in ((15, '#626d73'), (14, '#101821'), (12, '#434648'), (11, '#080b10'), (7, '#020408')):
                d.ellipse((15 - r, 15 - r, 16 + r, 16 + r), fill)
        if material == 'scope':
            for n in range(6, 28, 5):
                d.line((n, 4, n, 27), '#246178')
                d.line((4, n, 27, n), '#246178')
            d.ellipse((7, 7, 24, 24), outline='#6af9ea')
            d.line((16, 4, 16, 27), '#6af9ea')
            d.line((4, 16, 27, 16), '#6af9ea')
            d.polygon([(13, 17), (19, 17), (16, 12)], '#ffda71')
            d.rectangle((20, 10, 22, 12), '#ff7337')
        if material == 'glow':
            d.rectangle((3, 3, 28, 28), outline='#f1ffff', width=2)
            d.rectangle((7, 9, 24, 20), '#d9fff9' if guided else '#ffffc7')
        atlas.paste(tile, (i % 4 * 32, i // 4 * 32))
    atlas.save(ASSETS / f'textures/item/{name}.png', optimize=True)


class Model:
    def __init__(self, name):
        self.name = name
        self.elements = []

    def box(self, mat, x1, y1, z1, x2, y2, z2, *, rot=None, faces=None, sides='nsewud'):
        def point(x, y, z):
            return [round(v + 8, 3) for v in (x, y, z)]
        start, end = point(x1, y1, z1), point(x2, y2, z2)
        assert all(-16 <= a < b <= 32 for a, b in zip(start, end))
        part = {'from': start, 'to': end, 'faces': {}}
        if rot:
            axis, angle, pivot = rot
            part['rotation'] = {'axis': axis, 'angle': angle, 'origin': point(*pivot)}
        for face in ('north', 'south', 'east', 'west', 'up', 'down'):
            if face[0] not in sides:
                continue
            tile = MATERIALS.index((faces or {}).get(face, mat))
            u, v = tile % 4 * 4, tile // 4 * 4
            part['faces'][face] = {'uv': [u, v, u + 4, v + 4], 'texture': '#body'}
        self.elements.append(part)

    def tube(self, mat, z1, z2, radius, x=0, y=0):
        # 四组窄面拼八棱管。端面交叠处轻微错层，避免共面闪烁。
        r, w = radius, radius * (math.sqrt(2) - 1)
        self.box(mat, x - w, y - r, z1, x + w, y + r, z2, sides='nsud')
        self.box(mat, x - r, y - w, z1 + .006, x + r, y + w, z2 - .006, sides='nsew')
        for delta, angle in ((.012, -45), (.018, 45)):
            self.box(mat, x - r, y - w, z1 + delta, x + r, y + w, z2 - delta,
                     rot=('z', angle, (x, y, 0)), sides='nsew')

    def handle(self, z):
        b = self.box
        b('iron', -1.04, -2.38, z - 3.1, 1.04, -1.25, z + 1.15)
        b('grip', -.81, -5.95, z - .89, .81, -1.85, z + .89, rot=('x', -22.5, (0, -2.1, z)))
        b('rubber', -.91, -6.27, z - .98, .91, -5.86, z + .98, rot=('x', -22.5, (0, -2.1, z)))
        b('black', -.39, -4.05, z - 2.58, .39, -2.26, z - 2.21)
        b('black', -.39, -4.17, z - 2.62, .39, -3.86, z + .1)
        b('trim', -.24, -3.55, z - 1.66, .24, -2.31, z - 1.35, rot=('x', -22.5, (0, -2.3, z - 1.5)))
        b('safety', -1.1, -2.07, z - .28, 1.1, -1.58, z + .29)

    def sight(self, z, front, guided):
        # 中间保留真正通透的觇孔，准星与第一人称瞄准高度一致。
        b = self.box
        rim = 'shade' if guided else 'iron'
        b('black', -.78, 1.3, z - .85, .78, 3.51, z + .85)
        b(rim, -1.72, 3.41, z - .87, 1.72, 4.07, z + .85)
        for x in (-1.51, 1.51):
            b(rim, x - .23, 4.04, z - .56, x + .23, 6.61, z + .65)
            b('glow', x - .17, 5.14, z + .64, x + .17, 5.48, z + .73)
        b('steel', -1.76, 6.48, z - .63, 1.76, 6.9, z + .69)
        b('black', -.42, 1.35, front, .42, 4.54, front + .67)
        b('trim', -.16, 4.47, front, .16, 4.98, front + .65)
        b('glow', -.16, 4.96, front, .16, 5.22, front + .69)

    def save(self, gui_scale, *, empty=False, overrides=None):
        def view(scale, rotation=(0, 0, 0), translation=(0, 0, 0)):
            return {'rotation': rotation, 'translation': translation, 'scale': [scale] * 3}
        display = {'gui': view(gui_scale, (55, -55, 45), (1.7 if empty else 0, .8 if empty else 0, 0)),
                   'fixed': view(gui_scale, (0, -90, 0)), 'ground': view(.41, (0, 90, 0), (0, 3, 0))}
        for hand in ('righthand', 'lefthand'):
            display['firstperson_' + hand] = view(.7)
            display['thirdperson_' + hand] = view(.86, translation=(.6, 1.25, 3))
        name = self.name + ('_empty' if empty else '')
        model = {'textures': {'body': 'noellesroles:item/' + self.name, 'particle': '#body'}, 'display': display}
        if overrides:
            model['overrides'] = overrides
        # 每行一个部件，方便查看改动和手动微调。
        parts = ',\n    '.join(json.dumps(elem, separators=(',', ':')) for elem in self.elements)
        text = json.dumps(model, indent=2)[:-2] + ',\n  "elements": [\n    ' + parts + '\n  ]\n}\n'
        (ASSETS / f'models/item/{name}.json').write_text(text, encoding='utf-8', newline='\n')
        if not empty:
            texture(name, name == 'niaoshoushou_missile')


def rpg():
    m = Model('rpg')
    b, tube = m.box, m.tube
    # 发射管、木质隔热护套、箍环和外扩尾喷口
    tube('iron', -8.42, 13.62, 1.39)
    tube('steel', -8.65, -7.56, 1.82)
    b('bore', -1.32, -1.32, -8.69, 1.32, 1.32, -8.61)
    tube('trim', -7.07, -6.72, 1.56)
    tube('shade', -4.11, 3.45, 1.63)
    tube('grip', 3.41, 10.73, 1.78)
    for z in (3.34, 6.7, 10.49):
        tube('iron', z, z + .47, 1.96)
    tube('stripe', 11.21, 12.03, 1.56)
    for start, end, r, mat in ((13.5, 14.69, 1.69, 'steel'), (14.65, 15.84, 2.05, 'iron'),
                                (15.8, 16.83, 2.41, 'black'), (16.8, 17.34, 2.62, 'trim')):
        tube(mat, start, end, r)
    b('bore', -1.93, -1.93, 17.33, 1.93, 1.93, 17.39)
    b('rubber', -1.34, -2.42, 7.47, 1.34, -1.41, 10.41)
    b('iron', -1.75, -.94, -.65, 1.75, 1, 2.89, faces={'east': 'bolts', 'west': 'bolts'})
    b('badge', -1.81, -.77, .31, 1.81, .81, 1.89)
    b('grip', -.67, -4.41, -6.33, .67, -1.17, -5.12, rot=('x', 22.5, (0, -1.4, -5.9)))
    m.handle(-.74)
    m.sight(1.61, -6.43, False)
    m.save(.5, empty=True)
    # 露出筒口的阶梯式弹头仅在非冷却状态显示。
    for start, end, r, mat in ((-10.63, -8.64, 1.04, 'black'), (-11.52, -10.58, 1.52, 'shade'),
                                (-13.55, -11.47, 2.09, 'hull'), (-14.11, -13.5, 2.13, 'trim'),
                                (-14.98, -14.06, 1.9, 'hull'), (-15.82, -14.93, 1.52, 'hull'),
                                (-16.68, -15.77, 1.04, 'shade')):
        tube(mat, start, end, r)
    b('steel', -.56, -.56, -17.5, .56, .56, -16.64)
    b('trim', -.38, -.38, -17.92, .38, .38, -17.44)
    m.save(.48, overrides=[{'predicate': {'cooldown': .001}, 'model': 'noellesroles:item/rpg_empty'}])


def guided():
    m = Model('niaoshoushou_missile')
    b, tube = m.box, m.tube
    # 冷色陶瓷外壳、分体式收纳筒、双端防撞环和翼状护板
    tube('iron', -12.36, 11.98, 2.07)
    for z in (-12.62, 11.33):
        tube('shade', z, z + 1.27, 2.71)
        tube('trim', z + .39, z + .72, 2.8)
    b('bore', -1.98, -1.98, -12.68, 1.98, 1.98, -12.58)
    b('vents', -1.87, -1.87, 12.58, 1.87, 1.87, 12.68)
    for z1, z2 in ((-10.97, -6.24), (-5.62, 3.92), (4.64, 10.88)):
        tube('hull', z1, z2, 2.4)
    for z in (-6.25, 3.91):
        tube('glow', z, z + .64, 2.29)
    b('black', -1.26, -2.96, -9.67, 1.26, -2.29, 7.68)
    b('shade', -1.47, -3.54, -8.75, 1.47, -2.93, -5.1)
    b('rubber', -1.23, -3.79, 5.05, 1.23, -2.85, 9.77)
    b('shade', -.99, 2.26, -9.28, .99, 2.97, 6.74)
    for x in (-2.56, 2.56):
        b('shade', x - .41, -1.37, -10.46, x + .41, 1.39, -6.71,
          faces={'east': 'vents', 'west': 'vents'})
        b('shade', x - .38, -.73, -5.16, x + .38, .76, 3.48)
        b('glow', x - .43, -.15, -4.54, x + .43, .17, -.52)
        b('badge', x - .5, -1.43, .12, x + .5, 1.46, 3.04)
        b('trim', x - .35, -1.41, 5.28, x + .35, 1.47, 6.12)
        b('shade', x - .37, -1.08, 6.64, x + .37, 1.05, 10.51, rot=('x', -22.5, (x, 0, 8.5)))
    # 可见的侧挂雷达终端、状态灯和两根独立天线
    b('iron', -3.9, .28, -.81, -1.58, 1.42, .11)
    b('black', -5.56, -.15, -.92, -3.33, 3.09, .1, faces={'south': 'scope'})
    b('trim', -5.61, 3.05, -1.13, -3.27, 3.41, .35)
    b('glow', -5.34, -.49, -.77, -4.38, -.11, .17)
    b('safety', -4.23, -.49, -.77, -3.69, -.11, .17)
    for z, height in ((1.37, 5.86), (2.24, 4.89)):
        b('iron', 1.66, 1.19, z, 2.46, 2.9, z + .68)
        b('black', 1.89, 2.88, z + .17, 2.23, height, z + .51)
        b('trim', 1.85, height - .04, z + .13, 2.27, height + .41, z + .55)
    m.handle(-.85)
    m.sight(2.63, -8.24, True)
    m.save(.58)


if __name__ == '__main__':
    rpg()
    guided()
