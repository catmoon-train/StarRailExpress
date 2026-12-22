"""执行 python -X utf8 -B tools/road_rail_sea_models.py，只重建车头、客厢与潜艇。

+X 左、+Y 上、+Z 前。固定件直接写车体坐标；枢轴用格，面顶点用毫米。
"""

import json
from math import cos, hypot, radians, sin, tan, tau

from road_vehicle_models import (ALLOY, AMBER, BLACK, CHROME, GLASS, HOLE, ICE, MINT,
                                 OUT, RED, RUBBER, SIDES, STEEL, TRIM, Model,
                                 cross, lens, lerp, orbit, route_sign, steering, sub)
from road_fleet_models import band, bounds, fairing, plate, tube
from road_tank_model import dot, visibility


# 「星槎」电力列车：孔雀青烤漆、香槟金腰线与象牙色弧顶。
INK, NAVY, JADE, LAGOON = '101d2d', '173650', '096667', '27958d'
GOLD, CREAM, OAK, VELVET = 'f0ba61', 'f6e8c5', '994c34', '863548'
# 「灯鱼」考察潜艇：黄橙耐压壳、深蓝消声瓦与珊瑚红安全标识。
ABYSS, BLUE, SLATE, FOAM = '101e35', '204562', '476584', 'e0f0ee'
MANGO, LEMON, RUST, CORAL = 'f8a523', 'ffcf4b', 'ac4821', 'fc542c'
PROP = (0, 1.22, -3.68)


def stripe(p, color, x, y, z, width, height, side=False, tilt=0):
    # 贴在实心基座上的反光条、格栅与灯片只画正面，避免每节客厢多出数百个遮蔽面。
    q = []
    for a,c in ((-1,-1),(1,-1),(1,1),(-1,1)):
        u,v = a*width/2+c*tilt/2,c*height/2
        q.append((x,y+v,z+u) if side else (x+u,y+v,z))
    p.face(color,*q,normal=(x,0,0) if side else (0,0,z))


def seat(m, i, pivot, floor, sea=False):
    # 坐垫平面中心即座位；潜艇使用矮靠背，给第二排留出向前的视线。
    x,y,z = pivot
    p = m.part('seat'+str(i),pivot)
    shell,pad,trim = (BLUE,SLATE,CORAL) if sea else (NAVY,VELVET,GOLD)
    p.box(TRIM,x,(floor+y-.118)/2,z,.33,y-.118-floor,.31)
    p.box(shell,x,y-.071,z,.616,.112,.522)
    p.box(pad,x,y-.015,z,.493,.03,.454)
    p.box(shell,x,y+.235,z-.27,.611,.603,.117,-9)
    p.box(pad,x,y+.248,z-.212,.484,.527,.069,-9)
    p.box(trim,x,y+.437,z-.199,.483,.033,.011,-9)
    for s in SIDES:
        p.box(shell,x+s*.288,y+.197,z-.053,.063,.071,.392)
    if not sea:
        p.box(pad,x,y+.597,z-.328,.477,.165,.131,-9)
        p.box(CREAM,x,y+.634,z-.267,.302,.084,.025,-9)


def helm(m, x, y, z, sea=False):
    # 对齐 CabinInteraction 的方向盘、点火、灯光及中控屏热区。表针沿 Z 转动。
    b = m.body
    trim = CORAL if sea else GOLD
    b.box(TRIM,0,y+.224,z+.678,1.77,.352,.22)
    b.box(BLACK,0,y+.414,z+.678,1.798,.047,.236)
    for s in SIDES:
        b.box(INK,s*.84,y-.061,z+.69,.098,.618,.137)
    b.box(SLATE if sea else OAK,0,y+.205,z+.561,1.82,.18,.035)
    b.box(BLACK,0,y+.395,z+.556,.349,.236,.103)
    b.decal(0,y+.43,z+.49,.29,.126,-1,5)
    for i in range(5):
        b.box(trim if i==2 else MINT,(i-2)*.054,y+.326,z+.498,.029,.016,.019)
    b.box(BLACK,x,y+.389,z+.555,.44,.25,.124)
    b.box(TRIM,x,y+.51,z+.552,.468,.033,.164)
    for i in range(2):
        u,v,w = x+(2*i-1)*.095,y+.416,z+.489
        b.lathe((u,v,w),'z',-1,12,(-.011,.082),(ALLOY,.004,.074),(HOLE,.004,0))
        for k in range(10):
            a = radians(k*29-40)
            b.box(RED if k<2 else ICE,u+.057*cos(a),v+.057*sin(a),w-.007,.014,.006,.003,k*29-40,'z')
        pivot = (u,v,w-.013)
        p = m.part('needle'+str(i),pivot)
        p.beam(trim,pivot,(u+.041,v-.035,w-.013),.008)
        p.box(CHROME,*pivot,.016,.016,.009)
    for dx,dy,dz,color in ((-.2,.28,.46,RED),(.23,.475,.5,MINT)):
        b.box(STEEL,x+dx,y+dy,z+dz+.065,.099,.098,.126)
        b.box(color,x+dx,y+dy,z+dz,.058,.06,.02)
    b.box(TRIM,x,y+.4,z+.44,.081,.078,.115)
    if sea:
        steering(m,x,y+.4,z+.38,.165,trim)
    else:
        # 双柄主令控制器；手柄转动时不带动底座和仪表。
        p = m.part('steering',(x,y+.4,z+.38))
        p.box(STEEL,x,y+.4,z+.38,.306,.045,.045)
        p.box(INK,x,y+.4,z+.363,.105,.093,.062)
        p.box(GOLD,x,y+.4,z+.328,.049,.043,.012,45,'z')
        for s in SIDES:
            p.box(OAK,x+s*.146,y+.416,z+.38,.047,.168,.058)
            p.box(GOLD,x+s*.146,y+.504,z+.38,.049,.02,.061)
    b.box(BLACK,-.475,y+.337,z+.555,.51,.306,.104)
    if not sea:
        for k in range(4):
            b.box(STEEL,-.642+.105*k,y+.29,z+.497,.054,.107,.027,16)
            b.box(MINT if k<3 else trim,-.642+.105*k,y+.42,z+.496,.058,.024,.021)


