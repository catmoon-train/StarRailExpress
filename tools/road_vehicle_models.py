"""从零构建六款载具。执行 python -X utf8 tools/road_vehicle_models.py，不依赖第三方库。

车身坐标以格计：+X 左、+Y 上、+Z 前。仅在写面时量化到毫米。
零件持有自己的面，调用固定件函数不会改变后续面所归属的组。
"""

import json
from math import cos, degrees, dist, pi, radians, sin, sqrt, tau
from pathlib import Path


OUT = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/noellesroles/vehicle'
SIDES = (1, -1)
HOLE, BLACK, RUBBER, TRIM = '0b1119', '191f28', '232932', '33404e'
STEEL, ALLOY, CHROME, WHITE = '576778', '9daebe', 'd2dfe6', 'ffffff'
GLASS, SMOKE = '72a6bc47', '37637f80'
RED, AMBER, ICE, MINT = 'ff3442', 'ffab21', 'dbf5ff', '5af8da'


def add(a, b):
    return tuple(x + y for x, y in zip(a, b))


def sub(a, b):
    return tuple(x - y for x, y in zip(a, b))


def scale(v, f):
    return tuple(x * f for x in v)


def cross(a, b):
    x, y, z = a
    u, v, w = b
    return (y*w-z*v, z*u-x*w, x*v-y*u)


def unit(a):
    return scale(a, 1 / sqrt(sum(x*x for x in a)))


def lerp(a, b, f):
    return add(a, scale(sub(b, a), f))


def orbit(center, axis, depth, u, v):
    # 三种局部平面均用右手系，对应轮胎、旋翼和仪表。
    return add(center, {'x': (depth, u, v), 'y': (v, depth, u), 'z': (u, v, depth)}[axis])


class Part:
    def __init__(self, pivot):
        self.pivot = tuple(round(c, 4) for c in pivot)
        self.faces = []

    def face(self, color, *points, normal=None, uv=0):
        if normal is not None:
            a, b, c = points[:3]
            n = cross(sub(b, a), sub(c, a))
            if sum(u*v for u, v in zip(n, normal)) < 0:
                points = points[::-1]
        if len(points) == 3:
            points += (points[-1],)
        rgba = int(color + 'ff' if len(color) == 6 else color, 16)
        self.faces.append([rgba, uv, *(round(x*1000) for p in points for x in p)])

    def prism(self, color, start, end):
        # 截面从轴的正端向原点看逆时针排列。
        self.face(color, *start[::-1])
        self.face(color, *end)
        for i in range(4):
            self.face(color, start[i-1], start[i], end[i], end[i-1])

    def box(self, color, x, y, z, w, h, length, angle=0, axis='x'):
        assert min(w, h, length) > 0
        c, s = cos(radians(angle)), sin(radians(angle))

        def vertex(u, v, t):
            a, b, d = u*w/2, v*h/2, t*length/2
            if axis == 'x':
                b, d = b*c-d*s, b*s+d*c
            elif axis == 'y':
                a, d = a*c+d*s, d*c-a*s
            else:
                a, b = a*c-b*s, b*c+a*s
            return (x+a, y+b, z+d)

        self.prism(color, *[[vertex(u, v, t) for u, v in ((-1,-1), (1,-1), (1,1), (-1,1))]
                            for t in (-1, 1)])

    def beam(self, color, a, b, thickness, width=None):
        n = unit(sub(b, a))
        side = unit(cross(n, (1,0,0) if abs(n[0]) < .92 else (0,1,0)))
        u, v = scale(cross(side, n), (width or thickness)/2), scale(side, thickness/2)
        corners = [add(scale(u, i), scale(v, j)) for i, j in ((-1,-1), (1,-1), (1,1), (-1,1))]
        self.prism(color, *[[add(p, c) for c in corners] for p in (a, b)])

    def lathe(self, center, axis, sign, n, start, *profile):
        """沿带颜色的折线车削，深度从背到正，半径为零时收成三角扇。"""
        def loop(depth, r):
            return [orbit(center, axis, sign*depth, r*cos(i*tau/n), r*sin(i*tau/n)) for i in range(n)]

        a = loop(*start)
        for color, depth, radius in profile:
            b = loop(depth, radius)
            for i in range(n):
                if a[i-1] == a[i]:
                    q = (a[i], b[i], b[i-1])
                elif not radius:
                    q = (a[i-1], a[i], b[i])
                else:
                    q = (a[i-1], a[i], b[i], b[i-1])
                self.face(color, *(q if sign == 1 else q[::-1]))
            a = b

    def loft(self, color, *stations):
        """用沿 Z 递增的八边形站位放样；每站为 z、半宽、底、顶、横倒角、纵倒角。"""
        prev = None
        for z, x, low, high, dx, dy in stations:
            assert x > dx > 0 and high-low > 2*dy > 0
            ring = [(u, v, z) for u, v in ((-x+dx, low), (x-dx, low), (x, low+dy),
                    (x, high-dy), (x-dx, high), (-x+dx, high), (-x, high-dy), (-x, low+dy))]
            if prev:
                assert z > prev[0][2]
                for i in range(8):
                    self.face(color, prev[i-1], prev[i], ring[i], ring[i-1])
            if not prev or z == stations[-1][0]:
                for i in range(1, 7):
                    self.face(color, ring[0], ring[i], ring[i+1], normal=(0, 0, 1 if prev else -1))
            prev = ring

    def decal(self, x, y, z, w, h, side, row):
        # 原图集：正面看时的左下、右下、右上、左上。
        self.face(WHITE, (x-side*w/2,y-h/2,z), (x+side*w/2,y-h/2,z),
                  (x+side*w/2,y+h/2,z), (x-side*w/2,y+h/2,z), uv=row)


class Model:
    def __init__(self):
        self.parts = {}
        self.body = self.part('body')

    def part(self, name, pivot=None):
        if name not in self.parts:
            self.parts[name] = Part(pivot or (0, 0, 0))
        elif pivot is not None:
            raise ValueError('重复指定旋转中心：' + name)
        return self.parts[name]

    def lamp(self, s):
        return self.part('left' if s > 0 else 'right')

    def turn(self, s):
        return self.part('turnL' if s > 0 else 'turnR')


def plate(b, y, z, x=0, w=.42):
    s = 1 if z > 0 else -1
    b.box(BLACK, x, y, z-s*.017, w+.032, w*.367+.024, .026)
    b.decal(x, y, z, w, w*.367, s, 3)


def lens(m, s, x, y, z, r):
    # 金属反射杯和黑色灯座不随灯泡熄灭或损坏。
    m.body.lathe((x,y,z), 'z', 1, 16, (-.036,r*1.12), (BLACK,0,r*1.12),
                 (CHROME,.005,r), (ALLOY,.001,r*.81))
    m.lamp(s).lathe((x,y,z), 'z', 1, 16, (.002,r*.84), ('a8d6f3',.011,r*.63), (ICE,.018,0))


def wheel(p, center, s, r, width, kind, axis='x'):
    # 垂直截面包含胎肩、胎侧压纹、凹进的轮圈与刹车盘；双胎共用一个轴心。
    heavy = kind in ('truck', 'dual', 'bus')
    offroad = kind == 'trail'
    n = 24 if not offroad else 32
    d = width / 2
    delta = .575 if heavy else .525 if offroad or kind == 'kart' else .636
    rim = r*delta
    base = r*.957 if offroad else r
    tread = [(RUBBER,-.76*d,base)]
    if kind == 'dual':
        tread += [(BLACK,-.055*d,r), (RUBBER,-.03*d,.832*r), (HOLE,.03*d,.832*r),
                  (RUBBER,.055*d,r)]
    tread += [(BLACK,.76*d,base), (RUBBER,.965*d,.899*r), ('292e37',d,.754*r),
              (BLACK,.984*d,rim*1.06), (RUBBER,.946*d,rim), (CHROME,.94*d,rim*.905),
              (STEEL,.61*d,rim*.842), (HOLE,.61*d,0)]
    p.lathe(center, axis, s, n, (-d,0), (BLACK,-d,.868*r), *tread)
    if offroad:
        # 错列咬边胎块，最高点恰好为名义半径。
        for j in range(32):
            a, b = tau*j/n, tau*(j+.81)/n
            def tread_point(q, t, radius):
                return orbit(center, axis, s*t*d, r*radius*cos(q), r*radius*sin(q))
            for sign in SIDES:
                x = .72*sign
                v0 = tread_point(a, x, 1)
                v1 = tread_point(b, x, 1)
                v2 = tread_point(b+.052, 0, .994)
                v3 = tread_point(a+.052, 0, .994)
                p.face('30353b', v0, v1, v2, v3, normal=sub(v0, center))
                p.face(RUBBER, v1, v0, tread_point(a,.94*sign,.886), tread_point(b,.94*sign,.886),
                       normal=sub(v0, center))
                p.face(BLACK, v0, v3, tread_point(a+.052,0,.95), tread_point(a,x,.95))
    tone = '728090' if heavy else '695f4b' if offroad else 'e0aa3d' if kind == 'kart' else ALLOY
    p.lathe(center, axis, s, 12, (.616*d,.683*rim), (STEEL,.624*d,.245*rim),
            (BLACK,.909*d,.31*rim), (tone,.96*d,.225*rim), (TRIM,.96*d,0))
    count = 8 if heavy or offroad else 3 if kind == 'kart' else 5
    for j in range(count):
        a = j*tau/count
        for off in (-.115,.115) if kind == 'city' else (0,):
            v = a+off
            point = orbit(center, axis, s*.765*d, rim*.59*cos(v), rim*.59*sin(v))
            w = rim * (.126 if kind == 'city' else .247 if heavy else .279)
            size = (.232*d,.69*rim,w) if axis == 'x' else (.69*rim,w,.232*d)
            p.box(tone, *point, *size, degrees(v), axis)
        bolt = orbit(center, axis, s*.902*d, rim*.4*cos(a), rim*.4*sin(a))
        p.box(CHROME, *bolt, *([rim*.095]*3), degrees(a), axis)


def axles(m, x, r, stations, width, kind):
    b = m.body
    for i, z in enumerate(stations):
        dual = i and kind == 'truck'
        w = .412 if dual else width
        for j, s in enumerate(SIDES):
            pivot = (s*x,r,z)
            wheel(m.part('wheel'+str(2*i+j), pivot), pivot, s, r, w, 'dual' if dual else kind)
            b.box(BLACK, s*x*.61, r, z, x*.62, r*.23, r*.21)
        b.box(TRIM, 0,r,z, x*.75, r*.22, r*.225)
        if kind != 'kart':
            b.lathe((0,r,z), 'x', 1, 10, (-.42*r,.143*r), (BLACK,-.21*r,.344*r),
                    (TRIM,.21*r,.344*r), (BLACK,.42*r,.143*r))


def arch(b, s, x, inner, z, r, top, paint, edge=BLACK, gap=.032, lip=.03):
    # 不用穿过车轮的实心方盒；眉口、弧形轮井和上方蒙皮分别缝合。
    radius = r + gap
    assert top > r+radius+lip
    for i in range(12):
        def arc(j, rad, xx):
            a = pi*j/12
            return (s*xx, r+rad*sin(a), z+rad*cos(a))
        p, q = (arc(j, radius, x) for j in (i, i+1))
        a, c = (arc(j, radius+lip, x-.012) for j in (i, i+1))
        b.face(edge, p,q,c,a, normal=(s,0,0))
        b.face(paint, a,c,(s*(x-.026),top,c[2]),(s*(x-.026),top,a[2]), normal=(s,0,0))
        b.face(BLACK, p,q,arc(i+1,radius,inner),arc(i,radius,inner), normal=(0,-1,0))
    b.box(paint, s*(inner+x-.026)/2, top+.008, z, x-.026-inner, .016, 2*(radius+lip))


