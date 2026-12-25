"""SRE 静态武器：模型单位 → 像素岛 → Java 版 0..16 UV。"""
from pathlib import Path
from PIL import Image, ImageDraw
import json
import math

ROOT = Path(__file__).resolve().parents[1] / 'src/main'
ASSETS = ROOT / 'resources/assets'
DENSITY = 6
PAD = 3
AXES = {'north': (0, 1), 'south': (0, 1), 'west': (2, 1), 'east': (2, 1), 'up': (0, 2), 'down': (0, 2)}
BASE = dict(black='1c2431', iron='465364', steel='99abba', rubber='2c3341', grip='935235',
            shade='304155', hull='667f97', trim='edb057', safety='ea573d', glow='66efed')


def ramp(color):
    base = bytes.fromhex(color)
    return [tuple(round(c*(1-t)+s*t) for c, s in zip(base, light))
            for t, light in ((.63,(9,14,29)), (.27,(14,20,37)), (0,base), (.24,(231,239,247)), (.53,(255,245,215)))]


def paint(key, palette, mark):
    mat, w, h = key
    color = palette.get(mat, palette['shade'])
    dark, low, base, hi, lit = ramp(color)
    ink, accent, light = ('#'+palette[k] for k in ('black','trim','glow'))
    tile = Image.new('RGB', (w,h), base)
    draw = ImageDraw.Draw(tile)
    if min(w,h) < 3:
        if mat == 'glow': draw.line((0,0,w-1,0),lit)
        return tile
    if mat == 'grip':
        for y in range(2,h-1,4):
            for x in range(1,w-1):
                dy = round(math.sin(.35*x+y)*1.2)
                draw.point((x,y+dy),low)
                if (x+y)%7 < 4: draw.point((x,y+dy-1),hi)
    elif mat == 'rubber':
        for y in range(3,h-1,4): draw.line((1,y,w-2,y-1),low)
    elif mat == 'stripe':
        for x in range(-h,w,8): draw.line((x,h,x+h,0),ink,4)
    elif mat == 'glow':
        draw.rectangle((w//5,h//5,w-1-w//5,h-1-h//5),lit)
    else:
        if h >= 6: draw.rectangle((0,h-h//4,w-1,h-1),low)
        if min(w,h) >= 5 and mat in ('iron','steel','hull','trim'):
            draw.line((w//4,1,w*2//3,1),hi)
            if w > 18:
                draw.line((w*3//4,2,w*3//4+2,2),hi)
                draw.line((2,h-2,w//4,h-2),dark)
    draw.line((0,h-1,w-1,h-1,w-1,0),dark)
    draw.line((0,h-2,0,0,w-2,0),hi)
    if min(w,h) < 5: return tile
    if mat in ('bore','lens','scope','badge','dial'):
        n = min(w,h,32)
        icon = Image.new('RGB',(32,32),base)
        d = ImageDraw.Draw(icon)
        if mat in ('bore','lens','dial'):
            for r, col in [(15,ink),(13,hi),(11,dark),(9,'#0b1120' if mat=='bore' else '#1c526c')]:
                d.ellipse((16-r,16-r,15+r,15+r),col)
            if mat == 'lens':
                d.polygon([(8,15),(14,8),(19,8),(9,19)],light)
                d.line((19,22,23,18),'#dbfffa',2)
            if mat == 'dial': d.line((16,16,22,11),accent,2)
        elif mat == 'scope':
            d.rectangle((1,1,30,30),ink)
            for i in range(6,29,5):
                d.line((i,3,i,28),'#235068'); d.line((3,i,28,i),'#235068')
            d.ellipse((6,6,25,25),outline=light); d.line((16,4,16,27),light)
            d.polygon([(11,20),(16,12),(21,20),(16,18)],accent)
        else:
            d.polygon([(1,16),(16,1),(30,16),(16,30)],accent)
            d.polygon([(5,16),(16,5),(26,16),(16,26)],ink)
            if mark == 'wing': d.polygon([(3,11),(16,15),(29,11),(17,22),(14,22)],'#fff6d7')
            elif mark == 'cross':
                d.rectangle((14,7,17,24),light); d.rectangle((9,12,22,15),light)
            elif mark == 'star':
                d.polygon([(16,5),(19,12),(27,13),(21,18),(23,26),(16,21),(9,26),(11,18),(5,13),(13,12)],accent)
            elif mark == 'skull':
                d.rectangle((9,10,22,20),lit); d.rectangle((12,20,19,24),lit)
                for x in (11,17): d.rectangle((x,13,x+3,16),ink)
            elif mark == 'flame':
                d.polygon([(16,5),(23,18),(20,23),(12,23),(9,17),(13,12),(14,17)],accent)
                d.polygon([(16,14),(19,21),(13,21)],light)
            elif mark == 'jack':
                d.rectangle((8,10,23,22),accent)
                for x in (10,17): d.polygon([(x,12),(x+4,15),(x,15)],ink)
                d.line((10,18,14,20,17,18,21,19),ink,2)
            else: d.polygon([(17,6),(9,17),(15,17),(13,25),(23,13),(17,13)],'#fff4cd')
        tile.paste(icon.resize((n,n),Image.Resampling.NEAREST),((w-n)//2,(h-n)//2))
    elif mat == 'net':
        for x in range(-h,w,6):
            draw.line((x,h,x+h,0),hi); draw.line((x,0,x+h,h),hi)
    elif mat == 'vents':
        for x in range(2,w-3,5):
            draw.line((x+1,h-2,x+3,2),hi,2); draw.line((x,h-3,x+2,1),ink,2)
    elif mat in ('bolts','panel'):
        for x in (1,w-4):
            for y in (1,h-4):
                draw.rectangle((x,y,x+2,y+2),dark); draw.point((x+1,y),lit)
        if w>=15 and h>=8:
            draw.line((5,h-4,w//2,h-4,w//2+3,h-7,w-5,h-7),ink)
            draw.line((5,2,w//2,2),accent)
    return tile


def pack(keys):
    # 同材质、同像素尺寸的面才允许复用；长边优先，按行打包。
    for side in (128,256,512,1024):
        positions = {}
        x = y = row = 0
        for key in sorted(keys, key=lambda k: (-k[2],-k[1],k[0])):
            _,w,h = key
            if w+2*PAD > side: break
            if x+w+2*PAD > side:
                x,y,row = 0,y+row,0
            if y+h+2*PAD > side: break
            positions[key] = x+PAD,y+PAD
            x += w+2*PAD
            row = max(row,h+2*PAD)
        else: return side,positions
    raise ValueError('UV 图集超过 1024 px')


def bake(parts, colors, mark='bolt'):
    palette = BASE | colors
    palette.update(stripe=palette['trim'], panel=palette['hull'], bolts=palette['iron'])
    side, slots = pack({key for part in parts for key in part['faces'].values()})
    image = Image.new('RGB',(side,side),'#'+palette['black'])
    for key,(x,y) in slots.items():
        tile = paint(key,palette,mark)
        w,h = tile.size
        for j in range(-PAD,h+PAD):
            sy = min(h-1,max(0,j))
            line = tile.crop((0,sy,w,sy+1))
            image.paste(line,(x,y+j))
            image.paste(line.getpixel((0,0)),(x-PAD,y+j,x,y+j+1))
            image.paste(line.getpixel((w-1,0)),(x+w,y+j,x+w+PAD,y+j+1))
    result = []
    for part in parts:
        faces = {}
        for face,key in part['faces'].items():
            x,y = slots[key]
            uv = [v*16/side for v in (x,y,x+key[1],y+key[2])]
            faces[face] = {'uv':uv,'texture':'#body'}
        result.append(part | {'faces':faces})
    return result,image


class Model:
    def __init__(self,name):
        self.name = name
        self.elements = []

    def box(self,mat,x1,y1,z1,x2,y2,z2,*,rot=None,faces=None,sides='nsewud'):
        def point(*xyz): return [round(v+8,3) for v in xyz]
        start,end = point(x1,y1,z1),point(x2,y2,z2)
        if not all(-16<=a<b<=32 for a,b in zip(start,end)):
            raise ValueError((self.name,mat,start,end))
        size = [max(1,round((b-a)*DENSITY)) for a,b in zip(start,end)]
        part = {'from':start,'to':end,'faces':{}}
        if rot:
            axis,angle,origin = rot
            if axis not in ('x','y','z') or angle not in (-45,-22.5,22.5,45): raise ValueError(rot)
            part['rotation'] = {'axis':axis,'angle':angle,'origin':point(*origin)}
        for face,(u,v) in AXES.items():
            if face[0] in sides:
                material = (faces or {}).get(face,mat)
                if material in ('badge','bore','scope','lens','dial','panel','vents','bolts') and face not in (faces or {}):
                    material = 'shade'
                part['faces'][face] = (material,size[u],size[v])
        self.elements.append(part)

    def tube(self,mat,z1,z2,radius,x=0,y=0):
        r,w = radius,radius*(math.sqrt(2)-1)
        self.box(mat,x-w,y-r,z1,x+w,y+r,z2,sides='nsud')
        self.box(mat,x-r,y-w,z1+.006,x+r,y+w,z2-.006,sides='nsew')
        for delta,angle in ((.012,-45),(.018,45)):
            self.box(mat,x-r,y-w,z1+delta,x+r,y+w,z2-delta,rot=('z',angle,(x,y,0)),sides='nsew')


def encode(meta, parts):
    lines = ',\n    '.join(json.dumps(part,separators=(',',':')) for part in parts)
    return (json.dumps(meta,indent=2)[:-2]+',\n  "elements": [\n    '+lines+'\n  ]\n}\n').encode()


def png(image):
    from io import BytesIO
    data = BytesIO()
    image.save(data,'PNG',optimize=True)
    return data.getvalue()