def running_gear(m, cab):
    b = m.body
    # 轮缘、车削踏面、内凹轮心。每根轮轴两端有独立的固定轴箱和叠簧。
    for i,t in enumerate(SIDES):
        z = t*1.65
        b.box(TRIM,0,.4,z,1.86,.129,.124)
        b.box(BLACK,0,.645,z,.846,.401,.94)
        for j,s in enumerate(SIDES):
            pivot = (s*.73,.4,z)
            p = m.part('wheel'+str(2*i+j),pivot)
            p.lathe(pivot,'x',s,16,(-.096,0),(TRIM,-.096,.4),(ALLOY,-.051,.4),
                    (STEEL,-.038,.367),(CHROME,.096,.367),(STEEL,.096,.294),
                    (BLACK,.069,.243),(TRIM,.075,0))
            for k in range(4):
                a = k*tau/4
                p.face(STEEL,*(orbit(pivot,'x',.08*s,r*cos(a+d),r*sin(a+d))
                               for r,d in ((.126,-.13),(.23,-.08),(.23,.08),(.126,.13))),normal=(s,0,0))
            b.box(TRIM,s*.932,.731,z,.129,.226,1.057)
            b.box(STEEL,s*.925,.553,z,.156,.35,.174)
            b.box(BLACK,s*.943,.409,z,.225,.257,.259,45)
            b.box(ALLOY,s*1.06,.409,z,.028,.127,.129,45)
            for k in SIDES:
                b.beam(BLACK,(s*.936,.42,z+k*.113),(s*.936,.696,z+k*.476),.082,.107)
                for h in (.688,.763):
                    stripe(b,STEEL,s*1.001,h,z+k*.315,.228,.029,True)
        # 车钩沿中心线接合，端面收成窄棱；两车静止时端点间距为零。
        b.box(INK,0,.698,t*2.303,.934,.313,.394)
        b.box(STEEL,0,.705,t*2.574,.149,.106,.236)
        b.box(BLACK,0,.705,t*2.656,.205,.157,.058)
        b.prism(TRIM,*[[(u*w,.705+v*.083,t*d) for u,v in ((-1,-1),(1,-1),(1,1),(-1,1))]
                       for d,w in ((2.67,.139),(2.766,.142))][::t])
        for s in SIDES:
            q = [(0,.624,t*2.825),(s*.14,.624,t*2.765),(s*.14,.786,t*2.765),(0,.786,t*2.825)]
            b.face(STEEL,*q,normal=(s,0,t))
        for h in SIDES:
            b.face(STEEL,(-.14,.705+h*.081,t*2.765),(.14,.705+h*.081,t*2.765),
                   (0,.705+h*.081,t*2.825),normal=(0,h,0))
    b.box(INK,0,.594,0,1.77,.5,1.755)
    for s in SIDES:
        b.box(TRIM,s*.91,.62,0,.116,.395,1.695)
        b.box(STEEL,s*.97,.635,-.365,.04,.274,.821)
        for k in range(5):
            stripe(b,BLACK,s*.974,.596,.164+k*.13,.069,.203,True)
        if cab:
            q = [(s*.146,.19,2.485),(s*1.037,.277,2.225),(s*1.064,.842,2.173),(s*.146,.838,2.455)]
            plate(b,NAVY,INK,q,(0,0,.058))
            b.beam(ALLOY,q[0],q[1],.028)


def rail_ring(cab, y, width, end, rake=0):
    # 从上方看逆时针。车头前窗向后倾斜，所有端角向内收，避免弯道扫到邻车。
    rear,front = -2.034,1.926 if cab else 2.034
    return [(-.833,y,-end),(-width,y,rear),(-width,y,front),(-.833,y,end-rake),
            (.833,y,end-rake),(width,y,front),(width,y,rear),(.833,y,-end)]