def wind(m, low, high, wipers=2, frame=BLACK, tint=GLASS):
    """前后玻璃的每条边用（半宽、高、纵坐标）描述。"""
    b = m.body
    x, y, z = low
    w, h, t = high
    sign = 1 if z > 0 else -1
    a, c, d, e = (-x,y,z), (x,y,z), (w,h,t), (-w,h,t)
    m.part('windscreen').face(tint, a,c,d,e, normal=(0,0,sign))
    for p, q in ((a,c),(e,d),(a,e),(c,d)):
        b.beam(frame, p,q,.042)
    for i in range(wipers):
        k = (-1 + (i+.5)*2/wipers)*x
        p = (k-.69*x/wipers, y+.04, z+sign*.019+(t-z)*.04/(h-y))
        q = (k+.69*x/wipers, y+.109, z+sign*.019+(t-z)*.109/(h-y))
        b.beam(BLACK,p,q,.016)
        b.beam(TRIM,(k+.54*x/wipers,y,z+sign*.022),lerp(p,q,.51),.014)


def window(p, s, bottom, top, tint=SMOKE, frame=BLACK, thick=.032):
    # 每层给定侧面 X、高、后边和前边；向上收窄时玻璃仍跟随框架。
    x, y, rear, front = bottom
    w, h, r, f = top
    a, b, c, d = (s*x,y,front), (s*x,y,rear), (s*w,h,r), (s*w,h,f)
    p.face(tint, a,b,c,d,normal=(s,0,0))
    for u, v in ((a,b),(b,c),(c,d),(d,a)):
        p.beam(frame,u,v,thick)


def door(m, index, x, front, rear, base, belt, top, roof_x, paint, rake=0, back=0,
         mirror=0, inset=TRIM, frame=BLACK, extension=None):
    s = SIDES[index % 2]
    p = m.part('door'+str(index), (s*x,(base+belt)/2,front))
    mid, length = (front+rear)/2, front-rear
    p.box(paint, s*x,(base+belt)/2,mid, .084,belt-base,length)
    p.box(inset, s*(x-.06),(base+belt)/2,mid, .04,belt-base-.035,length-.048)
    if extension:
        y, end = extension
        p.box(paint, s*x,(y+base)/2,(end+rear)/2,.084,base-y,end-rear)
        p.box(inset, s*(x-.06),(y+base)/2,(end+rear)/2,.036,base-y,end-rear-.031)
    p.box(BLACK,s*x,belt,mid,.091,.046,length)
    p.box(ALLOY,s*(x+.045),belt-.026,mid,.009,.014,length-.014)
    p.box(BLACK,s*(x+.044),belt-.153,rear+.188,.023,.064,.214)
    p.box(ALLOY,s*(x+.061),belt-.144,rear+.181,.025,.032,.16)
    # 内扶手、开门拉柄、窗控按钮。
    p.box(BLACK,s*(x-.105),belt-.225,mid,.074,.062,length*.59)
    p.box(STEEL,s*(x-.116),belt-.125,mid+.097,.032,.051,.15)
    p.box(CHROME,s*(x-.134),belt-.13,mid+.101,.017,.019,.11)
    p.box(ALLOY,s*(x-.103),belt-.19,mid+.21,.033,.014,.055)
    # 门内软包嵌条、底部储物门袋与扬声器格栅。
    if belt-base > .38 and length > .65:
        p.box(ALLOY,s*(x-.083),belt-.068,mid,.014,.022,length-.11)
        p.box(BLACK,s*(x-.094),base+.118,mid-.06,.042,.118,length*.52)
        p.box(HOLE,s*(x-.099),base+.155,mid-.06,.028,.052,length*.46)
        spk_z = min(front-.22, mid+length*.28)
        p.lathe((s*(x-.086),base+.175,spk_z),'x',-s,10,(0,.068),(TRIM,.011,.068),(BLACK,.014,.056),(HOLE,.016,0))
    window(p,s,(x,belt+.016,rear+.021,front-.021),
           (roof_x,top-.02,rear+.021+back,front-.021-rake),GLASS,frame,.04)
    if mirror:
        # 镜架和镜片随门开启，折收宽度计入标称车宽。
        z = front-.203
        h = .294 if base > 1 else .164
        p.beam(BLACK,(s*x,belt+.018,z+.062),(s*(mirror-.052),belt+.104,z),.044)
        p.box(BLACK,s*(mirror-.048),belt+.111,z,.096,h,.11)
        p.box('86a6be',s*(mirror-.048),belt+.111,z-.059,.074,h-.028,.015)
        p.box(paint,s*(mirror-.049),belt+.129,z+.052,.088,h*.6,.027)
    return p


def seats(m, x, y, rows, floor, color, insert, style='road'):
    bus = style == 'bus'
    w = .534 if bus else .604 if x > .5 else .552
    for i, z in enumerate(rows):
        for j, s in enumerate(SIDES):
            u = x*s
            p = m.part('seat'+str(i*2+j), (u,y,z))
            p.box(BLACK,u,(floor+y-.117)/2,z,w*.62,y-.117-floor,.364)
            p.box(color,u,y-.066,z,w,.128,.513)
            p.box(insert,u,y-.009,z+.018,w*.74,.018,.423)
            p.box(color,u,y+.296,z-.249,w,.642,.126,-8)
            p.box(insert,u,y+.309,z-.18,w*.705,.507,.035,-8)
            if bus:
                p.box(color,u,y+.61,z-.29,w*.95,.115,.149,-8)
                for t in SIDES:
                    p.box(TRIM,u+t*.137,y+.69,z-.303,.031,.093,.031)
                p.box(AMBER,u,y+.732,z-.303,.302,.031,.031)
                p.box(STEEL,u,y+.413,z-.344,w*.83,.048,.037,-8)
            else:
                for t in SIDES:
                    p.box(color,u+t*w*.425,y+.303,z-.163,w*.124,.544,.08,-8)
                    p.box(ALLOY,u+t*.095,y+.652,z-.297,.022,.135,.025)
                    p.box(color,u+t*w*.437,y-.001,z+.034,w*.115,.063,.425)
                p.box(color,u,y+.754,z-.307,w*.64,.174,.143,-8)
                p.box(TRIM,u-s*.304,y+.024,z-.094,.043,.098,.062,-15)
                p.box(RED,u-s*.304,y+.073,z-.103,.029,.012,.044)


def gauge(m, i, x, y, z, r):
    b = m.body
    b.lathe((x,y,z),'z',-1,20,(-.021,r),(STEEL,.004,r),(CHROME,.009,.88*r),
            (BLACK,.005,.817*r),(HOLE,.005,0))
    for j in range(13):
        a = radians(-40+j*263/12)
        b.box(ICE if j < 10 else RED, x+.665*r*cos(a),y+.665*r*sin(a),z-.008,
              r*(.231 if j%3==0 else .117),.005,.003,degrees(a),'z')
    pivot = (x,y,z-.014)
    p = m.part('needle'+str(i),pivot)
    p.beam('ff5036', pivot, (x+r*.54,y-r*.454,z-.014),.006)
    p.box(CHROME,*pivot,.014,.014,.009)


def steering(m, x, y, z, r, accent):
    p = m.part('steering',(x,y,z))
    p.lathe((x,y,z),'z',1,24,(-.017,.87*r),(BLACK,-.017,r),(TRIM,.017,r),
            (BLACK,.017,.87*r),(BLACK,-.017,.87*r))
    p.box(TRIM,x,y,z,1.852*r,.039,.032)
    p.box(TRIM,x,y-.461*r,z,.039,.928*r,.032)
    p.box(STEEL,x,y,z-.005,.749*r,.52*r,.045)
    p.box(BLACK,x,y,z-.029,.626*r,.435*r,.019)
    p.box(accent,x,y,z-.04,.247*r,.145*r,.007)
    p.box(accent,x,y+.93*r,z,.025,.142*r,.038)
    for s in SIDES:
        p.box(ALLOY,x+s*r*.522,y,z-.019,.024,.015,.01)


def cockpit(m, x, y, z, width, floor, accent, style='road'):
    # 操纵中心在驾驶座前 0.38、高 0.40；屏幕中心前 0.55、高 0.46。
    b = m.body
    pilot = style == 'pilot'
    h, t = y+.4, z+.38
    b.box(TRIM,0,y+.237,z+.753,2*width,.339,.268)
    b.box(BLACK,0,y+.416,z+.754,2*width+.012,.053,.274)
    b.box(ALLOY,0,y+.314,z+.614,2*width-.037,.015,.021)
    b.box(BLACK,0,y+.325,z+.607,.343,.489,.099)
    b.box(STEEL,0,y+.46,z+.571,.317,.161,.038)
    b.decal(0,y+.46,z+.55,.29,.126,-1,5)
    for j in range(5):
        b.box(RED if j == 2 else MINT,(j-2)*.049,y+.34,z+.552,.033,.019,.014)
    for s in SIDES:
        b.lathe((s*.088,y+.242,z+.551),'z',-1,10,(0,.036),(ALLOY,.018,.032),(TRIM,.019,0))
        b.box(HOLE,s*(width-.119),y+.367,z+.608,.18,.085,.022)
        for j in range(3):
            b.box(STEEL,s*(width-.119),y+.343+j*.024,z+.595,.154,.009,.012)
    b.box(BLACK,x,y+.42,z+.591,.454,.221,.158)
    b.box(TRIM,x,y+.528,z+.58,.47,.026,.176)
    for i in range(2):
        gauge(m,i,x+(2*i-1)*.098,y+.408,z+.501,.079)
    if pilot:
        # 周期变距杆：杆脚及防尘罩固定，顶部带扳机的操纵柄绕 Z 摆动。
        b.beam(BLACK,(x,floor,z+.265),(x,h-.063,t),.042)
        b.box(TRIM,x,floor+.028,z+.265,.131,.056,.124)
        p = m.part('steering',(x,h,t))
        p.box(BLACK,x,h,t,.067,.186,.081,-12)
        p.box(STEEL,x,h+.065,t-.01,.103,.095,.074,-12)
        p.box(RED,x-.024,h+.091,t-.05,.023,.022,.018)
        p.box(MINT,x+.018,h+.05,t-.051,.029,.018,.016)
        p.box(AMBER,x,h+.019,t+.038,.036,.054,.022)
        for s in SIDES:
            b.beam(TRIM,(s*.784,floor,z-.184),(s*.784,y+.187,z+.193),.036)
            b.box(BLACK,s*.784,y+.177,z+.189,.069,.071,.149,-22)
            b.lathe((s*.469,y+.257,z+.596),'z',-1,12,(0,.066),(CHROME,.008,.056),(BLACK,.008,0))
            b.box(AMBER,s*.469,y+.257,z+.584,.091,.008,.009,-12,'z')
    else:
        b.box(BLACK,x,h-.032,t+.086,.092,.082,.157)
        b.beam(TRIM,(x,h-.035,t+.058),(x+.211,h+.013,t+.083),.018)
        steering(m,x,h,t,.19 if x>.5 else .169,accent)
    if style != 'bus':
        b.box(TRIM,0,y-.016,z+.08,.211,.164,.63)
        b.box(BLACK,0,y+.068,z+.219,.154,.021,.19)
        b.beam(STEEL,(0,y+.07,z+.248),(0,y+.199,z+.183),.029)
        b.box(BLACK,0,y+.211,z+.18,.074,.075,.071)
    for u in (x-.093, x+.093):
        b.beam(STEEL,(u,y+.105,z+.686),(u,floor+.081,z+.535),.022)
        b.box(BLACK,u,floor+.084,z+.529,.089,.084,.036,-19)