def rail_shell(m, cab):
    b = m.body
    # 薄壁车壳只封地板和天花，不能用实心放样横截面穿过客室。
    low = rail_ring(cab,.837,1.079,2.383)
    for tone,y,w,d in ((NAVY,.918,1.172,2.445),(INK,1.021,1.2,2.445),
                       (GOLD,1.064,1.2,2.445),(JADE,1.443,1.172,2.445),
                       (LAGOON,1.504,1.17,2.445),(GOLD,1.543,1.16,2.445),
                       (INK,1.587,1.154,2.445)):
        high = rail_ring(cab,y,w,d)
        band(b,low,high,[tone]*8)
        if y==.918:
            for ring,c,n in ((low,BLACK,-1),(high,'684538',1)):
                for indices in ((0,1,6,7),(1,2,5,6),(2,3,4,5)):
                    b.face(c,*(ring[i] for i in indices),normal=(0,n,0))
        low = high
    rake = .208 if cab else 0
    high = rail_ring(cab,2.62,1.154,2.445,rake)
    for i in range(8):
        if i not in (2,6):
            # 客厢两端通透，驾驶室前风挡可单独击碎；侧窗留在固定车身。
            part = m.part('windscreen') if cab and i in (3,4,5) else b
            part.face(GLASS if i in (0,4) else '6b9db854',low[i-1],low[i],high[i],high[i-1])
        b.beam(INK,low[i],high[i],.065)
    for s in SIDES:
        # 大窗下角切角与窗格分缝。座位左、右均避开立柱。
        cuts = (-2.034,-.453,.747,1.926) if cab else (-2.034,-.792,.792,2.034)
        for j,(a,d) in enumerate(zip(cuts,cuts[1:])):
            glass = not cab or j!=0
            x = s*1.154
            b.face('74b0c951' if glass else NAVY,(x,1.587,a),(x,1.587,d),
                   (x,2.62,d),(x,2.62,a),normal=(s,0,0))
            if glass:
                for z,t in ((a,1),(d,-1)):
                    for h,k in ((1.587,1),(2.62,-1)):
                        b.face(INK,(s*1.158,h,z),(s*1.158,h+.106*k,z),
                               (s*1.158,h,z+t*.117),normal=(s,0,0))
            else:
                b.box(INK,s*1.155,2.105,-1.243,.039,.791,1.252)
                for n in range(7):
                    b.box(STEEL,s*1.176,1.82+n*.096,-1.243,.03,.046,1.158)
                b.box(GOLD,s*1.182,2.106,-1.582,.018,.761,.033)
            if j:
                b.box(INK,x,2.097,a,.066,1.062,.087)
                b.box(CREAM,s*1.19,2.097,a,.018,1.064,.036)
        # 除机舱外的固定登车板、门缝与黄铜拉手，不创建旋转门组。
        a,d = cuts[1:3] if cab else cuts[:2]
        b.box(BLACK,s*1.102,.825,(a+d)/2,.18,.066,d-a+.039)
        b.box(GOLD,s*1.192,.835,(a+d)/2,.016,.027,d-a)
        for z in (a,d):
            b.face(INK,(s*1.2,1.139,z-.009),(s*1.2,1.139,z+.009),
                   (s*1.166,1.55,z+.009),(s*1.166,1.55,z-.009),normal=(s,0,0))
        b.box(GOLD,s*1.183,1.334,a+.108,.033,.169,.034)
        for z in (-1.829,1.829):
            stripe(b,CREAM,s*1.198,.968,z,.163,.042,True)
        # 飞翼星徽。用分色面而不是堆叠方块画细线。
        z = -1.225 if cab else 0
        for k in SIDES:
            b.face(GOLD,(s*1.192,1.282,z),(s*1.192,1.292,z+k*.621),
                   (s*1.192,1.24,z+k*.487),(s*1.192,1.24,z),normal=(s,0,0))
            b.face(CREAM,(s*1.197,1.256,z+k*.159),(s*1.197,1.384,z),
                   (s*1.197,1.128,z),normal=(s,0,0))
    low = high
    for tone,y,w,d in ((INK,2.67,1.166,2.447),(GOLD,2.706,1.2,2.447),
                       (CREAM,2.855,1.158,2.41),(ALLOY,2.987,.983,2.331),
                       (STEEL,3.049,.847,2.263)):
        high = rail_ring(cab,y,w,d,rake)
        band(b,low,high,[tone]*8)
        low = high
    for indices in ((0,1,6,7),(1,2,5,6),(2,3,4,5)):
        b.face(STEEL,*(high[i] for i in indices),normal=(0,1,0))


def rail_ends(m, cab):
    b = m.body
    for s in SIDES:
        # 端部尾灯及反光条，各自的灯座始终随车身。
        b.box(INK,s*.614,1.258,-2.459,.306,.234,.043)
        stripe(m.part('tail'),RED,s*.614,1.298,-2.486,.24,.079)
        stripe(m.part('reverse'),ICE,s*.674,1.192,-2.486,.121,.052)
        stripe(m.turn(s),AMBER,s*.545,1.192,-2.486,.082,.052)
        b.box(INK,s*.609,1.263,2.451,.377,.3,.03)
        if cab:
            for dx,r in ((-.087,.087),(.084,.057)):
                x = s*(.609+dx)
                b.lathe((x,1.294,2.465),'z',1,10,(-.014,r*1.14),(GOLD,.012,r),(STEEL,.01,r*.81))
                m.lamp(s).lathe((x,1.294,2.465),'z',1,10,(.01,r*.82),(ICE,.025,0))
            # 雨刷贴合斜风挡下沿，不跨过主视线。
            b.beam(INK,(s*.783,1.595,2.461),(s*.373,1.65,2.449),.02)
            b.beam(BLACK,(s*.101,1.648,2.447),(s*.684,1.648,2.447),.023)
        else:
            stripe(m.lamp(s),ICE,s*.609,1.299,2.473,.26,.08)
        stripe(m.turn(s),AMBER,s*.61,1.173,2.473,.237,.041)
        b.face(CREAM,(0,1.072,2.451),(s*.411,1.36,2.451),(s*.411,1.426,2.451),
               (0,1.216,2.451),normal=(0,0,1))
        for t in SIDES:
            b.box(INK,s*.54,.736,t*2.392,.23,.17,.184)
            b.box(ALLOY,s*.54,.736,t*2.491,.286,.187,.018)
            stripe(b,CREAM,s*.72,2.782,t*(2.441-(.208 if cab and t>0 else 0)),.112,.058)
    b.box(NAVY,0,1.26,2.463,.23,.23,.029,45,'z')
    b.box(GOLD,0,1.26,2.482,.14,.14,.014,45,'z')
    route_sign(b,'SRE 07' if cab else '07',(0,2.783,2.249 if cab else 2.457),'z',1,.017)
    b.box(INK,0,1.28,-2.454,.664,.281,.036)
    for y in (1.21,1.28,1.35):
        stripe(b,STEEL,0,y,-2.478,.535,.026)


def rail_roof(b, cab):
    for s in SIDES:
        b.box(ALLOY,s*.717,3.057,-.039,.044,.042,3.991)
        b.box(NAVY,s*1.154,2.791,-.135,.031,.058,3.71)
    if cab:
        # 折叠菱形集电弓，横向接触条为全车最高点。
        b.box(TRIM,0,3.09,-.973,1.094,.089,1.716)
        for s in SIDES:
            x = s*.34
            for t in SIDES:
                a,c,d = (x,3.122,-1+t*.185),(x,3.22,-1+t*.848),(x,3.3,-1+t*.073)
                b.beam(RUST,a,c,.033)
                b.beam(CORAL,c,d,.031)
                b.box(CREAM,x,3.153,-1+t*.185,.083,.086,.084)
            b.box(INK,0,3.3,-1+s*.073,1.237,.04,.058)
        b.box(NAVY,0,3.103,1.075,1.13,.114,1.279)
        for j in range(8):
            b.box(ALLOY,0,3.173,.58+j*.139,1.046,.044,.064)
    else:
        fairing(b,(INK,TRIM,STEEL,ALLOY,CHROME),(-1.3,.446,3.03,3.153,.076,.032),
                (-.998,.604,3.041,3.32,.08,.061),(.998,.604,3.041,3.32,.08,.061),
                (1.3,.446,3.03,3.153,.076,.032))
        for s in SIDES:
            b.box(INK,s*.603,3.184,0,.017,.106,1.674)
            for k in range(6):
                stripe(b,STEEL,s*.616,3.183,-.72+k*.288,.04,.096,True,.052)


def rail(m, cab):
    b = m.body
    running_gear(m,cab)
    rail_shell(m,cab)
    rail_ends(m,cab)
    rail_roof(b,cab)
    # 橡木地台、织毯、行李架及灯槽。
    b.box('5c2a39',0,.921,0,.683,.009,4.708)
    b.box(CREAM,0,2.994,-.084,.433,.098,4.14)
    for s in SIDES:
        b.box(GOLD,s*.314,.928,0,.028,.01,4.679)
        b.box(OAK,s*1.099,1.47,0,.138,.074,3.879)
        b.box(NAVY,s*.994,2.529,-.274,.339,.055,3.302)
        b.box(GOLD,s*.846,2.589,-.274,.026,.095,3.309)
        for z in (-1.749,.985):
            b.box(TRIM,s*.88,2.785,z,.031,.496,.043)
        if cab:
            b.box(TRIM,s*.925,1.495,-1.244,.426,1.159,1.425)
            b.box(STEEL,s*.707,1.489,-1.244,.024,.926,1.252)
            b.box(GOLD,s*.686,1.539,-1.694,.035,.262,.036)
        else:
            for z in (-.794,.794):
                b.box(GOLD,s*1.023,1.528,z,.036,1.227,.038)
                b.beam(GOLD,(s*1.023,2.128,z),(s*1.149,2.299,z),.035)
            b.box(OAK,s*.732,1.279,.628,.58,.051,.292)
            b.beam(STEEL,(s*1.048,1.02,.629),(s*.666,1.256,.629),.03)
    for i,s in enumerate(SIDES):
        seat(m,i,(s*.56,1.24,1.48 if cab else 0),.918)
    if cab:
        helm(m,.56,1.24,1.48)