def cabin_extras(m, kind):
    b = m.body
    if kind == 'dayun':
        # 驾驶室中央扶手箱、双杯架、手刹、手套箱、脚垫与后排卧铺（严格留在 z>=1.44 内）。
        b.box(TRIM,0,1.255,2.14,.26,.19,.44)
        b.box('54423f',0,1.358,2.14,.23,.032,.38)
        for s in SIDES:
            b.lathe((s*.058,1.36,2.42),'y',1,8,(0,.042),(BLACK,.012,.042),(HOLE,.015,.031))
            b.box(BLACK,s*.55,1.158,2.52,.44,.016,.46)
            b.box(TRIM,s*.55,1.168,2.52,.38,.008,.40)
            b.box(BLACK,s*.53,2.785,3.26,.46,.024,.18,-18)
        b.beam(BLACK,(.09,1.22,2.29),(.09,1.37,2.16),.024)
        b.box(ALLOY,.09,1.385,2.15,.032,.028,.055)
        b.box(TRIM,-.56,1.52,2.80,.52,.19,.042)
        b.box(CHROME,-.56,1.57,2.772,.12,.022,.018)
        b.beam(TRIM,(-.96,2.10,3.52),(-.96,2.58,3.44),.028)
        b.box(BLACK,0,2.71,3.34,.22,.068,.032)
        b.box(ALLOY,0,2.71,3.318,.18,.048,.012)
        b.box(TRIM,0,2.78,2.85,1.42,.12,.38)
        for s in SIDES:
            b.box(BLACK,s*.48,2.74,2.67,.36,.07,.034)
        # 驾驶室后排卧铺（床垫、枕头、安全挡栏），完全位于驾驶室内。
        b.box('403736',0,1.21,1.67,1.88,.09,.42)
        b.box('6d5e58',0,1.275,1.67,1.82,.055,.39)
        b.box('a3978c',.69,1.325,1.67,.36,.065,.28)
        b.box(STEEL,0,1.345,1.875,1.76,.025,.022)
    elif kind == 'jeep':
        # 副驾防撞抓手、分动箱短档杆、坡度仪、扶手箱与前后脚垫。
        b.box(TRIM,0,.71,.20,.23,.18,.38)
        b.box('4f5542',0,.808,.18,.21,.03,.32)
        b.beam(BLACK,(.06,.86,.52),(.06,.98,.48),.022)
        b.box(AMBER,.06,.99,.48,.044,.042,.044)
        b.beam(BLACK,(-.05,.86,.49),(-.05,.96,.53),.020)
        b.box(TRIM,-.46,.99,.90,.46,.15,.038)
        b.box(CHROME,-.46,1.03,.874,.11,.02,.016)
        b.beam(BLACK,(-.66,1.12,.89),(-.26,1.12,.89),.026)
        for s in SIDES:
            b.beam(BLACK,(s*.46,1.12,.89),(s*.46,1.12,.97),.022)
            b.box(BLACK,s*.45,.551,.62,.40,.016,.42)
            b.box(BLACK,s*.45,.551,-.36,.38,.016,.34)
            b.box(BLACK,s*.44,1.78,.60,.36,.020,.14,-20)
            b.lathe((s*.05,.808,.38),'y',1,8,(0,.034),(BLACK,.01,.034),(HOLE,.013,.024))
        b.box(BLACK,0,1.26,.90,.16,.075,.075)
        b.box(MINT,0,1.265,.858,.11,.034,.012)
    elif kind == 'van':
        # 三排脚垫、扶手箱双杯架、手套箱、遮阳板与顶棚出风口。
        b.box(TRIM,0,.67,1.12,.22,.16,.36)
        b.box('5f6a75',0,.758,1.12,.20,.028,.30)
        b.beam(BLACK,(.07,.76,1.22),(.07,.88,1.12),.022)
        b.box(TRIM,-.44,.94,1.84,.46,.15,.038)
        b.box(CHROME,-.44,.98,1.814,.11,.02,.016)
        for s in SIDES:
            b.lathe((s*.052,.76,1.32),'y',1,8,(0,.034),(BLACK,.01,.034),(HOLE,.013,.024))
            b.box(BLACK,s*.44,1.94,1.50,.38,.020,.14,-18)
            for z in (1.56,.42,-.74):
                b.box(BLACK,s*.44,.474,z,.40,.014,.38)
            for z in (-.32,-1.44):
                b.box(TRIM,s*.78,.94,z,.09,.06,.34)
                b.lathe((s*.78,.972,z+.06),'y',1,8,(0,.028),(HOLE,.008,.022))
            for z in (-.62,.42):
                b.box(BLACK,s*.46,1.976,z,.14,.024,.09)
    elif kind == 'bus':
        # 驾驶区侧后钢管防护栏（远离前门通道不挡 seat0）、前挡内侧电子报站屏、投币灯。
        b.beam(STEEL,(.30,1.08,3.26),(.30,2.06,3.26),.034)
        b.beam(STEEL,(.94,1.08,3.26),(.94,2.06,3.26),.034)
        b.beam(STEEL,(.30,1.76,3.26),(.94,1.76,3.26),.030)
        b.beam(STEEL,(.30,2.06,3.26),(.94,2.06,3.26),.030)
        b.box(BLACK,.62,1.086,3.96,.44,.014,.42)
        b.box(BLACK,0,2.60,4.52,.98,.15,.064)
        b.box('ffbf42',0,2.60,4.482,.84,.076,.014)
        b.box(MINT,-.344,1.815,4.19,.042,.018,.012)
        b.box(AMBER,-.275,1.815,4.19,.028,.018,.012)
    elif kind == 'helicopter':
        # 急救医药箱、绿色氧气瓶、防滑地垫与舱顶航电拨钮条（颜色独有供 gunship 替换涂装）。
        b.box('c82e2e',.35,.94,-.71,.34,.22,.16)
        b.box('eef4f7',.35,.94,-.624,.18,.055,.014)
        b.box('eef4f7',.35,.94,-.623,.055,.15,.014)
        b.lathe((-.38,.90,-.70),'y',1,10,(-.26,0),('1a8b56',-.24,.072),('1a8b56',.16,.072),(ALLOY,.24,.034),(CHROME,.28,.024))
        for s in SIDES:
            b.box(BLACK,s*.46,.566,1.28,.40,.014,.38)
            b.box(BLACK,s*.46,.566,.06,.40,.014,.34)
            for k in range(4):
                b.box('3ec9a7' if k%2==0 else AMBER,s*.09,1.702,.32+k*.082,.024,.014,.024)


def dayun(m):
    b = m.body
    red, dark, highlight = 'd82e29', '9b2023', 'f34b32'
    axles(m,1.03,.54,(2.55,-1.4,-2.62),.344,'truck')
    # 双纵梁、传动轴、叠片悬架与收在车斗下的举升缸。
    b.box(STEEL,0,.574,.113,.1,.1,5.516)
    for z in (-3.37,-2.01,-.78,.59,1.73,3.33):
        b.box(TRIM,0,.896,z,1.42,.187,.125)
    for s in SIDES:
        b.box(BLACK,s*.544,.821,.047,.19,.304,7.348)
        b.box(STEEL,s*.552,1.11,-1.213,.175,.224,4.814)
        b.beam('a44b32',(s*.341,.773,-.649),(s*.341,1.162,.733),.144)
        b.beam(ALLOY,(s*.341,1.134,.633),(s*.341,1.298,1.054),.086)
        for z in (2.55,-1.4,-2.62):
            for j in range(3):
                b.box(STEEL,s*.679,.578+j*.043,z,.079,.034,1.05-j*.19)
            b.beam(TRIM,(s*.677,.61,z-.432),(s*.574,.964,z-.261),.088)
        # 防溅板、侧防撞杆和罐体卡箍。
        b.box(BLACK,s*.981,1.151,-2.01,.496,.072,2.317)
        for z in (-3.225,-.798):
            b.box(RUBBER,s*.96,.645,z,.55,.94,.054)
            b.box(ALLOY,s*.96,.234,z-.03,.492,.037,.016)
        b.box(ALLOY,s*.883,.762,.187,.401,.512,1.594)
        for z in (-.391,.702):
            b.box(TRIM,s*.885,.764,z,.431,.54,.084)
        b.box(BLACK,s*.944,1.041,.471,.097,.046,.15)
        for y in (.457,.697):
            b.box(STEEL,s*1.141,y,.364,.089,.107,1.985)
            b.box(CHROME,s*1.189,y,.364,.014,.029,1.941)
        for z in (-.514,1.207):
            b.box(TRIM,s*1.137,.779,z,.08,.714,.088)

    # 内表面严格以 x=±1.08、z=-3.65/1.12、y=1.40 为界，所有加强件在外面。
    b.box(dark,0,1.285,-1.265,2.34,.174,4.93)
    b.box('755554',0,1.386,-1.265,2.16,.028,4.77)
    for s in SIDES:
        b.box(red,s*1.125,1.86,-1.265,.09,.98,4.93)
        b.box(highlight,s*1.16,2.346,-1.265,.16,.108,4.93)
        b.box(red,s*1.195,1.427,-1.265,.074,.136,4.93)
        for j in range(9):
            z = -3.64+j*.594
            b.box(dark,s*1.187,1.896,z,.043,.797,.151)
            b.box(highlight,s*1.215,1.896,z,.04,.805,.086)
            b.box(ALLOY,s*1.236,1.549,z,.008,.03,.03)
            if j < 8:
                b.box(WHITE,s*1.233,1.451,z+.296,.008,.034,.434)
                b.box(AMBER,s*1.238,1.451,z+.296,.004,.035,.17)
        b.box(dark,s*1.131,1.166,-3.398,.16,.183,.395)
        b.lathe((s*1.211,1.16,-3.395),'x',s,10,(0,.091),(STEEL,.016,.088),(CHROME,.019,0))
    for z in (-3.69,1.16):
        b.box(red,0,1.886,z,2.16,1.028,.08)
    for u in (-1.053,-.477,.477,1.053):
        b.box(highlight,u,1.869,-3.763,.097,.856,.066)
        b.box(TRIM,u,2.309,-3.763,.122,.153,.084)
        b.box(ALLOY,u,2.362,-3.795,.192,.047,.047)
    for y in (1.442,2.342):
        b.box(dark,0,y,-3.748,2.341,.107,.042)
    for s in SIDES:
        for i in range(3):
            b.box('ffdb68',s*(.612+i*.115),1.674,-3.742,.064,.256,.017,s*24,'z')
    # 尾门中央防滑低梯，自地面上方 0.32 起直达斗沿。
    b.box(TRIM,0,.431,-3.658,2.312,.154,.157)
    for s in SIDES:
        b.box(STEEL,s*.218,1.292,-3.834,.053,2.034,.064)
        for h in (.422,1.404,2.285):
            b.box(STEEL,s*.218,h,-3.785,.053,.074,.148)
        b.box(BLACK,s*.88,.849,-3.64,.545,.27,.181)
        m.part('tail').box(RED,s*.855,.849,-3.748,.218,.166,.042)
        m.turn(s).box(AMBER,s*1.049,.849,-3.748,.123,.166,.042)
        m.part('reverse').box(ICE,s*.681,.849,-3.748,.091,.166,.042)
    for j in range(7):
        b.box(ALLOY,0,.32+j*.322,-3.838,.43,.049,.124)
        b.box(AMBER,0,.349+j*.322,-3.884,.413,.012,.022)
    b.box(TRIM,.699,1.139,-3.684,.529,.21,.082)
    plate(b,1.14,-3.747,.699)

    # 平头驾驶室：车轮上方地板、驾驶室后围、隔音层、前围和顶盖。
    b.box(TRIM,0,1.091,2.497,1.621,.108,2.467)
    b.box(BLACK,0,.855,2.478,1.442,.431,2.179)
    b.box(red,0,2.027,1.31,2.272,1.73,.12)
    b.box(TRIM,0,2.049,1.388,2.044,1.641,.052)
    b.box(red,0,1.581,3.553,2.28,.831,.416)
    b.box(TRIM,0,1.443,3.206,1.993,.606,.361)
    b.loft(red,(1.25,1.101,2.875,3.013,.091,.047),(1.48,1.148,2.87,3.15,.117,.086),
           (3.19,1.148,2.87,3.15,.117,.086),(3.638,1.114,2.87,3.039,.098,.058))
    b.box(TRIM,0,2.856,2.494,2.076,.042,2.127)
    b.box(BLACK,0,2.894,3.651,2.278,.083,.198,-7)
    wind(m,(1.105,1.987,3.758),(1.067,2.88,3.579),3)
    for j,s in enumerate(SIDES):
        arch(b,s,1.203,.804,2.55,.54,1.155,red,BLACK)
        b.box(BLACK,s*.961,1.16,2.514,.39,.04,2.466)
        b.box(red,s*1.078,2.029,1.49,.119,1.713,.246)
        b.box(red,s*.961,.873,1.628,.372,.551,.641)
        b.box(BLACK,s*.959,.527,1.926,.422,.633,.061)
        b.box(dark,s*1.142,2.411,1.483,.016,.71,.174)
        for k in range(6):
            b.box(red,s*1.161,2.128+.112*k,1.482,.028,.051,.186)
        b.beam(red,(s*1.118,1.987,3.738),(s*1.076,2.887,3.565),.068)
        window(b,s,(1.106,2.007,3.36,3.729),(1.068,2.866,3.24,3.559),GLASS,red,.049)
        p = door(m,j,1.105,3.34,1.62,1.185,1.995,2.89,1.068,red,rake=.12,mirror=1.24,frame=dark)
        p.box(dark,s*1.152,1.334,2.48,.014,.054,1.706)
        p.box('ffd884',s*1.154,1.404,2.48,.012,.034,1.706)
        p.box(BLACK,s*1.193,2.34,3.137,.088,.145,.101)
        p.box('86a6be',s*1.193,2.337,3.08,.072,.122,.017)
        b.box(BLACK,s*.977,.754,3.424,.374,.811,.514)
        for h in (.399,.698,.996):
            b.box(ALLOY,s*1.13,h,3.416,.189,.063,.428)
            for k in range(4):
                b.box(TRIM,s*1.143,h+.035,3.273+.094*k,.136,.011,.03)
        for k in range(3):
            b.box('ffbb44',s*(.687+.141*k),2.966,3.658,.083,.049,.051)

    # 三层进气格栅、下护板与左右双透镜灯组。
    b.loft(red,(3.592,1.172,.385,1.218,.12,.091),(3.803,1.191,.374,1.214,.086,.093),
           (3.859,1.096,.423,1.195,.083,.093))
    b.box(BLACK,0,.409,3.792,2.205,.117,.216)
    b.box(HOLE,0,.751,3.863,1.318,.38,.039)
    b.box(HOLE,0,1.399,3.791,1.65,.562,.084)
    for j in range(5):
        b.box(TRIM,0,.59+j*.076,3.884,1.252,.028,.024)
    for j in range(4):
        y = 1.186+j*.134
        b.box(ALLOY,0,y,3.849,1.111+j*.077,.047,.049)
        for s in SIDES:
            b.beam(CHROME,(s*(.548+j*.038),y,3.847),(s*.845,y+.089,3.794),.048)
    b.box(dark,0,1.79,3.773,1.785,.026,.028)
    b.box(CHROME,0,1.663,3.852,.163,.163,.034,45,'z')
    b.box(red,0,1.663,3.879,.103,.103,.025,45,'z')
    for s in SIDES:
        b.box(BLACK,s*.893,.881,3.846,.419,.386,.067)
        for x in (.795,.972):
            lens(m,s,s*x,.882,3.881,.078)
        m.lamp(s).box(ICE,s*.868,.592,3.875,.224,.069,.029)
        m.turn(s).box(AMBER,s*.899,1.017,3.881,.347,.052,.026)
        m.turn(s).box(AMBER,s*1.152,1.394,3.508,.03,.077,.151)
    plate(b,1.017,3.9,w=.466)
    seats(m,.55,1.33,[2.23],1.145,'303541','70504a')
    cockpit(m,.55,1.33,2.23,1.001,1.145,red)
    cabin_extras(m,'dayun')


def kart(m):
    b = m.body
    red, gold = 'ed2327','ffcc18'
    axles(m,.56,.24,(.73,-.73),.24,'kart')
    # 外露管架、方向横拉杆、前叉与铝制底板。
    b.loft(TRIM,(-.872,.32,.118,.179,.05,.021),(-.455,.445,.105,.168,.044,.024),
           (.39,.354,.104,.165,.05,.021),(.825,.233,.126,.188,.057,.022))
    for s in SIDES:
        b.beam(red,(s*.338,.191,-.878),(s*.367,.166,.411),.048)
        b.beam(red,(s*.367,.166,.411),(s*.247,.185,.906),.048)
        b.beam(ALLOY,(s*.085,.222,.437),(s*.461,.256,.69),.025)
        b.beam(STEEL,(s*.153,.165,.845),(s*.451,.228,.737),.036)
        b.beam(red,(s*.243,.325,.434),(s*.416,.291,.722),.036)
        b.box(TRIM,s*.416,.251,.73,.042,.15,.081)
        b.beam(CHROME,(s*.13,.141,.411),(s*.13,.331,.476),.022)
        b.box(BLACK,s*.13,.304,.435,.101,.121,.053,17)
        # 侧箱的黄黑棋盘格及斜切进气口。
        b.box(red,s*.491,.251,-.004,.28,.195,.795)
        b.box(gold,s*.491,.361,-.009,.277,.049,.729)
        b.box(BLACK,s*.492,.259,.396,.213,.132,.026)
        for i in range(4):
            b.box(STEEL,s*(.412+i*.053),.262,.416,.017,.102,.016)
        for i in range(7):
            for j in range(2):
                c = WHITE if (i+j)%2 else HOLE
                x,y,z = s*.634,.218+j*.058,-.342+i*.058
                b.face(c,(x,y,z),(x,y,z+.058),(x,y+.058,z+.058),(x,y+.058,z),normal=(s,0,0))
        for i in range(3):
            b.box(gold,s*.636,.267,.118+i*.073,.009,.145,.032,-23)

    # 赛车桶椅的肩部侧翼和六点带穿孔。
    p = m.part('seat0',(0,.32,-.23))
    p.box(BLACK,0,.223,-.258,.493,.131,.461)
    p.box(TRIM,0,.298,-.23,.454,.044,.427)
    p.box(BLACK,0,.587,-.475,.495,.642,.104,-17)
    p.box(TRIM,0,.588,-.425,.341,.585,.051,-17)
    p.box(red,0,.918,-.584,.306,.124,.114)
    for s in SIDES:
        p.box(red,s*.234,.574,-.411,.073,.575,.142,-17)
        p.box(BLACK,s*.245,.353,-.222,.084,.171,.378,-11)
        p.box(gold,s*.119,.806,-.458,.097,.048,.045,-17)
        p.box(HOLE,s*.119,.806,-.433,.076,.029,.015,-17)
        p.beam('d32923',(s*.119,.783,-.441),(s*.172,.36,-.276),.021,.055)
    # 后置单缸发动机、散热片、火花塞、链传动、排气消声筒。
    b.box(STEEL,-.296,.351,-.713,.264,.229,.277)
    for i in range(6):
        b.box(ALLOY,-.299,.477+i*.03,-.737,.219,.017,.209)
    b.box(BLACK,-.3,.549,-.738,.187,.176,.183)
    b.box(red,-.3,.663,-.737,.208,.042,.202)
    b.box(CHROME,-.292,.693,-.739,.027,.078,.027)
    b.beam(BLACK,(-.292,.724,-.737),(-.18,.553,-.727),.015)
    b.lathe((-.41,.38,-.714),'x',-1,12,(0,.103),(TRIM,.022,.094),(STEEL,.025,0))
    b.lathe((.28,.24,-.73),'x',1,16,(0,.117),('cd9634',.035,.117),(ALLOY,.039,0))
    for h in (.146,.34):
        b.beam(TRIM,(.299,h,-.73),(.301,.42+(h-.24)*.61,-.487),.022)
    b.beam('97724d',(-.284,.536,-.779),(-.148,.467,-.938),.062)
    b.lathe((0,.47,-.926),'x',1,12,(-.173,0),(STEEL,-.173,.051),(ALLOY,-.093,.085),
            (STEEL,.24,.085),(CHROME,.303,.039),(TRIM,.399,.039),(HOLE,.4,0))
    b.box(BLACK,0,.232,-1.018,1.101,.16,.083)
    b.box(red,0,.264,-1.045,1.062,.096,.044)
    for s in SIDES:
        b.beam(STEEL,(s*.286,.159,-.766),(s*.387,.226,-1.011),.041)
        m.part('tail').box(RED,s*.329,.331,-1.053,.192,.054,.034)
        m.part('reverse').box(ICE,s*.179,.33,-1.052,.057,.049,.033)
        m.turn(s).box(AMBER,s*.478,.331,-1.052,.069,.053,.033)

    # 前翼和渐收鼻锥，号码 7 用实体条带而不是新贴图。
    b.loft(red,(.855,.324,.123,.289,.054,.036),(.971,.382,.098,.313,.062,.057),
           (1.008,.493,.105,.288,.058,.049),
           (1.063,.463,.114,.265,.056,.042))
    b.box(gold,0,.121,1.047,.933,.044,.066)
    b.loft(red,(.324,.222,.394,.841,.062,.076),(.483,.176,.294,.716,.036,.068),
           (.77,.129,.195,.483,.031,.049),(.998,.181,.169,.27,.023,.033))
    for s in SIDES:
        b.beam(gold,(s*.101,.821,.357),(s*.081,.489,.769),.031)
        b.beam(gold,(s*.081,.489,.769),(s*.102,.268,1.009),.03)
        b.box(BLACK,s*.46,.193,1.027,.12,.145,.072)
        m.lamp(s).box(ICE,s*.344,.213,1.068,.121,.037,.018)
        m.turn(s).box(AMBER,s*.456,.224,1.069,.068,.032,.015)
    b.beam(WHITE,(-.065,.692,.532),(.059,.692,.532),.031)
    b.beam(WHITE,(.053,.692,.532),(-.034,.538,.712),.029)
    b.beam(STEEL,(0,.211,.572),(0,.72,.157),.039)
    b.box(TRIM,0,.719,.248,.074,.068,.172)
    b.box(BLACK,0,.777,.351,.458,.159,.054)
    b.decal(0,.78,.32,.171,.079,-1,5)
    for i in range(2):
        gauge(m,i,(2*i-1)*.151,.779,.322,.055)
    steering(m,0,.72,.15,.124,gold)
    wind(m,(.195,.854,.359),(.155,.944,.304),0,TRIM,SMOKE)
    plate(b,.229,-1.08,w=.25)