def train(m):
    rail(m,True)


def carriage(m):
    rail(m,False)


# 纵向站位：Z、半宽、龙骨至推进轴高度、轴以上的高度系数。
STATIONS = ((-3.49,.182,.172,.128),(-3.06,.409,.373,.304),(-2.427,.746,.748,.599),
            (-1.84,.988,1.052,.851),(-1.274,1.102,1.137,.987),(-.98,1.12,1.154,1),
            (.344,1.12,1.154,1),(.498,1.12,1.154,1),(1.806,1.12,1.154,1),
            (1.925,1.12,1.154,1),(2.4,1.084,1.133,.98),(2.925,.995,.979,.913),
            (3.376,.829,.745,.758),(3.66,.594,.508,.513),(3.831,.349,.279,.273),
            (3.9,.154,.127,.104))


def pressure_hull(m):
    # 船底、压载带、两排侧窗、艇首观景罩和头顶拱壳共用截面，舷窗背后不铺实心面。
    b = m.body
    g = m.part('windscreen')
    for s in SIDES:
        prev = None
        for z,w,d,h in STATIONS:
            profile = ((0,-d),(.334,-.963*d),(.636,-.814*d),(.846,-.586*d),(.967,-.307*d),
                       (1,0),(1,.066*h),(.991,.28*h),(.934,.674*h),(.81,.978*h),
                       (.597,1.197*h),(.312,1.311*h),(0,1.345*h))
            ring = [(s*w*x,1.22+y,z) for x,y in profile]
            if prev:
                colors = [ABYSS,ABYSS,BLUE,SLATE,RUST,MANGO,MANGO,LEMON,LEMON,MANGO,LEMON,FOAM]
                bay = z in (.344,1.806)
                if bay:
                    colors[5:10] = [ABYSS,'529eba53','68b1cc4a','70b2c94e',ABYSS]
                elif z>1.925:
                    colors[5:] = [BLUE]+['67b6cf41']*6
                elif z in (-.98,.498,1.925):
                    colors[5:9] = [BLUE,FOAM,CORAL if z==1.925 else MANGO,FOAM]
                elif z==-1.274:
                    colors[6:] = [CORAL]*6
                for i,color in enumerate(colors,1):
                    part = g if z>1.925 and i>=7 else b
                    q = (prev[i-1],prev[i],ring[i],ring[i-1])
                    part.face(color,*q[::s])
                if bay:
                    for j in (6,9):
                        b.beam(SLATE,prev[j],ring[j],.041)
                if z>1.925:
                    b.beam(LEMON,prev[6],lerp(prev[6],ring[6],.7) if z==3.9 else ring[6],.036)
            if z in (-.98,.344,.498,1.806,1.925):
                for i in range(6,12 if z==1.925 else 9):
                    b.beam(ABYSS,ring[i],ring[i+1],.047)
            if not prev or z==3.9:
                for i in range(12):
                    b.face(ABYSS if not prev else BLUE,(0,1.22,z),ring[i],ring[i+1],normal=(0,0,z))
            prev = ring
        # 水线刻度以艇底以上 1.50 格为基准，接缝两侧的黑色密封条与窗口分离。
        b.box(ABYSS,s*1.116,1.5,.421,.028,.034,.142)
        for k in (-1,1):
            b.box(ABYSS,s*1.114-k*s*.01,1.5+.125*k,.421,.028,.019,.082)
        # 双滑橇落在 y=0 的同一平面，前缘上折。
        b.box(RUBBER,s*.427,.062,.28,.161,.124,3.35)
        for z,t in ((-1.388,-1),(1.948,1)):
            b.beam(SLATE,(s*.427,.069,z),(s*.427,.324,z+t*.396),.114,.159)
            b.box(BLUE,s*.427,.15,z-t*.186,.126,.211,.251)


def ballast(m, s):
    b = m.body
    x = s*1.017
    # 两具独立外压载舱：束带、排水栅、舱端探照灯、穿壳管和向外张开的艏升降舵。
    b.lathe((x,.891,0),'z',1,12,(-2.576,0),(BLUE,-2.516,.185),(SLATE,-2.292,.292),
            (MANGO,-1.97,.343),(BLUE,-1.866,.35),(MANGO,-.978,.35),(FOAM,-.804,.35),
            (MANGO,.972,.35),(FOAM,1.146,.35),(MANGO,1.945,.35),(BLUE,2.057,.35),
            (LEMON,2.436,.303),(MANGO,2.65,.204),(ABYSS,2.705,.16),(BLUE,2.705,0))
    for z in (-1.91,2.001):
        tube(b,TRIM,(s*.674,.963,z),(s*1.015,.934,z),.084,8)
        tube(b,SLATE,(s*.689,1.27,z),(s*1.043,1.139,z),.054,8)
    for z in (-1.444,1.542):
        b.box(BLUE,s*1.362,.896,z,.021,.235,.599)
        for i in range(5):
            b.box(ABYSS,s*1.38,.896,z-.204+i*.102,.019,.185,.049,-21)
    b.box(BLUE,s*1.366,.89,.048,.023,.099,1.77)
    for k in range(3):
        b.box(FOAM,s*1.382,.89,-.47+k*.127,.016,.165,.062,-29)
    b.lathe((x,.891,2.683),'z',1,12,(-.042,.174),(RUBBER,.053,.165),(ALLOY,.062,.141))
    lens(m,s,x,.891,2.756,.127)
    b.box(BLACK,x,1.085,2.597,.175,.094,.133)
    m.turn(s).box(AMBER,x,1.088,2.663,.123,.051,.035)
    b.lathe((x,.891,-2.541),'z',-1,12,(-.035,.166),(ABYSS,.057,.127),(STEEL,.065,.114))
    m.part('tail').lathe((x,.891,-2.541),'z',-1,12,(.066,.116),(RED,.079,0))
    plate(b,LEMON,BLUE,[(s*.686,.778,2.46),(s*1.39,.777,2.192),
                        (s*1.39,.793,2.546),(s*.674,.813,3.047)],(0,.067,0))
    plate(b,CORAL,RUST,[(s*1.31,.785,2.23),(s*1.4,.785,2.196),
                        (s*1.4,.8,2.535),(s*1.31,.803,2.596)],(0,.084,0))


def sail(m):
    b = m.body
    # 低矮流线围壳、检修盖、光学潜望镜及短天线。
    fairing(b,(ABYSS,BLUE,MANGO,LEMON,FOAM),(-1.82,.122,2.268,2.515,.04,.043),
            (-1.14,.287,2.414,2.986,.081,.075),(-.161,.273,2.48,2.99,.064,.071),
            (.131,.201,2.479,2.861,.059,.055),(.294,.069,2.525,2.676,.021,.028))
    b.lathe((0,2.973,-.278),'y',1,10,(0,.148),(BLUE,.045,.147),(STEEL,.084,.091),
            (ALLOY,.238,.076),(ABYSS,.273,.089))
    b.box(ABYSS,0,3.219,-.213,.199,.162,.277)
    b.box(LEMON,0,3.272,-.211,.219,.05,.29)
    b.box(SLATE,0,3.208,-.069,.173,.077,.034)
    b.box(MINT,0,3.209,-.047,.113,.048,.017)
    b.lathe((0,2.964,-.985),'y',1,8,(0,.071),(SLATE,.087,.064),(ABYSS,.25,.029),(STEEL,.25,0))
    b.lathe((0,2.525,.912),'y',1,16,(0,.391),(BLUE,.075,.39),(FOAM,.101,.354),
            (LEMON,.104,.291),(MANGO,.151,.277),(LEMON,.151,0))
    for s in SIDES:
        b.box(BLUE,s*.277,2.805,-.636,.03,.146,.833)
        for i in range(4):
            b.box(FOAM,s*.295,2.803,-.888+i*.136,.019,.084,.072)
        b.box(ABYSS,s*.221,2.73,-.074,.167,.136,.168)
        m.lamp(s).box(RED if s>0 else MINT,s*.305,2.737,-.073,.04,.067,.109)
        b.box(TRIM,s*.141,2.69,.912,.041,.067,.051)
        b.box(BLUE,s*.428,2.474,1.091,.055,.121,.135)
        b.beam(FOAM,(s*.443,2.506,1.074),(s*.547,2.48,1.694),.053)
        b.box(BLUE,s*.547,2.437,1.694,.057,.123,.097)
    b.box(ABYSS,0,2.729,.912,.333,.04,.056)