def jeep(m):
    b = m.body
    moss, dark, sage = '677549','404b36','97a574'
    axles(m,.88,.43,(1.38,-1.38),.256,'trail')
    # 非承载底架、前后整体桥、攀岩踏杠和外扩翼子板。
    b.box(BLACK,0,.437,.035,1.366,.162,3.753)
    b.box(TRIM,0,.495,0,1.712,.086,1.789)
    b.box(TRIM,0,.327,0,.112,.112,2.786)
    for s in SIDES:
        b.box(TRIM,s*.548,.352,.049,.119,.17,3.985)
        b.box(moss,s*.838,.481,0,.136,.087,1.806)
        b.box(BLACK,s*.902,.389,0,.186,.097,1.741)
        for z in (-.578,.387):
            b.box(STEEL,s*.906,.438,z,.152,.021,.456)
        for z in (-1.38,1.38):
            arch(b,s,1.01,.673,z,.43,.952,dark,BLACK)
            b.box(BLACK,s*.863,.959,z,.274,.052,1.025)
            b.beam(TRIM,(s*.612,.394,z),(s*.587,.745,z+.197),.088)
            b.box(BLACK,s*.846,.391,z-.483,.313,.281,.045)
        b.box(moss,s*.834,.965,-.039,.118,.886,.046)
        b.beam(BLACK,(s*.855,1.193,-.039),(s*.812,1.856,-.039),.051)
        b.beam(moss,(s*.867,1.197,.933),(s*.816,1.853,.71),.073)
        b.box(moss,s*.834,1.087,-1.388,.143,.254,.982)
        b.beam(BLACK,(s*.832,1.178,-.921),(s*.803,1.86,-.924),.072)
        b.box(BLACK,s*.805,1.531,-1.811,.137,.681,.141)
        window(b,s,(.854,1.219,-1.765,-.944),(.818,1.833,-1.765,-.951))
        # 防滚架和侧后窗之间保留乘员空间。
        b.beam(TRIM,(s*.627,.546,-1.624),(s*.695,1.793,-1.264),.067)
        b.beam(TRIM,(s*.699,1.783,-1.33),(s*.699,1.783,.636),.057)
    for j,s in enumerate(SIDES):
        for row, (f,r) in enumerate(((.887,-.012),(-.067,-.886))):
            p = door(m,j+2*row,.862,f,r,.536,1.206,1.844,.818,moss,
                     rake=0 if row else .21,mirror=0 if row else 1.01,frame=dark,inset='4b513d')
            for y in (.659,1.074):
                p.box(dark,s*.914,y,f-.078,.026,.065,.141)
                p.box(BLACK,s*.927,y,f-.022,.045,.092,.039)
                p.box(ALLOY,s*.931,y,f-.121,.011,.022,.022)
            p.box(dark,s*.908,.594,(f+r)/2,.016,.024,f-r-.046)
            p.box(sage,s*.908,.955,f-.253,.013,.027,.209)
            # 行军识别斜杠。
            for k in range(3):
                p.box(sage,s*.91,.859,f-.187-k*.071,.016,.124,.036,21)

    # 平直硬顶、压筋、前后挡风和可见的仪表台上缘。
    b.loft(BLACK,(-1.918,.829,1.822,1.912,.054,.029),(-1.773,.869,1.821,1.932,.052,.029),
           (.599,.863,1.821,1.932,.061,.041),(.759,.838,1.822,1.89,.048,.022))
    for i in range(-2,3):
        b.box(TRIM,i*.29,1.941,-.602,.073,.038,2.259)
    wind(m,(.836,1.208,.944),(.805,1.844,.713))
    wind(m,(.773,1.213,-1.902),(.769,1.833,-1.869),1,BLACK,SMOKE)
    b.box(BLACK,0,1.772,.681,.262,.082,.046)
    b.box(ALLOY,0,1.772,.652,.221,.058,.014)
    b.box(moss,0,.862,-1.866,1.784,.71,.1)
    b.box(TRIM,0,.737,-1.45,1.362,.447,.794)
    b.box(dark,0,.777,1.499,1.35,.611,1.058)
    b.loft(moss,(.898,.884,.943,1.213,.08,.048),(1.223,.813,.943,1.187,.087,.063),
           (2.041,.78,.924,1.14,.052,.042),(2.088,.733,.912,1.104,.049,.038))
    b.box(BLACK,0,1.19,1.352,.573,.046,.224,3)
    for i in range(8):
        b.box(STEEL,(i-3.5)*.063,1.203,1.365,.019,.028,.172,3)
    b.box(moss,0,.824,2.027,1.609,.541,.15)
    for i in range(-3,4):
        b.box(dark,i*.118,.846,2.099,.088,.421,.033)
        b.box(HOLE,i*.118,.846,2.116,.063,.375,.015)
        for y in (.736,.851,.966):
            b.box(TRIM,i*.118,y,2.127,.065,.013,.014)
    # 护板、拖钩、带导绳孔的绞盘和前后组合灯。
    b.loft(TRIM,(1.916,.952,.35,.617,.087,.054),(2.109,.954,.34,.628,.081,.066),
           (2.196,.769,.383,.599,.062,.048))
    b.box(BLACK,0,.602,2.113,.506,.134,.133)
    b.box(ALLOY,0,.616,2.189,.345,.073,.026)
    b.box(HOLE,0,.616,2.206,.267,.027,.018)
    b.box(BLACK,0,.464,-1.955,1.883,.237,.178)
    b.box(TRIM,0,.353,-2.015,.176,.095,.22)
    for s in SIDES:
        b.box(BLACK,s*.754,1.038,1.829,.081,.156,.071)
        b.box(STEEL,s*.791,1.034,1.829,.029,.098,.043)
        b.box('b94225',s*.485,.529,2.164,.071,.116,.152)
        b.box(BLACK,s*.742,.49,2.157,.189,.166,.083)
        lens(m,s,s*.605,.92,2.126,.133)
        m.lamp(s).box(ICE,s*.738,.492,2.203,.128,.052,.023)
        m.turn(s).box(AMBER,s*.616,.717,2.127,.15,.062,.031)
        b.box(BLACK,s*.784,.943,-1.936,.206,.284,.111)
        m.part('tail').box(RED,s*.784,.973,-1.998,.174,.107,.029)
        m.turn(s).box(AMBER,s*.784,1.05,-1.996,.174,.039,.033)
        m.part('reverse').box(ICE,s*.784,.869,-1.997,.174,.056,.031)
    # 后门备胎为车身固定件，不随驱动轴滚动。
    b.box(dark,0,1.122,-1.952,.438,.407,.149)
    wheel(b,(0,1.136,-2.104),-1,.398,.272,'trail','z')
    b.box(BLACK,0,1.546,-1.966,.29,.079,.088)
    m.part('tail').box(RED,0,1.548,-2.014,.247,.043,.017)
    b.box(dark,-.541,.945,-1.977,.184,.495,.173)
    b.box(BLACK,-.55,1.202,-1.977,.094,.061,.068)
    for s in SIDES:
        b.beam(moss,(-.541+s*.069,.776,-2.072),(-.541-s*.069,1.112,-2.072),.023)
    plate(b,.456,2.229)
    plate(b,.671,-1.961,.58,.354)
    seats(m,.45,.82,[.35,-.65],.538,'343c33','6d7053')
    cockpit(m,.45,.82,.35,.741,.538,sage)
    cabin_extras(m,'jeep')