def stern(m):
    b = m.body
    # 十字舵及固定导流罩，导流罩内壁和活动桨叶之间留出整圈净空。
    for s in SIDES:
        plate(b,MANGO,BLUE,[(s*.188,1.263,-3.39),(s*1.389,1.263,-3.482),
                            (s*1.389,1.263,-3.156),(s*.45,1.263,-2.35)],(0,.092,0))
        plate(b,CORAL,RUST,[(s*1.239,1.273,-3.451),(s*1.4,1.273,-3.478),
                            (s*1.4,1.273,-3.164),(s*1.239,1.273,-3.045)],(0,.113,0))
        b.box(BLUE,s*.907,1.221,-3.326,.714,.114,.044)
        m.part('reverse').box(ICE,s*.946,1.219,-3.46,.117,.038,.059)
        q = [(.064,1.22+s*y,z) for y,z in ((.126,-3.404),(1.009,-3.509),(.962,-3.057),(.56,-2.307))]
        plate(b,LEMON,MANGO,q,(.128,0,0))
        b.box(CORAL,0,1.22+s*.913,-3.293,.138,.093,.413)
        if s>0:
            m.part('tail').box(RED,0,2.163,-3.501,.097,.113,.04)
        b.box(BLUE,s*.441,1.22,-3.49,.692,.078,.147)
    b.lathe(PROP,'z',1,24,(-.175,.584),(LEMON,-.175,.632),(MANGO,-.12,.664),
            (BLUE,.091,.664),(LEMON,.159,.632),(MANGO,.159,.578),(ABYSS,.104,.566),
            (SLATE,-.113,.566),(ABYSS,-.175,.584))
    b.lathe(PROP,'z',1,12,(.073,.091),(STEEL,.162,.096),(BLUE,.251,.195))
    p = m.part('propeller',PROP)
    p.lathe(PROP,'z',1,16,(-.22,0),(GOLD,-.189,.071),(RUST,-.122,.13),
            (GOLD,.049,.128),(STEEL,.093,.098),(TRIM,.093,0))
    # 五片后掠变螺距桨，切向弦长和桨距一起过渡，根部埋入桨毂。
    for k in range(5):
        a = k*tau/5
        prev = None
        for r,t,w,pitch in ((.097,0,.043,1.12),(.25,.021,.104,.67),(.415,.091,.118,.41),
                            (.468,.136,.089,.29),(.503,.171,.026,.23)):
            q = [orbit(PROP,'z',u*pitch*w+v*.015,r*cos(a)-(t+u*w)*sin(a),
                       r*sin(a)+(t+u*w)*cos(a)) for u,v in ((-1,-1),(1,-1),(1,1),(-1,1))]
            if prev:
                band(p,prev,q,[RUST,GOLD,LEMON,MANGO] if r<.5 else [CORAL]*4)
            prev = q
        p.face(RUST,*prev)


def sub_cabin(m):
    b = m.body
    # 穹顶以上才有围壳；客舱的后隔舱门、仪表及压缩空气瓶全部在压力壳以内。
    b.box(ABYSS,0,.605,.281,1.79,.138,3.34)
    b.box(SLATE,0,.679,.191,.379,.014,3.067)
    b.box(BLUE,0,1.28,-1.312,1.566,1.437,.098)
    b.lathe((0,1.377,-1.278),'z',1,16,(0,.653),(STEEL,.077,.641),
            (FOAM,.098,.563),(ABYSS,.092,.546),(SLATE,.098,0))
    b.lathe((0,1.377,-1.133),'z',1,12,(-.015,.227),(RUST,.015,.227),
            (CORAL,.015,.193),(RUST,-.015,.193),(CORAL,-.015,.227))
    for a in (0,60,120):
        b.box(CORAL,0,1.377,-1.13,.425,.026,.024,a,'z')
    b.box(ALLOY,0,1.377,-1.156,.084,.091,.133)
    for s in SIDES:
        x = s*.786
        b.lathe((x,.653,-1.056),'y',1,10,(0,.123),(ALLOY,.114,.149),(LEMON,.729,.149),
                (SLATE,.771,.149),(LEMON,.967,.144),(MANGO,1.046,.06),(TRIM,1.091,.051))
        b.box(ABYSS,x,1.761,-1.056,.139,.046,.054)
        b.box(BLUE,s*.938,1.073,.421,.149,.257,2.354)
        b.box(FOAM,s*.941,1.209,.421,.116,.021,2.347)
        b.beam(ALLOY,(s*.947,1.178,.421),(s*1.03,1.382,.421),.045)
    for i in range(4):
        seat(m,i,(SIDES[i%2]*.52,1.04,1.14 if i<2 else -.21),.674,True)
    helm(m,.52,1.04,1.14,True)
    # 副驾的圆形声呐示波器。
    screen = (-.473,1.397,1.595)
    b.lathe(screen,'z',-1,20,(-.065,.169),(BLUE,.001,.169),(ALLOY,.019,.149),('123c42',.019,0))
    for r in (.042,.084,.126):
        b.lathe(screen,'z',-1,16,(.023,r),('2a8b7b',.023,r-.005))
    b.beam(MINT,(-.473,1.397,1.568),(-.404,1.498,1.568),.007)
    for x,y in ((-.396,1.433),(-.534,1.326),(-.554,1.39)):
        b.box(MINT,x,y,1.567,.014,.014,.007)


def submarine(m):
    pressure_hull(m)
    for s in SIDES:
        ballast(m,s)
    sail(m)
    stern(m)
    sub_cabin(m)


def sightlines(build, faces, seats):
    # VehicleModel.seat 将脚点放在坐垫下 .89 格；普通乘员眼高 1.62 格。
    # 复用坦克的双三角面射线校验。侧视时将整套网格和眼点一起转 90°。
    for i,(x,y,z) in enumerate(seats):
        eye = (x,y+730,z)
        if build==train:
            visibility(faces,eye,'windscreen',range(-12,13,3),range(-12,13,3))
        elif build==carriage:
            visibility(faces,eye,'body',range(-5,6),range(-7,8))
        elif i<2:
            visibility(faces,eye,'windscreen',range(-18,19,3),range(-8,9,2))
        else:
            visibility(faces,eye,'windscreen',range(-10,11,2),range(-4,5))
        s = SIDES[i%2]
        side = [(name,alpha,[(-s*w,v,s*u) for u,v,w in q]) for name,alpha,q in faces]
        visibility(side,(-s*z,y+730,s*x),'body',range(-30,31,5),range(-20,21,5))