def van(m):
    b = m.body
    silver, deep, bright = 'bbc7cf','7a8996','e3ecf3'
    axles(m,.83,.36,(1.64,-1.64),.188,'city')
    # 长轴底板，前后轮拱上方另有隆起的内衬。
    b.box(BLACK,0,.328,0,1.443,.203,4.965)
    b.box(TRIM,0,.414,0,1.718,.094,2.434)
    b.box(TRIM,0,.443,-1.84,1.441,.081,1.249)
    b.box(TRIM,0,.44,1.665,1.441,.105,.92)
    for j,s in enumerate(SIDES):
        for z in (1.64,-1.64):
            arch(b,s,.944,.723,z,.36,.791,silver,deep)
            b.box(TRIM,s*.727,.585,z,.016,.43,.838)
        b.box(deep,s*.847,.329,0,.133,.158,2.432)
        b.box(BLACK,s*.921,.354,0,.035,.055,2.41)
        b.box(silver,s*.856,.819,.644,.094,.82,.048)
        b.beam(BLACK,(s*.855,1.201,.644),(s*.8,2.051,.644),.054)
        b.box(silver,s*.851,.812,-.965,.131,.82,.509)
        b.box(silver,s*.846,1.016,-1.669,.132,.418,.937)
        b.box(silver,s*.846,.793,-2.266,.132,.847,.413)
        b.box(silver,s*.843,1.014,1.972,.125,.425,.212)
        b.box(deep,s*.837,1.599,-.769,.122,.808,.095)
        b.beam(BLACK,(s*.85,1.174,-2.355),(s*.777,2.049,-2.32),.116)
        window(b,s,(.862,1.235,-2.321,-.791),(.799,2.023,-2.293,-.788),SMOKE)
        b.beam(BLACK,(s*.856,1.241,-1.736),(s*.802,2.03,-1.739),.046)
        b.box(BLACK,s*.897,1.215,-1.557,.041,.064,1.644)
        b.box(deep,s*.916,1.02,-1.572,.016,.036,1.654)
        b.box(bright,s*.918,.877,-1.559,.014,.018,1.626)
        b.box(TRIM,s*.93,.58,-.942,.028,.078,.435)
        b.box(TRIM,s*.924,.58,-2.27,.022,.075,.361)
        window(b,s,(.858,1.232,1.893,2.181),(.793,2.024,1.525,1.597),GLASS)
        b.beam(silver,(s*.859,1.198,2.207),(s*.782,2.042,1.625),.068)
        front = door(m,j,.859,1.868,.673,.816,1.22,2.039,.797,silver,rake=.366,
                     mirror=.97,inset='494e55',extension=(.413,1.216))
        rear = door(m,2+j,.859,.615,-.706,.414,1.22,2.039,.797,silver,inset='494e55')
        for p,z,length in ((front,1.27,1.183),(rear,-.046,1.314)):
            p.box(bright,s*.906,.877,z,.013,.019,length)
            p.box(deep,s*.905,1.162,z,.015,.016,length)
        front.box(TRIM,s*.907,.58,.946,.03,.078,.533)
        rear.box(TRIM,s*.907,.58,-.046,.03,.078,1.301)
        rear.beam(BLACK,(s*.855,1.23,-.413),(s*.796,2.026,-.413),.032)

    # 略拱顶板、行李轨、尾翼与高位制动灯。
    b.loft(silver,(-2.502,.779,2.008,2.112,.075,.039),(-2.139,.853,2.003,2.173,.089,.066),
           (1.167,.85,2.007,2.174,.089,.062),(1.625,.802,2.009,2.103,.057,.034))
    b.box('9b9da0',0,2.006,-.391,1.532,.044,3.826)
    for s in SIDES:
        b.box(deep,s*.612,2.183,-.52,.059,.054,3.329)
        for z in (-2.127,1.088):
            b.box(BLACK,s*.612,2.158,z,.082,.085,.167)
        b.box(TRIM,s*.658,1.963,-.432,.051,.045,2.485)
    for z in (-1.133,.187):
        b.box(ICE,0,1.979,z,.219,.026,.123)
    b.box(BLACK,0,1.909,1.629,.285,.081,.064)
    b.box(ALLOY,0,1.909,1.594,.248,.059,.021)
    b.box(TRIM,0,1.958,1.629,.039,.092,.029)
    wind(m,(.856,1.213,2.205),(.785,2.022,1.619))
    wind(m,(.754,1.234,-2.503),(.744,2.038,-2.421),1,BLACK,SMOKE)
    b.box(silver,0,.837,-2.459,1.754,.814,.095)
    b.box(deep,0,1.126,-2.518,1.344,.058,.032)
    b.box(CHROME,0,1.103,-2.538,1.316,.024,.019)
    b.box(BLACK,0,1.06,-2.521,.26,.065,.055)
    b.box(BLACK,0,2.04,-2.466,1.49,.049,.112)
    m.part('tail').box(RED,0,2.035,-2.528,.562,.035,.019)
    b.loft(deep,(-2.59,.823,.308,.511,.079,.042),(-2.483,.927,.278,.544,.087,.065),
           (-2.303,.919,.271,.502,.067,.055))
    b.box(BLACK,0,.35,-2.563,1.645,.089,.05)
    for s in SIDES:
        b.beam(silver,(s*.825,1.19,-2.446),(s*.773,2.037,-2.377),.139)
        b.box(BLACK,s*.776,1.061,-2.517,.177,.768,.054)
        m.part('tail').box(RED,s*.776,1.241,-2.551,.136,.341,.028)
        m.part('tail').box('d92439',s*.776,.779,-2.552,.131,.14,.032)
        m.turn(s).box(AMBER,s*.776,.997,-2.552,.134,.103,.033)
        m.part('reverse').box(ICE,s*.776,.9,-2.551,.131,.062,.032)
    plate(b,.876,-2.542)

    # 斜短前盖，贯穿镀铬条衔接阶梯式日行灯。
    b.loft(silver,(2.053,.892,.448,1.229,.065,.055),(2.219,.918,.391,1.218,.08,.081),
           (2.476,.891,.364,1.068,.063,.079),(2.536,.82,.397,1.021,.071,.046))
    b.box(BLACK,0,.639,2.053,1.3,.426,.276)
    b.loft(deep,(2.089,.907,.261,.447,.083,.048),(2.46,.935,.256,.492,.098,.056),
           (2.59,.807,.311,.439,.073,.049))
    b.box(HOLE,0,.493,2.549,.943,.186,.041)
    b.box(HOLE,0,.873,2.545,.928,.228,.035)
    for j in range(3):
        b.box(ALLOY,0,.807+j*.071,2.566,.824+j*.036,.022,.023)
        b.box(TRIM,0,.45+j*.042,2.573,.849,.017,.015)
    b.box(CHROME,0,.891,2.576,.112,.093,.022,45,'z')
    for s in SIDES:
        b.box(BLACK,s*.639,.898,2.531,.386,.164,.067,s*8,'z')
        lens(m,s,s*.564,.889,2.57,.065)
        m.lamp(s).box(ICE,s*.64,.963,2.573,.352,.024,.021,s*8,'z')
        m.lamp(s).box(ICE,s*.702,.886,2.572,.119,.039,.019,s*8,'z')
        m.turn(s).box(AMBER,s*.795,.915,2.569,.046,.098,.019)
        b.box(BLACK,s*.679,.506,2.528,.236,.124,.058)
        m.lamp(s).box(ICE,s*.678,.51,2.56,.147,.035,.022)
    plate(b,.669,2.581)
    seats(m,.44,.78,[1.28,.12,-1.04],.461,'424d59','7a838b')
    cockpit(m,.44,.78,1.28,.741,.461,bright)
    cabin_extras(m,'van')


def route_sign(b, text, center, axis, s, pitch):
    # 独立的点阵站牌，不把普通行车屏贴图误用作线路号。
    glyphs = {
        'S': (15,16,16,14,1,1,30), 'R': (30,17,17,30,20,18,17),
        'E': (31,16,16,30,16,16,31), ' ': (0,)*7,
        '0': (14,17,19,21,25,17,14), '7': (31,1,2,4,8,8,8)
    }
    x,y,z = center
    width, height = (len(text)*6+2)*pitch, 9*pitch
    if axis == 'z':
        b.box(HOLE,x,y,z-s*.018,width,height,.032)
    else:
        b.box(HOLE,x-s*.018,y,z,.032,height,width)

    def pt(u, v):
        dy = y + v*pitch
        return (x+s*u*pitch,dy,z) if axis == 'z' else (x,dy,z-s*u*pitch)

    for i, ch in enumerate(text):
        for row, bits in enumerate(glyphs[ch]):
            for col in range(5):
                if bits & (16 >> col):
                    u, v = i*6+col+1-3*len(text), 3-row
                    b.face('ffbf42',pt(u-.41,v-.41),pt(u+.41,v-.41),pt(u+.41,v+.41),pt(u-.41,v+.41))


def bus(m):
    b = m.body
    cream, teal, aqua = 'f3edda','087579','31b4ac'
    axles(m,1.06,.5,(3.09,-3.09),.304,'bus')
    # 地台分区：门内是下沉踏步，轮井之间为通道，后置动力舱留检修口。
    b.box(TRIM,0,.843,0,1.808,.461,9.26)
    b.box(BLACK,0,.542,-3.985,1.719,.302,1.352)
    b.box('374651',0,1.073,.05,.603,.014,8.95)
    for j,s in enumerate(SIDES):
        for z in (3.09,-3.09):
            arch(b,s,1.244,.895,z,.5,1.084,teal,BLACK)
        b.box(BLACK,s*.638,.543,0,.164,.208,9.06)
        for r,f in ((-4.653,-.427),(.783,3.651),(4.544,4.676)):
            mid = (r+f)/2
            b.box(cream,s*1.147,1.291,mid,.14,.398,f-r)
            b.box(TRIM,s*1.005,1.061,mid,.223,.036,f-r)
            b.box(aqua,s*1.219,1.133,mid,.016,.089,f-r)
            b.box(teal,s*1.22,1.22,mid,.016,.036,f-r)
            b.box(BLACK,s*1.186,1.477,mid,.084,.088,f-r)
            b.box(STEEL,s*1.094,1.389,mid,.036,.049,f-r)
        for r,f in ((-4.655,-3.652),(-2.528,-.427),(.783,2.528),(4.544,4.676)):
            mid = (r+f)/2
            b.box(teal,s*1.116,.699,mid,.202,.786,f-r)
            b.box(BLACK,s*1.196,.34,mid,.064,.098,f-r)
            b.box(ALLOY,s*1.223,.403,mid,.016,.019,f-r-.028)
            b.box(BLACK,s*1.224,.895,mid,.019,.038,min(.208,(f-r)*.7))
            if f-r > 1.5:
                b.box('095d64',s*1.219,.704,mid,.014,.617,.035)
                b.box(AMBER,s*1.231,.459,r+.113,.011,.053,.128)
        # 后机舱百叶、侧窗竖框及上部推拉窗。
        for i in range(8):
            b.box(TRIM,s*1.227,.509+i*.071,-4.145,.026,.03,.717)
        for r,f in ((-4.551,-.449),(.806,3.627)):
            count = 3 if r < 0 else 2
            d = (f-r)/count
            for i in range(count):
                z = r+i*d
                window(b,s,(1.191,1.505,z+.012,z+d-.012),(1.179,2.684,z+.012,z+d-.012),
                       '54849872',BLACK,.052)
                b.box(BLACK,s*1.189,2.374,z+d/2,.037,.035,d-.028)
                b.box(BLACK,s*1.191,2.523,z+d/2,.032,.295,.03)
        route_sign(b,'07',(s*1.232,2.499,2.909),'x',s,.03)
        b.box(cream,s*1.154,2.84,-.014,.136,.314,9.301)
        b.box(teal,s*1.224,2.898,-.018,.018,.079,9.248)
        b.box(BLACK,s*1.207,2.677,-.015,.061,.056,9.29)
        for z in (-4.475,-.811,1.201,4.394):
            b.box(AMBER,s*1.235,2.803,z,.025,.059,.143)

        # 前门和中门均为独立前缘铰链；门扇从窗框到底部橡胶条一起运动。
        for row,(front,rear) in enumerate(((4.52,3.67),(.755,-.397))):
            mid, d = (front+rear)/2, front-rear
            p = m.part('door'+str(2*row+j),(s*1.193,1.506,front))
            for z in (front-.037,rear+.037):
                p.box(BLACK,s*1.193,1.506,z,.089,2.332,.074)
            for y, height, color in ((.412,.144,teal),(1.439,.158,cream),(2.613,.118,BLACK)):
                p.box(color,s*1.193,y,mid,.083,height,d-.147)
            p.box(AMBER,s*1.237,1.465,mid,.009,.047,d-.161)
            p.box(BLACK,s*1.211,.367,mid,.062,.049,d-.142)
            for y,h in ((.483,1.36),(1.517,2.554)):
                window(p,s,(1.191,y,rear+.081,front-.081),(1.191,h,rear+.081,front-.081),GLASS)
            p.box(BLACK,s*1.241,1.308,rear+.079,.044,.302,.075)
            p.box(ALLOY,s*1.257,1.306,rear+.079,.018,.204,.038)
            p.box(AMBER,s*1.134,1.307,mid,.036,.036,d-.073)
            for x,h in ((1.138,.297),(1.033,.576),(.929,.831)):
                b.box(TRIM,s*x,h,mid,.193,.072,d+.038)
                b.box('ffd448',s*(x+.094),h+.016,mid,.026,.041,d+.028)
            b.box(BLACK,s*1.169,1.493,front+.019,.089,2.359,.037)
            b.box(BLACK,s*1.169,1.493,rear-.019,.089,2.359,.037)
            b.box('ffbf39',s*1.005,1.853,rear-.062,.041,1.599,.041)
            b.box(RED,s*1.009,1.605,rear-.061,.066,.105,.074)
        b.beam(cream,(s*1.181,1.434,4.637),(s*1.17,2.706,4.596),.136)
        b.box(cream,s*1.171,2.065,-4.611,.129,1.306,.159)
        b.box(BLACK,s*1.192,2.041,4.568,.092,1.221,.089)
        b.beam(TRIM,(s*1.16,2.597,4.579),(s*1.228,2.373,4.68),.056)
        b.box(BLACK,s*1.226,2.231,4.659,.088,.373,.163)
        b.box('9ab7c6',s*1.226,2.234,4.572,.071,.312,.024)
        b.box(BLACK,s*1.226,2.15,4.553,.073,.018,.014)

    # 前后遮罩、车头点阵线路牌、前窗双长雨刷、后窗下置散热器。
    b.loft(teal,(4.554,1.209,.301,1.14,.076,.097),(4.718,1.197,.301,1.139,.092,.086),
           (4.777,1.083,.351,1.086,.081,.082))
    b.box(cream,0,1.282,4.648,2.342,.437,.181)
    b.box(aqua,0,1.124,4.742,2.303,.091,.025)
    b.box(BLACK,0,1.501,4.692,2.341,.091,.091)
    b.box(TRIM,0,.363,4.71,2.331,.117,.18)
    b.box(HOLE,0,.559,4.771,1.245,.176,.028)
    for j in range(3):
        b.box(STEEL,0,.51+.049*j,4.789,1.18,.019,.018)
    b.box(CHROME,0,.975,4.778,1.611,.028,.027)
    b.box(cream,0,2.836,4.603,2.328,.371,.202)
    b.box(BLACK,0,2.83,4.71,2.147,.341,.052)
    route_sign(b,'SRE 07',(0,2.832,4.742),'z',1,.036)
    wind(m,(1.149,1.521,4.715),(1.133,2.671,4.647))
    b.box(cream,0,1.279,-4.646,2.334,.43,.201)
    b.box(BLACK,0,1.504,-4.654,2.321,.101,.164)
    b.box(cream,0,2.84,-4.617,2.352,.364,.2)
    route_sign(b,'07',(0,2.833,-4.738),'z',-1,.033)
    wind(m,(1.116,1.504,-4.717),(1.11,2.653,-4.694),1,BLACK,SMOKE)
    b.box(teal,0,.692,-4.64,2.38,.809,.224)
    b.box(BLACK,0,.356,-4.723,2.283,.136,.154)
    b.box(TRIM,0,.984,-4.757,1.394,.481,.025)
    for j in range(8):
        b.box('0f5359',0,.778+.059*j,-4.775,1.294,.025,.019)
    for s in SIDES:
        b.box(HOLE,s*.931,.789,4.747,.432,.452,.043)
        lens(m,s,s*.83,.784,4.781,.083)
        lens(m,s,s*1.014,.784,4.781,.074)
        m.turn(s).box(AMBER,s*.943,.943,4.781,.304,.07,.028)
        m.lamp(s).box(ICE,s*.935,.617,4.78,.303,.037,.029)
        b.box(BLACK,s*.993,1.003,-4.734,.207,.841,.067)
        for h in (.894,1.217):
            m.part('tail').box(RED,s*.993,h,-4.779,.161,.186,.038)
        m.turn(s).box(AMBER,s*.993,1.061,-4.779,.163,.108,.039)
        m.part('reverse').box(ICE,s*.993,.708,-4.779,.161,.119,.039)
        m.part('tail').box(RED,s*.981,2.84,-4.727,.159,.073,.027)
    plate(b,.806,4.8)
    plate(b,.575,-4.789)

    # 围顶空调、双风扇、顶灯和连续吊环。
    b.loft(cream,(-4.737,1.122,2.954,3.027,.071,.025),(-4.478,1.23,2.942,3.099,.097,.062),
           (4.439,1.23,2.942,3.099,.097,.062),(4.723,1.12,2.96,3.027,.072,.024))
    b.box(ALLOY,0,3.128,-1.092,1.513,.094,3.852)
    for z in (-2.144,-.306):
        b.lathe((0,3.176,z),'y',1,20,(0,.577),(TRIM,0,.512),(BLACK,0,0))
        for i in range(6):
            a = i*pi/3
            b.box(STEEL,.229*sin(a),3.178,z+.229*cos(a),.102,.004,.478,degrees(a)+17,'y')
    for s in SIDES:
        b.box(TRIM,s*.974,2.843,.029,.281,.182,8.939)
        b.box(ICE,s*.698,2.935,0,.13,.032,8.317)
        b.box(AMBER,s*.321,2.569,-.553,.037,.037,7.379)
        for i in range(6):
            z = 2.633-i*1.2
            b.box(TRIM,s*.321,2.752,z,.041,.379,.04)
            for t in SIDES:
                b.beam(BLACK,(s*.321,2.56,z),(s*.321,2.397,z+t*.067),.022)
            b.box('ffc443',s*.321,2.388,z,.028,.028,.149)
    b.box(TRIM,-.344,1.451,4.327,.146,.708,.183)
    b.box('f7b137',-.344,1.763,4.235,.139,.182,.048)
    b.box(BLACK,-.344,1.787,4.206,.104,.082,.021)
    seats(m,.62,1.23,[3.68-1.2*i for i in range(7)],1.074,'15444e','21818b','bus')
    cockpit(m,.62,1.23,3.68,.888,1.074,aqua,'bus')
    cabin_extras(m,'bus')


def rotor(m, tail):
    # 桨根夹具、变距连杆和有安装角的变弦长叶片随桨毂整体转动。
    pivot = (.304,1.834,-4.605) if tail else (0,2.58,0)
    p = m.part('tailRotor' if tail else 'rotor',pivot)
    axis, radius, count = ('x',.64,3) if tail else ('y',4.6,4)
    k = .46 if tail else 1
    p.lathe(pivot,axis,1,16,(-.092*k,0),(BLACK,-.092*k,.149*k),(STEEL,-.032*k,.177*k),
            (ALLOY,.053*k,.172*k),(TRIM,.086*k,.135*k),(BLACK,.092*k,0))
    if tail:
        stations = [(.056,.031,0),(.129,.051,0),(.466,.064,0),(.503,.062,0),
                    (.553,.057,-.006),(.593,.055,-.013),(.64,.046,-.025)]
        colors = [STEEL,BLACK,WHITE,'fc3b2f',WHITE,'fc3b2f']
    else:
        stations = [(.107,.056,0),(.349,.068,0),(.526,.117,0),(3.926,.135,0),
                    (4.164,.133,-.008),(4.327,.13,-.026),(4.6,.105,-.095)]
        colors = [ALLOY,TRIM,'242d34','ffc131',BLACK,'ffc131']
    for i in range(count):
        a = tau*i/count + radians(18 if tail else 32)
        def point(r, t, depth):
            # 末端两角按半径截短，旋转包络不超出安全半径。
            if r == radius:
                r = sqrt(radius**2 - t*t)
            return orbit(pivot,axis,depth, r*cos(a)-t*sin(a), r*sin(a)+t*cos(a))

        prev = None
        for j,(r,w,offset) in enumerate(stations):
            corners = [point(r,u*w+offset,k*(d*.018+u*.012))
                       for u,d in ((-1,-1),(1,-1),(1,1),(-1,1))]
            if prev:
                for h in range(4):
                    color = STEEL if h==0 and j==3 else colors[j-1]
                    p.face(color,prev[h-1],prev[h],corners[h],corners[h-1])
            prev = corners
        p.face(colors[-1],*prev)
        if not tail:
            p.beam(TRIM,point(.152,0,.024),point(.421,0,.023),.047,.129)
            p.beam(ALLOY,point(.132,-.082,-.066),point(.374,-.078,.006),.027)
            p.box(CHROME,*point(.291,0,.043),.044,.019,.044)