def verify(build, data):
    sea = build==submarine
    expected = dict.fromkeys(('body','left','right','turnL','turnR','tail','reverse'),(0,0,0))
    if sea:
        seats = [(s*520,1040,z) for z in (1140,-210) for s in SIDES]
        expected.update(steering=(520,1440,1520),propeller=(0,1220,-3680),windscreen=(0,0,0),
                        needle0=(425,1456,1616),needle1=(615,1456,1616))
    else:
        seats = [(s*560,1240,1480 if build==train else 0) for s in SIDES]
        if build==train:
            expected.update(steering=(560,1640,1860),windscreen=(0,0,0),
                            needle0=(465,1656,1956),needle1=(655,1656,1956))
        for i in range(4):
            expected['wheel'+str(i)] = (SIDES[i%2]*730,400,SIDES[i//2]*1650)
    expected.update({'seat'+str(i):seat for i,seat in enumerate(seats)})
    assert set(data)==set(expected),set(data)^set(expected)
    faces,vertices,seen,screens = [],{},set(),[]
    for name,p in data.items():
        assert set(p)=={'pivot','faces'} and p['faces']
        assert p['pivot']==[v/1000 for v in expected[name]],(name,p['pivot'])
        points = vertices[name] = set()
        for f in p['faces']:
            assert len(f)==14 and all(type(v) is int for v in f)
            alpha = f[0]&255
            assert 0<f[0]<=0xffffffff and alpha and f[1] in (0,5)
            assert name!='windscreen' or alpha<255
            assert name in ('body','windscreen') or alpha==255
            q = tuple(zip(f[2::3],f[3::3],f[4::3]))
            a,b,c,d = q
            n = cross(sub(b,a),sub(c,a))
            # 量化后前三点必须能求法线；第四点只允许重复第三点，或构成同向三角形。
            assert any(n) and (d==c or dot(n,cross(sub(c,a),sub(d,a)))>0),(name,q)
            key = tuple(sorted(set(q)))
            assert key not in seen,(name,q)
            seen.add(key)
            if f[1]:
                assert name=='body' and n[2]<0 and a[1]==b[1]<c[1]==d[1]
                screens.append(lerp(a,c,.5))
            points.update(q)
            faces.append((name,alpha,q))
        x,y,z = expected[name]
        if name.startswith('wheel'):
            assert bounds(points)==((x-96,x+96),(0,800),(z-400,z+400))
            assert max(hypot(v-y,w-z) for u,v,w in points)<401
        if name.startswith('seat'):
            assert any(lerp(q[0],q[2],.5)==(x,y,z) and all(pt[1]==y for pt in q)
                       for group,_,q in faces if group==name)
    all_points = set.union(*vertices.values())
    box = bounds(all_points)
    if sea:
        assert box==((-1400,1400),(0,3300),(-3900,3900)),box
        assert all((s*1110,1500,344) in vertices['body'] for s in SIDES)
        # 24 边导流罩的内切圆，而非外接圆，才是桨叶旋转的净空上限。
        radius = max(hypot(x,y-1220) for x,y,z in vertices['propeller'])
        assert 535<radius<566*cos(tau/48)-15
        assert screens==[(0,1470,1630)] and len(faces)<=4000
    else:
        assert box==((-1200,1200),(0,3320),(-2825,2825)),box
        core = {p for p in all_points if abs(p[2])<=2500}
        assert bounds(core)[2]==(-2500,2500)
        assert all(abs(x)<=142 and 620<=y<=790 for x,y,z in all_points-core)
        # 车钩相接、车心相距 5.65；以铰点处的夹角平分面检查折角 40° 的余量。
        assert all(abs(z)+abs(x)*tan(radians(20))<=2825 for x,y,z in all_points)
        assert screens==([(0,1670,1970)] if build==train else [])
        assert len(faces)<=(2400 if build==train else 1600)
    print(build.__name__,len(data),'组',len(faces),'面，边界（毫米）',box)
    sightlines(build,faces,seats)


def main():
    assets = {}
    for build in (train,carriage,submarine):
        m = Model()
        build(m)
        lines = ['"'+name+'":'+json.dumps(vars(p),separators=(',',':')) for name,p in m.parts.items()]
        raw = ('{\n'+',\n'.join(lines)+'\n}\n').encode('utf-8')
        verify(build,json.loads(raw))
        assets[OUT/(build.__name__+'.json')] = raw
    for path,raw in assets.items():
        if not path.exists() or path.read_bytes()!=raw:
            path.write_bytes(raw)


if __name__=='__main__':
    main()