def helicopter(m):
    b = m.body
    yellow, gold = 'ffbf0d','dd8513'
    # 滑橇、向上弯曲的前段、横梁与外挂防滑踏板。
    for s in SIDES:
        x = s*.877
        b.lathe((x,.053,0),'z',1,12,(-1.543,0),(TRIM,-1.543,.053),(BLACK,1.689,.053),(TRIM,1.689,0))
        b.beam(BLACK,(x,.054,1.669),(x,.135,1.885),.095)
        b.beam(BLACK,(x,.129,1.868),(x,.313,2.047),.088)
        b.beam(BLACK,(x,.052,-1.512),(x,.143,-1.684),.091)
        for z in (-.69,1.273):
            b.beam(TRIM,(x,.067,z),(s*.539,.415,z),.084)
            b.box(STEEL,x,.061,z,.118,.11,.157)
            b.beam(ALLOY,(s*.751,.207,z),(s*.988,.262,z),.041)
        b.box(TRIM,s*.985,.282,.292,.11,.044,2.24)
        for i in range(11):
            b.box(ALLOY,s*.984,.307,-.668+i*.193,.082,.009,.073)
    for z in (-.69,1.273):
        b.box(TRIM,0,.341,z,1.422,.097,.103)

    # 舱底、后舱整流罩与机鼻分开，舱内只留地板，不能用整块实体穿过门洞。
    b.loft(BLACK,(-1.589,.435,.714,1.021,.126,.113),(-.83,.993,.346,.555,.141,.076),
           (1.615,.994,.343,.555,.131,.076),(2.12,.741,.476,.658,.174,.086))
    b.box(TRIM,0,.534,.4,1.917,.047,2.437)
    b.loft(yellow,(-1.6,.427,.739,1.783,.148,.221),(-1.421,.769,.598,1.974,.196,.268),
           (-1.091,.916,.466,2.029,.124,.216),(-.825,.992,.438,1.963,.169,.132))
    b.loft(yellow,(1.613,.992,.367,1.041,.061,.086),(2.053,.844,.448,1.041,.046,.076),
           (2.379,.57,.598,1.038,.057,.064),(2.55,.235,.731,.932,.025,.042))
    b.loft(yellow,(-1.191,.761,1.845,2.065,.114,.081),(-.71,.912,1.839,2.15,.163,.108),
           (.69,.906,1.827,2.15,.164,.114),(1.46,.855,1.823,2.008,.119,.074),
           (1.619,.601,1.872,1.978,.067,.046),(1.776,.236,1.902,1.952,.035,.021))
    b.box(TRIM,0,1.827,.324,1.518,.041,2.103)
    b.box(BLACK,0,1.765,.715,.291,.092,.841)
    for s in SIDES:
        for i in range(5):
            b.box(RED if i==0 else ICE,s*.079,1.714,.464+i*.109,.045,.018,.048)
    for j,s in enumerate(SIDES):
        b.box(BLACK,s*.951,.798,.402,.104,.497,.067)
        b.beam(BLACK,(s*.966,1.034,.402),(s*.83,1.877,.402),.065)
        b.beam(BLACK,(s*.956,1.031,-.828),(s*.829,1.873,-.828),.048)
        b.box(gold,s*.972,.521,.399,.081,.051,2.443)
        for row,(front,rear) in enumerate(((1.612,.436),(.368,-.814))):
            mid = (front+rear)/2
            p = door(m,j+2*row,.966,front,rear,.556,1.044,1.866,.829,yellow,
                     rake=0 if row else .17,inset='343c44')
            p.box(BLACK,s*1.013,.632,mid,.019,.11,front-rear-.007)
            p.box(WHITE,s*1.015,.712,mid,.017,.019,front-rear-.007)
            for y in (.623,.919):
                p.box(TRIM,s*1.022,y,front-.039,.031,.059,.068)
            if row:
                # 白十字与医疗绿底均为独立几何面。
                p.box('09715d',s*1.014,.86,mid,.013,.248,.27)
                p.box(WHITE,s*1.023,.86,mid,.009,.189,.059)
                p.box(WHITE,s*1.024,.86,mid,.009,.059,.191)
            else:
                route_sign(p,'SRE',(s*1.025,.868,mid),'x',s,.022)

        # 每侧十二块弧面玻璃，收口沿舱顶、前柱和机鼻放样站位，外框保留在机身上。
        rows = [((0,.932,2.524),(.21,.932,2.524),(.513,1.038,2.379),(.798,1.041,2.053),(.951,1.044,1.614)),
                ((0,1.312,2.445),(.244,1.309,2.416),(.581,1.304,2.284),(.793,1.302,2.008),(.918,1.301,1.556)),
                ((0,1.68,2.131),(.243,1.667,2.102),(.595,1.642,1.973),(.79,1.611,1.798),(.864,1.617,1.494)),
                ((0,1.921,1.766),(.214,1.912,1.766),(.587,1.899,1.616),(.763,1.863,1.524),(.829,1.857,1.439))]
        rows = [[(s*u,h,z) for u,h,z in row] for row in rows]
        for low,high in zip(rows,rows[1:]):
            for k in range(4):
                m.part('windscreen').face(GLASS,low[k],low[k+1],high[k+1],high[k],normal=(s,0,1))
            if j==0:
                b.beam(BLACK,low[0],high[0],.041)
            b.beam(BLACK,low[3],high[3],.032)
            b.beam(BLACK,low[4],high[4],.053)
        for row in (rows[0],rows[-1]):
            if j==0:
                b.beam(BLACK,(-row[1][0],*row[1][1:]),row[1],.041)
            for a,c in zip(row[1:],row[2:]):
                b.beam(BLACK,a,c,.041)
        b.beam(BLACK,(s*.108,1.036,2.515),(s*.52,1.126,2.383),.014)
        b.beam(TRIM,(s*.095,.942,2.532),(s*.329,1.087,2.451),.016)
        # 机腹探照灯吊架、座舱后侧涡轮排气口及进气百叶。
        b.beam(TRIM,(s*.376,.633,2.207),(s*.376,.441,2.226),.068)
        b.lathe((s*.376,.436,2.247),'z',1,12,(-.122,0),(TRIM,-.087,.123),(BLACK,.106,.121))
        lens(m,s,s*.376,.436,2.358,.105)
        b.lathe((s*.493,1.744,-1.397),'z',-1,14,(-.104,.162),(TRIM,.097,.147),
                (ALLOY,.221,.133),(STEEL,.229,.118),(BLACK,.146,.095),(HOLE,.14,0))
        b.beam(BLACK,(s*.956,1.473,-.923),(s*.816,1.473,-1.323),.201,.049)
        for k in range(6):
            b.box(STEEL,s*(.966-k*.023),1.465,-.939-k*.066,.038,.181,.027,16)
        b.box(BLACK,s*.668,2.108,-.125,.151,.063,.707)
        for k in range(6):
            b.box(TRIM,s*.668,2.142,-.391+.102*k,.127,.014,.032)
    seats(m,.46,.77,[1.03,-.2],.557,'242c32','5f6566')
    cockpit(m,.46,.77,1.03,.77,.557,yellow,'pilot')
    cabin_extras(m,'helicopter')

    # 尾梁与传动轴导流罩，后掠尾翼、水平安定面和航行灯。
    b.loft(yellow,(-4.853,.099,1.634,1.856,.037,.051),(-3.562,.172,1.327,1.759,.046,.08),
           (-2.518,.269,1.119,1.735,.091,.107),(-1.497,.432,.872,1.749,.127,.157))
    b.beam(BLACK,(0,1.701,-1.544),(0,1.826,-4.786),.094,.103)
    b.prism(yellow,*[[(s*.062,y,z) for y,z in ((1.133,-4.987),(1.176,-4.622),
                   (2.455,-4.859),(2.455,-5.25))] for s in SIDES])
    b.box(BLACK,0,2.392,-5.044,.139,.131,.374)
    m.part('tail').box(RED,0,2.473,-5.083,.129,.069,.151)
    b.box(BLACK,0,1.361,-3.547,1.674,.074,.313)
    for s in SIDES:
        b.beam(yellow,(s*.11,1.375,-3.444),(s*.852,1.395,-3.689),.089,.234)
        b.box(yellow,s*.849,1.44,-3.647,.044,.262,.382,-16)
        m.turn(s).box('ed3435' if s==1 else '3ce991',s*.877,1.513,-3.616,.035,.099,.166)
        m.part('reverse').box(ICE,s*.826,1.372,-3.829,.083,.061,.068)
        b.beam(BLACK,(s*.397,1.236,-1.62),(s*.119,1.762,-4.61),.057,.039)
        for i in range(3):
            z = -3.474+i*.234
            b.box(BLACK,s*(.184+i*.022),1.538-i*.025,z,.024,.344,.096,29)
    # 轴承座和减速箱不随叶片旋转。
    b.lathe((0,2.15,0),'y',1,16,(-.047,.273),(TRIM,.078,.259),(BLACK,.131,.191),
            (STEEL,.14,.111),(ALLOY,.36,.088))
    for s in SIDES:
        b.beam(STEEL,(s*.235,2.167,.042),(s*.119,2.476,.038),.039)
    b.lathe((0,1.834,-4.605),'x',1,12,(-.139,0),(TRIM,-.128,.133),(BLACK,.126,.145),
            (STEEL,.193,.071),(ALLOY,.274,.053))
    rotor(m,False)
    rotor(m,True)


# 边界（毫米，不含主桨）、车门数、轮胎半径与轴心 Z、座位半距/高度/各排 Z。
MODELS = {
    dayun: ((1240,3150,-3900,3900),2,.54,(2.55,-1.4,-2.62),(.55,1.33,(2.23,))),
    kart: ((680,980,-1080,1080),0,.24,(.73,-.73),(0,.32,(-.23,))),
    jeep: ((1010,1960,-2240,2240),4,.43,(1.38,-1.38),(.45,.82,(.35,-.65))),
    van: ((970,2210,-2590,2590),4,.36,(1.64,-1.64),(.44,.78,(1.28,.12,-1.04))),
    bus: ((1270,3180,-4800,4800),4,.5,(3.09,-3.09),(.62,1.23,(3.68,2.48,1.28,.08,-1.12,-2.32,-3.52))),
    helicopter: ((1040,2510,-5250,2550),4,0,(),(.46,.77,(1.03,-.2)))
}


def verify(build, data):
    (xmax,height,zmin,zmax),doors,radius,axle_z,(sx,sy,rows) = MODELS[build]
    expected = {'body','windscreen','left','right','turnL','turnR','tail','reverse','needle0','needle1','steering'}
    expected.update('wheel'+str(i) for i in range(2*len(axle_z)))
    expected.update('door'+str(i) for i in range(doors))
    expected.update('seat'+str(i) for i in range(2*len(rows) if sx else 1))
    if build == helicopter:
        expected.update(('rotor','tailRotor'))
    assert set(data) == expected, set(data)^expected
    body, screens, seen = [], [], set()
    for name,group in data.items():
        assert set(group)=={'pivot','faces'} and len(group['pivot'])==3 and group['faces']
        x,y,z = group['pivot']
        points = []
        for f in group['faces']:
            assert len(f)==14 and all(type(v) is int for v in f)
            assert 0 <= f[0] <= 0xffffffff and f[0]&255 and f[1] in (0,3,5)
            quad = list(zip(f[2::3],f[3::3],f[4::3]))
            a,b,c,d = quad
            # 与 CarModel 相同，检查毫米量化后的前三点能否求法线。
            n = cross(sub(b,a),sub(c,a))
            assert any(n) and (c==d or sum(u*v for u,v in zip(n,cross(sub(c,a),sub(d,a))))>0), (name,f)
            key = tuple(sorted(quad))
            assert key not in seen, (name,f)
            seen.add(key)
            if f[1]:
                assert name=='body' and a[1]==b[1]<c[1]==d[1] and n[2]*(-1 if f[1]==5 or a[2]<0 else 1)>0
                if f[1]==5:
                    screens.append(lerp(a,c,.5))
            if build==dayun:
                # 面的包围盒也不得侵入站人空间，避免只有顶点在外、面却横穿货斗。
                xx,yy,zz = zip(*quad)
                assert max(yy)<=1400 or min(xx)>=1080 or max(xx)<=-1080 or min(zz)>=1120 or max(zz)<=-3650
            points.extend(quad)
        xx,yy,zz = zip(*points)
        if name!='rotor':
            body.extend(points)
        if name.startswith('wheel'):
            i = int(name[5:])
            assert x*SIDES[i%2]>0 and y==radius and z==axle_z[i//2]
            assert min(yy)==0 and max(yy)==round(2000*y)
            assert max(dist((v,w),(1000*y,1000*z)) for v,w in zip(yy,zz)) < 1000*radius+1
        elif name.startswith('door'):
            i = int(name[4:])
            assert x*SIDES[i%2]>0 and max(zz)==round(1000*z)
            assert any(f[0]&255<255 for f in group['faces'])
            print(' ',name,group['pivot'],'门长',(max(zz)-min(zz))/1000,'高度区间',(min(yy)/1000,max(yy)/1000))
        elif name.startswith('seat'):
            i = int(name[4:])
            assert (x,y,z)==(sx*SIDES[i%2],sy,rows[i//2])
            assert any(all(v==round(y*1000) for v in f[3::3]) for f in group['faces'])
        elif name=='rotor':
            assert (x,y,z)==(0,2.58,0) and abs(max(dist((u,w),(0,0)) for u,w in zip(xx,zz))-4600)<1
        elif name=='tailRotor':
            r = max(dist((v,w),(y*1000,z*1000)) for v,w in zip(yy,zz))
            assert abs(r-640)<1 and y*1000+r<2700
        if name.startswith('wheel') or name in ('steering','rotor','tailRotor'):
            print(' ',name,group['pivot'])
    bounds = tuple((min(a),max(a)) for a in zip(*body))
    assert bounds==((-xmax,xmax),(0,height),(zmin,zmax)), bounds
    assert dist(data['steering']['pivot'],(sx,sy+.4,rows[0]+.38))<.001
    assert len(screens)==1 and dist(screens[0],(0,1000*(sy+.46),1000*(rows[0]+.55)))<1
    if build==dayun:
        assert tuple(sorted((x,1400,z) for x in (-1080,1080) for z in (-3650,1120))) in seen
    print(' ',len(data),'组',len(seen),'面，边界（不含主桨，毫米）',bounds)


def main():
    for build in MODELS:
        model = Model()
        build(model)
        groups = ['"'+name+'":'+json.dumps(vars(p),separators=(',',':')) for name,p in model.parts.items()]
        text = '{\n'+',\n'.join(groups)+'\n}\n'
        print(build.__name__)
        verify(build,json.loads(text))
        path = OUT / (build.__name__+'.json')
        raw = text.encode('utf-8')
        if not path.exists() or path.read_bytes()!=raw:
            path.write_bytes(raw)


if __name__ == '__main__':
    main()
