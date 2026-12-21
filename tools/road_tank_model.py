"""双人履带车「星辙」。在主仓执行 python -X utf8 -B tools/road_tank_model.py，只输出 tank.json。

+X 左、+Y 上、+Z 前。所有组写静止时的车身坐标；seat1 和 gun 继承 turret 的偏航，
gun 再绕自身横轴俯仰。履带的每一节独立铺面，便于按位置滚动明暗。
"""

import json
from math import cos, hypot, pi, radians, sin, tan, tau

from road_vehicle_models import (ALLOY, AMBER, BLACK, GLASS, HOLE, ICE, MINT, OUT,
                                 RED, RUBBER, SIDES, STEEL, TRIM, Model, cockpit, cross,
                                 lens, lerp, orbit, plate, scale, sub)


PINE, DARK, OLIVE, SAGE = '26372f', '374933', '50633f', '76845a'
KHAKI, SAND, BONE, GOLD = '9c9369', 'd6c292', 'f5e6bd', 'f2a635'
IRON, WORN, BRONZE = '3c4848', '859086', '986e46'
TURRET, GUN = (0,1.52,-.32), (0,2.01,.74)
DRIVER, GUNNER = (.50,.57,1.56), (-.42,1.56,-.32)
AXLES = (2.1,1.05,0,-1.05,-2.1)


def paint(p, q, normal, base, *cuts):
    """沿四边形的两条对边分色，斜切色块共边，不叠共面贴片。"""
    a,b,c,d = q
    lo,hi = a,d
    for tone,u,v in cuts:
        f,g = lerp(a,b,u),lerp(d,c,v)
        p.face(tone,lo,f,g,hi,normal=normal)
        lo,hi = f,g
    p.face(base,lo,b,c,hi,normal=normal)


def panel(p, q, out, base, *cuts):
    # 外装甲的封边、背衬与正面分属三种色阶。
    paint(p,q,out,base,*cuts)
    back = [sub(v,out) for v in q]
    p.face(PINE,*back,normal=scale(out,-1))
    for i,color in enumerate((DARK,PINE,IRON,SAGE)):
        p.face(color,q[i-1],q[i],back[i],back[i-1],normal=sub(q[i],q[i-2]))


def tread(p, x, s):
    # 两段直线各 21 节，两段圆弧各 8 节。内板到轴的法距 .410，距轮缘留 .006。
    def link(z, a, turn):
        c,t = cos(a),sin(a)

        def point(u,r,v):
            return (x+u, .47+r*c-v*t, z+r*t+v*c)

        def strip(w,r,h):
            return [point(u*w,r,v*h) for u,v in ((-1,1),(1,1),(1,-1),(-1,-1))]

        inner = strip(.264,.410,.410*tan(pi/16)-.003 if turn else .097)
        outer = strip(.272,.451,.451*tan(pi/16)-.004 if turn else .096)
        tooth = strip(.251,.470,.022)
        foot = strip(.263,.451,.043)
        p.face(BLACK,*inner[::-1])
        p.face(IRON,*outer)
        p.face(WORN,*tooth)
        for i in range(4):
            p.face(TRIM if i%2==0 else RUBBER,inner[i-1],inner[i],outer[i],outer[i-1])
            p.face(STEEL if i%2==0 else BLACK,foot[i-1],foot[i],tooth[i],tooth[i-1])
        p.face(WORN,*(point(s*.272,r,v) for r,v in ((.419,.047),(.431,.061),(.444,.047),(.431,.033))),
               normal=(s,0,0))

    for end in SIDES:
        for i in range(21):
            link(end*(i-10)*.2,0 if end==1 else pi,False)
        for i in range(8):
            link(end*2.1,(i+.5)*pi/8+(0 if end==1 else pi),True)


def running_gear(m):
    b = m.body
    for j,s in enumerate(SIDES):
        x = s*1.205
        tread(m.part('trackL' if s>0 else 'trackR',(x,.47,0)),x,s)
        b.box(PINE,s*.936,.627,0,.046,.367,4.348)
        for i,z in enumerate(AXLES):
            center = (x,.47,z)
            p = m.part('wheel'+str(i*2+j),center)
            # 深凹轮盘、包胶轮缘、双色端轮和带偏心标记的紧固圈。
            end = i in (0,4)
            p.lathe(center,'x',s,16,(-.181,0),(PINE,-.181,.351),(BLACK,-.156,.404),
                    (RUBBER,.149,.404),(BLACK,.181,.369),(IRON,.183,.321),
                    (KHAKI if end else SAGE,.196,.303),(DARK,.151,.262),(OLIVE,.153,0))
            p.lathe(center,'x',s,8,(.15,.148),(PINE,.203,.125),(WORN,.214,.105),
                    (BRONZE if end else DARK,.214,0))
            for k in range(8):
                a = k*tau/8
                for tone,r,dr,da in ((PINE,.225,.027,.22),(ALLOY,.166,.014,.079)):
                    p.face(tone,*(orbit(center,'x',s*.157,u*cos(v),u*sin(v))
                                  for u,v in ((r-dr,a-da),(r+dr,a-da),(r+dr,a+da),(r-dr,a+da))),
                           normal=(s,0,0))
            p.box(GOLD,x+s*.217,.532,z,.008,.056,.024)
            b.beam(IRON,(s*.941,.713,z-.214),(s*.969,.47,z),.097,.072)
            b.box(STEEL,s*.986,.47,z,.123,.138,.134)


def seat(m, i, pivot, floor):
    x,y,z = pivot
    p = m.part('seat'+str(i),pivot)
    p.box(IRON,x,(floor+y-.107)/2,z,.189,y-.107-floor,.186)
    p.box(BLACK,x,y-.063,z,.521,.094,.481)
    p.box('675d40',x,y-.01,z,.398,.02,.414)
    p.box(RUBBER,x,y+.277,z-.244,.509,.617,.103,-7)
    p.box('675d40',x,y+.31,z-.178,.37,.523,.042,-7)
    for s in SIDES:
        p.box(PINE,x+s*.218,y+.276,z-.159,.082,.518,.105,-7)
        p.box(PINE,x+s*.222,y-.003,z+.022,.062,.057,.412)
        p.box(KHAKI,x+s*.128,y+.347,z-.15,.041,.417,.017,-7)
        p.box(WORN,x+s*.093,y+.644,z-.297,.023,.124,.023)
    p.box(BLACK,x,y+.731,z-.298,.316,.166,.128,-7)
    p.box(DARK,x,y+.734,z-.239,.276,.126,.031,-7)
    p.box(RED,x+.266,y+.04,z-.059,.034,.055,.051)


def driver_cabin(m):
    b = m.body
    # 前围上沿仅到窗台。玻璃后方是空舱，顶篷、立柱和挡雨檐都绕开眼点。
    b.box(PINE,0,.891,1.058,1.767,1.111,.084)
    b.box(OLIVE,0,1.456,1.354,1.816,.076,1.53)
    # 齐平检修舱：压条、铆钉和沉入式把手不高于回转座。
    b.box(PINE,.459,1.497,1.535,.759,.013,.898)
    b.box(SAGE,.459,1.505,1.535,.712,.012,.851)
    b.box(IRON,.459,1.513,1.802,.252,.008,.092)
    b.box(WORN,.459,1.517,1.802,.161,.006,.034)
    for s in SIDES:
        b.box(IRON,.459+s*.213,1.508,1.114,.113,.024,.091)
        for z in (1.18,1.535,1.89):
            b.box(WORN,.459+s*.313,1.512,z,.039,.014,.039,45,'y')
    paint(b,[(-.905,1.497,.902),(.032,1.497,.902),(.032,1.497,2.068),(-.905,1.497,2.068)],
          (0,1,0),DARK,(OLIVE,.15,.42),(KHAKI,.31,.54),(SAND,.756,.796))
    b.box(IRON,0,1.453,2.139,1.837,.064,.136)
    b.box(SAGE,0,1.485,2.183,1.81,.019,.094)
    screen = ((-.862,1.137,2.303),(.862,1.137,2.303),(.862,1.445,2.119),(-.862,1.445,2.119))
    m.part('windscreen').face(GLASS,*screen)
    for i,a in enumerate(screen):
        b.beam(BLACK,screen[i-1],a,.041)
    for s in SIDES:
        b.beam(OLIVE,(s*.89,1.129,2.309),(s*.89,1.46,2.107),.084)
        b.box(DARK,s*.867,1.268,2.184,.066,.322,.242)
        b.beam(IRON,(s*.776,1.147,2.333),(s*.452,1.174,2.311),.013)
        b.box(BLACK,s*.46,1.174,2.309,.439,.015,.017)
        b.box(DARK,s*.833,.769,1.631,.048,.824,1.006)
        b.box(TRIM,s*.787,.743,1.549,.068,.074,.397)
    seat(m,0,DRIVER,.34)
    cockpit(m,*DRIVER,.816,.34,GOLD)
    # 点火与灯光开关对齐车内交互区，仪表与中控沿用原图集、指针轴心。
    for x,y,z,tone in ((.30,.85,2.02,RED),(.73,1.045,2.06,MINT)):
        b.box(BLACK,x,y,z+.063,.103,.103,.134)
        b.lathe((x,y,z),'z',-1,8,(0,.044),(WORN,.015,.034),(tone,.018,0))
    b.box(BLACK,-.462,.865,2.161,.452,.303,.084)
    for i in range(4):
        x = -.612+.098*i
        b.box(IRON,x,.869,2.114,.076,.238,.022)
        b.box(GOLD if i==0 else MINT,x,.945,2.097,.046,.019,.016)
        b.box(TRIM,x,.835,2.088,.048,.077,.052,13)


def chassis(m):
    b = m.body
    b.loft(IRON,(-2.614,.819,.283,.34,.06,.017),(-2.243,.891,.174,.34,.094,.068),
           (2.13,.891,.174,.34,.094,.068),(2.412,.83,.284,.34,.06,.017))
    b.loft(DARK,(-2.804,.863,.561,1.296,.079,.084),(-2.373,.911,.266,1.434,.092,.081),
           (-1.23,.911,.266,1.434,.092,.081))
    # 中段留出回转座的圆井，固定上甲板不横穿炮手坐垫。
    for s in SIDES:
        b.box(DARK,s*.874,.876,.512,.078,1.12,3.493)
        b.box(PINE,s*.889,.42,-1.903,.048,.204,1.488)
    def rim(j,outer):
        a = tau*j/24
        r = .91/max(abs(cos(a)),abs(sin(a))) if outer else .818
        return orbit(TURRET,'y',-.086,r*cos(a),r*sin(a))

    for i in range(24):
        b.face(OLIVE,rim(i,False),rim(i,True),rim(i+1,True),rim(i+1,False))
    b.lathe(TURRET,'y',1,24,(-.145,1.001),(PINE,-.039,1.001),(WORN,-.032,.996),
            (BLACK,0,.977),(IRON,0,.81),(PINE,-1.18,.81))
    # 首上装甲与斜切色块。最前端的牵引横梁和尾部挂耳限定车长。
    b.prism(DARK,*[[(x,.271,2.245),(x,1.137,2.245),(x,1.137,2.304),(x,.554,2.871)]
                   for x in (-.909,.909)])
    b.prism(OLIVE,*[[(x,.547,2.868),(x,1.136,2.302),(x,.813,2.868),(x,.707,2.884)]
                    for x in (-.907,.907)])
    paint(b,[(-.903,.817,2.87),(.903,.817,2.87),(.903,1.14,2.304),(-.903,1.14,2.304)],
          (0,1,1),SAGE,(DARK,.13,.23),(KHAKI,.27,.37),(SAND,.45,.48),(OLIVE,.79,.74),
          (BONE,.835,.785),(GOLD,.855,.805))
    b.box(PINE,0,.649,2.857,1.859,.14,.086)
    b.box(IRON,0,.536,2.811,1.572,.042,.092)
    b.box(DARK,0,.742,2.88,.448,.149,.028)
    b.box(BONE,0,.744,2.896,.085,.085,.005,45,'z')
    b.box(GOLD,0,.744,2.899,.049,.049,.002,45,'z')
    for s in SIDES:
        for x in (.123,.333,.513,.829):
            b.box(WORN,s*x,1.099,2.389,.03,.022,.033,28)
        b.beam(IRON,(s*.663,.843,2.837),(s*.663,.976,2.608),.047)
        for x in (.595,.731):
            b.box(PINE,s*x,.864,2.822,.066,.068,.076,29)
        b.box(WORN,s*.663,.878,2.839,.194,.046,.045)
    driver_cabin(m)


def skirts(m):
    b = m.body
    colors = ((DARK,()),(OLIVE,((DARK,.39,.19),(KHAKI,.87,.54))),
              (SAND,((OLIVE,.58,.82),)),(DARK,((SAND,.27,.51),(KHAKI,.42,.63))),
              (OLIVE,((DARK,.76,.28),)),(SAGE,((OLIVE,.29,.51),(BONE,.395,.615),(GOLD,.45,.67))),
              (OLIVE,((SAGE,.32,.12),)))
    for s in SIDES:
        # 楔形翼子板上折到车肩，独立裙板间露出暗色接缝与上挂耳。
        section = [(.89,.96),(1.449,.96),(1.449,1.099),(.89,1.42)]
        b.prism(OLIVE,*[[(s*x,y,z) for x,y in section[::s]] for z in (-2.65,2.25)])
        b.box(PINE,s*1.203,.98,0,.56,.062,5.357)
        b.box(IRON,s*1.408,.938,0,.06,.298,4.925)
        for i,(tone,cuts) in enumerate(colors):
            z = (i-3)*.748
            low = .712 if i not in (0,6) else .759
            q = [(s*1.482,low+(.113 if i==0 else 0),z-.329),
                 (s*1.482,low+(.113 if i==6 else 0),z+.329),
                 (s*1.482,1.103,z+.365),(s*1.482,1.103,z-.365)]
            panel(b,q,(s*.049,0,0),tone,*cuts)
            for t in SIDES:
                b.box(WORN,s*1.489,1.055,z+t*.233,.022,.047,.047,45)
                b.box(IRON,s*1.485,.881,z+t*.281,.009,.032,.032,45)
            b.box(PINE,s*1.467,1.116,z,.06,.051,.286)
            b.box(WORN,s*1.473,1.118,z,.054,.034,.167)
            if i < 6:
                top = [(s*1.438,1.111,z-.363),(s*1.438,1.111,z+.363),
                       (s*.923,1.408,z+.363),(s*.923,1.408,z-.363)]
                panel(b,top,(s*.006,.016,0),tone,*cuts)
        # 防滑凹纹、检修侧盖与外扶手。
        for z in (-1.5,.744,1.488):
            for k in range(5):
                b.box(IRON,s*1.211,1.253,z+(k-2)*.091,.336,.018,.037,-s*30,'z')
        for z in (-.741,0):
            b.box(PINE,s*1.239,1.243,z,.066,.056,.48)
            for t in SIDES:
                b.box(WORN,s*1.24,1.224,z+t*.217,.048,.097,.046)


def rear_deck(m):
    b = m.body
    # 沉入框架的百叶、提手和偏置检修盖。
    for s in SIDES:
        b.box(IRON,s*.421,1.449,-1.934,.754,.032,.848)
        b.box(HOLE,s*.421,1.47,-1.929,.691,.021,.773)
        for i in range(10):
            b.box(SAGE if i%3==0 else OLIVE,s*.421,1.488,-2.268+i*.076,.647,.033,.052,-16)
        b.box(PINE,s*.421,1.49,-1.935,.041,.045,.819)
        for x in (.091,.751):
            b.box(WORN,s*x,1.481,-2.319,.037,.035,.037,45,'y')
        b.box(DARK,s*.521,1.381,-2.592,.442,.049,.354,18)
        b.box(KHAKI,s*.521,1.422,-2.577,.226,.045,.035)
        for t in SIDES:
            b.box(IRON,s*.521+t*.103,1.404,-2.577,.031,.061,.041)
        # 短排气管的内壁和凹进出口；尾部灯盒与双层牵引挂耳。
        b.box(PINE,s*.614,1.091,-2.799,.361,.301,.076)
        b.lathe((s*.614,1.091,-2.8),'z',-1,12,(.028,.129),(IRON,.074,.132),
                (BRONZE,.089,.116),(WORN,.089,.096),(RUBBER,.042,.091),(HOLE,.042,0))
        b.box(IRON,s*.588,.71,-2.83,.258,.154,.078)
        for x in (.501,.675):
            b.box(DARK,s*x,.736,-2.857,.062,.16,.086)
        b.box(WORN,s*.588,.719,-2.874,.213,.053,.052)
        b.box(DARK,s*1.166,1.09,-2.652,.561,.294,.257)
        b.box(BLACK,s*1.165,1.098,-2.791,.495,.202,.039)
        m.part('tail').box(RED,s*1.163,1.103,-2.823,.188,.122,.032)
        m.turn(s).box(AMBER,s*1.328,1.103,-2.823,.099,.122,.032)
        m.part('reverse').box(ICE,s*.999,1.103,-2.823,.095,.122,.032)
        for h in (1.008,1.191):
            b.box(IRON,s*1.165,h,-2.824,.526,.028,.062)
        b.box(RUBBER,s*1.186,.751,-2.65,.526,.446,.041)
        b.box(KHAKI,s*1.186,.578,-2.68,.458,.04,.023)
    b.box(BLACK,0,1.123,-2.804,.744,.278,.038)
    for i in range(4):
        b.box(OLIVE,0,1.027+.065*i,-2.833,.708,.027,.051,-21)
    plate(b,.793,-2.85,w=.462)


def headlights(m):
    b = m.body
    for s in SIDES:
        b.box(OLIVE,s*1.175,1.09,2.429,.562,.267,.477)
        b.box(DARK,s*1.179,1.181,2.286,.541,.108,.391,18)
        b.box(BLACK,s*1.169,1.087,2.671,.503,.23,.086)
        lens(m,s,s*1.073,1.098,2.716,.093)
        m.lamp(s).box(ICE,s*1.279,1.123,2.721,.161,.052,.027)
        m.turn(s).box(AMBER,s*1.279,1.04,2.721,.161,.048,.027)
        m.turn(s).box(AMBER,s*1.458,1.134,2.466,.028,.043,.143)
        for x in (.939,1.201,1.404):
            b.box(IRON,s*x,1.094,2.739,.025,.257,.046)
        for h in (.969,1.222):
            b.box(SAGE,s*1.167,h,2.671,.536,.038,.181)


def turret_shell(p):
    # 中央面收至 z=.457，让出俯仰鼓。两侧独立外扩，炮手眼前的折面直接换为玻璃。
    def ring(y,width,rear,front,corner):
        half = [(.252,.457),(corner,front),(width,front-.358),(width,rear+.372),(corner,rear)]
        return [(x,y,z) for x,z in half]+[(-x,y,z) for x,z in reversed(half)]

    rings = [ring(1.596,.863,-1.483,.527,.559),ring(1.797,1.002,-1.683,.647,.643),
             ring(2.119,1.002,-1.683,.647,.643),ring(2.432,.862,-1.571,.557,.598),
             ring(2.49,.774,-1.492,.492,.559)]
    for k,(lo,hi) in enumerate(zip(rings,rings[1:])):
        for i in range(10):
            j = (i+1)%10
            q = [lo[i],lo[j],hi[j],hi[i]]
            base = (DARK,OLIVE,SAGE,OLIVE)[k]
            if k==2 and i in (0,1,7,8):
                p.face('589bad63',*q)
                p.beam(BLACK,lo[i],lo[j],.044)
                p.beam(IRON,hi[i],hi[j],.039)
                p.beam(PINE,lo[i],hi[i],.034)
                if i in (1,8):
                    p.beam(PINE,lo[j],hi[j],.034)
            elif k==2 and i in (2,6):
                # 侧观察窗只占前段，后段为叠色肩甲。
                side = 1 if i==2 else -1
                a,b,c,d = q if side>0 else (q[1],q[0],q[3],q[2])
                f,g = lerp(a,b,.307),lerp(d,c,.307)
                p.face('47748c84',a,f,g,d,normal=(side,0,0))
                p.beam(BLACK,f,g,.038)
                paint(p,[f,b,c,g],(side,0,0),DARK,(OLIVE,.44,.21),(SAND,.72,.61))
            elif i in (1,7) and k==1:
                paint(p,q,(1 if i==1 else -1,0,1),SAGE,(OLIVE,.29,.48),(KHAKI,.56,.73))
            elif k in (0,3) and i in (0,8):
                p.face(base,q[0],q[1],q[2])
                p.face(base,q[0],q[2],q[3])
            else:
                p.face(base,*q)
    for i,a in enumerate(rings[-1]):
        p.face(SAGE if i in (2,3,7) else OLIVE,a,rings[-1][(i+1)%10],(0,2.49,-.32))
    # 底面由外壳收至回转支座内沿，保留中间的座椅井。
    def inner(v):
        x,_,z = sub(v,TURRET)
        k = .797/hypot(x,z)
        return (x*k,1.522,z*k-.32)

    for i,a in enumerate(rings[0]):
        b = rings[0][i-1]
        p.face(PINE,b,inner(b),inner(a),normal=(0,-1,0))
        p.face(PINE,b,inner(a),a,normal=(0,-1,0))
    p.lathe(TURRET,'y',1,24,(0,.933),(BLACK,.036,.933),(DARK,.081,.897))


def turret_fittings(p):
    for s in SIDES:
        # 两只护耳不跨过中心，后方是带斜切迷彩、锁扣和星轨徽章的侧箱。
        p.box(DARK,s*.287,2.01,.59,.096,.424,.327)
        p.lathe((s*.319,2.01,.74),'x',s,12,(0,.164),(OLIVE,.044,.151),
                (KHAKI,.055,.125),(PINE,.055,.081),(WORN,.061,0))
        q = [(s*1.071,1.763,-1.216),(s*1.071,1.763,.136),
             (s*1.071,2.096,.196),(s*1.071,2.096,-1.277)]
        panel(p,q,(s*.101,0,0),DARK,(OLIVE,.217,.14),(SAND,.424,.345),(KHAKI,.51,.425),
              (DARK,.734,.631),(BONE,.787,.684),(GOLD,.815,.712))
        p.box(PINE,s*1.036,2.102,-.537,.111,.031,1.458)
        for z in (-1.147,.057):
            p.box(IRON,s*1.081,2.032,z,.033,.131,.074)
            p.box(WORN,s*1.098,2.008,z,.019,.058,.057)
            p.box(WORN,s*1.08,1.825,z,.026,.044,.044,45)
        for z in (-1.02,-.402):
            p.box(WORN,s*.989,2.257,z,.131,.034,.04)
        p.box(IRON,s*1.053,2.257,-.711,.036,.039,.648)
        # 四芒星和两翼标识只用顶点色。
        for size,x,tone in ((.115,1.075,BONE),(.069,1.078,GOLD),(.03,1.081,PINE)):
            p.face(tone,*[(s*x,1.917+dy*size,-.366+dz*size) for dy,dz in ((1,0),(0,1),(-1,0),(0,-1))],
                   normal=(s,0,0))
        for t in SIDES:
            p.face(BONE,*[(s*1.075,1.917+y,-.366+t*z) for y,z in ((0,.129),(.038,.091),(.038,.23),(0,.179))],
                   normal=(s,0,0))
        p.box(PINE,s*.338,1.96,-1.705,.565,.251,.072)
        p.box(OLIVE,s*.338,1.959,-1.748,.521,.202,.026)
        p.box(KHAKI,s*.339,1.959,-1.766,.059,.239,.019)
        p.box(IRON,s*.35,2.219,-1.689,.386,.036,.13,-19)
    # 炮塔舱盖：双层止口、铰链、另一侧的蓝绿观察头和防护栏。
    p.lathe((-.42,2.49,-.32),'y',1,16,(-.003,.349),(PINE,.034,.344),(WORN,.04,.321),
            (DARK,.04,.299),(SAGE,.082,.266),(OLIVE,.082,0))
    for x in (-.559,-.281):
        p.box(IRON,x,2.545,-.605,.101,.083,.152)
        p.box(WORN,x,2.562,-.655,.138,.061,.058)
        p.box(PINE,x,2.591,-.327,.042,.069,.05)
    p.box(WORN,-.42,2.614,-.327,.316,.032,.045)
    p.box(GOLD,-.42,2.576,-.198,.198,.009,.06)
    p.box(DARK,.397,2.518,-.071,.418,.093,.258)
    p.box(PINE,.397,2.554,.027,.358,.141,.102)
    p.box('358c9c',.397,2.562,.083,.296,.076,.017)
    p.box(MINT,.397,2.584,.094,.264,.012,.008)
    for x in (.216,.578):
        p.box(SAGE,x,2.557,.064,.044,.128,.138)
    p.box(IRON,.397,2.613,.073,.418,.034,.164)
    p.box(DARK,.351,2.498,-.875,.455,.027,.56)
    for k in range(5):
        p.box(WORN if k==0 else SAGE,.351,2.518,-1.045+k*.088,.359,.024,.04)


def gunner_cabin(m,p):
    # 座椅、踏板、控制台和双操纵柄都在回转内圈；观察缝从仪表上方穿出。
    seat(m,1,GUNNER,.718)
    p.box(IRON,-.355,.697,-.218,.56,.042,.743)
    p.box(PINE,-.42,1.841,.366,.433,.371,.177)
    p.box(IRON,-.42,1.947,.262,.392,.217,.054)
    p.box(HOLE,-.42,1.953,.229,.329,.158,.021)
    for j in range(6):
        p.box(AMBER if j==4 else MINT,-.545+.05*j,1.905,.215,.033,.014,.012)
    p.box('28737b',-.42,1.979,.215,.226,.079,.008)
    p.box(MINT,-.42,1.978,.208,.107,.006,.007)
    p.box(MINT,-.42,1.978,.208,.006,.054,.008)
    for s in SIDES:
        x = -.42+s*.218
        p.beam(IRON,(x,1.693,.341),(x,1.805,.099),.054)
        p.box(BLACK,x,1.839,.087,.077,.158,.082,-15)
        p.box(RED if s>0 else GOLD,x,1.906,.053,.041,.035,.032,-15)


def gun(p):
    # 圆弧俯仰鼓与八面护套。两道浅色识别带跨过收细段，前端保留中空轮廓。
    p.lathe(GUN,'x',1,16,(-.238,0),(IRON,-.238,.238),(PINE,.238,.238),(IRON,.238,0))
    p.loft(OLIVE,(.811,.212,1.807,2.213,.067,.071),(1.059,.217,1.799,2.221,.066,.071),
           (1.296,.162,1.854,2.166,.054,.054))
    for s in SIDES:
        p.box(WORN,s*.219,2.013,.998,.018,.086,.086,45)
    p.lathe((0,2.01,0),'z',1,12,(1.279,.149),(PINE,1.374,.154),(SAGE,1.407,.134),
            (OLIVE,1.655,.12),(IRON,1.67,.108),(KHAKI,1.738,.106),(DARK,1.758,.096),
            (OLIVE,2.94,.091),(PINE,2.965,.11),(SAGE,3.071,.109),(DARK,3.095,.087),
            (IRON,3.744,.084),(BONE,3.848,.084),(GOLD,3.891,.084),(IRON,4.261,.084),
            (PINE,4.297,.116),(OLIVE,4.383,.117),(BLACK,4.399,.077),(RUBBER,4.775,.077))
    # 棱角形制退器，两侧留出两排通槽；外圈、倒角和内孔的端面都围绕 (0,2.01,4.87)。
    for z,end in ((4.376,4.454),(4.57,4.632),(4.754,4.846)):
        p.lathe((0,2.01,0),'z',1,8,(z,.075),(DARK,z,.157),(IRON,end,.157),
                (WORN if end>4.8 else BLACK,end+.024,.124),(PINE,end+.024,.072))
    for s in SIDES:
        p.box(OLIVE,0,2.01+s*.107,4.611,.191,.064,.44)
        p.box(KHAKI,0,2.01+s*.144,4.61,.149,.012,.349)
    p.lathe((0,2.01,0),'z',1,8,(4.87,.072),(RUBBER,4.737,.071),(HOLE,4.737,0))


def build():
    m = Model()
    running_gear(m)
    chassis(m)
    skirts(m)
    rear_deck(m)
    headlights(m)
    turret = m.part('turret',TURRET)
    turret_shell(turret)
    turret_fittings(turret)
    gunner_cabin(m,turret)
    gun(m.part('gun',GUN))
    return m


def dot(a,b):
    return a[0]*b[0]+a[1]*b[1]+a[2]*b[2]


def visibility(faces,eye,glass,yaws,pitches):
    # 用游戏相同的对角线拆面。射线须穿过指定透明面，继续向前直到模型之外也不能命中实心面。
    triangles = []
    for name,alpha,quad in faces:
        xx,yy,zz = zip(*quad)
        assert any(min(axis)>v+100 or max(axis)<v-100 for axis,v in zip((xx,yy,zz),eye)), (eye,name,quad)
        if max(zz)<=eye[2]:
            continue
        a,b,c,d = [sub(pt,eye) for pt in quad]
        for u,v in ((b,c),(c,d)):
            if u!=v:
                n = cross(sub(u,a),sub(v,a))
                triangles.append((name,alpha,n,dot(n,a),cross(a,u),cross(u,v),cross(v,a)))
    for yaw in yaws:
        for pitch in pitches:
            ray = (tan(radians(yaw)),tan(radians(pitch))/cos(radians(yaw)),1)
            hits = []
            for name,alpha,n,num,e,f,g in triangles:
                den = dot(n,ray)
                if den*num<=0:
                    continue
                a,b,c = dot(e,ray),dot(f,ray),dot(g,ray)
                if min(a,b,c)>=0 or max(a,b,c)<=0:
                    hits.append((name,alpha,round(eye[2]+num/den,1)))
            assert hits and all(name==glass and alpha<255 for name,alpha,z in hits), (eye,yaw,pitch,hits)
            if yaw==pitch==0:
                center = hits[0]
    print('眼点',eye,'正前方仅穿过',center,len(yaws)*len(pitches),'条视线畅通')


def clearance(hull,barrel):
    # 径向包络与偏航无关。对每个俯仰角，检查各面均在甲板上方、车外或斜包络上方。
    slope = tan(radians(12))
    radius = max(hypot(x,z+320) for x,y,z in hull)
    ceiling = max(y+slope*(hypot(x,z+320)-1060) for x,y,z in hull)
    for angle in range(-12,31):
        c,s = cos(radians(angle)),sin(radians(angle))
        for q in barrel:
            yz = [(2010+(y-2010)*c+(z-740)*s,740+(z-740)*c-(y-2010)*s) for x,y,z in q]
            assert min(z for y,z in yz)>498 and max(abs(x) for x,y,z in q)<=238
            assert (min(y for y,z in yz)>1520 or min(z+320 for y,z in yz)>radius or
                    min(y+slope*(z-740) for y,z in yz)>ceiling), (angle,q)


def verify(data):
    expected = dict.fromkeys(('body','windscreen','left','right','tail','turnL','turnR','reverse'),(0,0,0))
    expected.update(turret=TURRET,gun=GUN,seat0=DRIVER,seat1=GUNNER,steering=(.5,.97,1.94),
                    needle0=(.402,.978,2.047),needle1=(.598,.978,2.047),
                    trackL=(1.205,.47,0),trackR=(-1.205,.47,0))
    for i in range(10):
        expected['wheel'+str(i)] = (SIDES[i%2]*1.205,.47,AXLES[i//2])
    assert set(data)==set(expected), set(data)^set(expected)
    seen,faces,points,screens = set(),[],{},[]
    for name,group in data.items():
        assert set(group)=={'pivot','faces'} and tuple(group['pivot'])==expected[name] and group['faces']
        points[name] = set()
        for f in group['faces']:
            assert len(f)==14 and all(type(v) is int for v in f)
            assert 0<=f[0]<=0xffffffff and f[0]&255 and f[1] in (0,3,5)
            q = tuple(zip(f[2::3],f[3::3],f[4::3]))
            a,b,c,d = q
            n = cross(sub(b,a),sub(c,a))
            # 毫米量化后前三点必须能求法线，另一半三角形不能翻面。
            assert any(n) and (c==d or dot(n,cross(sub(c,a),sub(d,a)))>0), (name,f)
            assert tuple(sorted(q)) not in seen, (name,f)
            seen.add(tuple(sorted(q)))
            if f[1]:
                assert name=='body' and n[2]<0 and a[1]==b[1]<c[1]==d[1]
                if f[1]==5:
                    screens.append(lerp(a,c,.5))
            if name=='turret':
                # 炮盾摆动槽：两侧护耳内沿与活动鼓之间保留间隙。
                xx,yy,zz = zip(*q)
                assert min(xx)>238 or max(xx)<-238 or max(zz)<=498 or max(yy)<1610, q
            points[name].update(q)
            faces.append((name,f[0]&255,q))
        xx,yy,zz = zip(*points[name])
        if name.startswith('wheel'):
            x,y,z = scale(expected[name],1000)
            assert (min(yy),max(yy),min(zz),max(zz))==(66,874,z-404,z+404)
            assert max(hypot(v-y,w-z) for v,w in zip(yy,zz))<405
        if name.startswith('track'):
            assert (min(yy),max(yy),min(zz),max(zz))==(0,940,-2565,2565)
            assert (min(xx)+max(xx))/2==(1205 if name=='trackL' else -1205)
            assert len(group['faces'])==58*12
        if name.startswith('seat'):
            center = scale(expected[name],1000)
            assert any(lerp(q[0],q[2],.5)==center and all(v[1]==center[1] for v in q)
                       for key,_,q in faces if key==name)
    assert screens==[(0,1030,2110)]
    hull = {v for name,pts in points.items() if name not in ('gun','turret','seat1') for v in pts}
    bounds = tuple((min(a),max(a)) for a in zip(*hull))
    assert bounds==((-1500,1500),(0,1520),(-2900,2900)), bounds
    assert max(y for x,y,z in points['turret'])==2630
    assert max(hypot(x,z+320) for x,y,z in points['seat1']|points['turret'] if y<1520)<800
    assert max(z for x,y,z in points['gun'])==4870
    lip = [(x,y) for x,y,z in points['gun'] if z==4870]
    assert len(lip)==16 and all((-x,4020-y) in lip and hypot(x,y-2010)>=71 for x,y in lip)
    clearance(hull,[q for name,_,q in faces if name=='gun'])
    visibility(faces,(500,1300,1560),'windscreen',range(-18,19,3),range(-8,9,2))
    # 炮手偏右就坐，向左下看会自然看到车外炮管；这里验证贯通至车外的前方扇区。
    visibility(faces,(-420,2290,-320),'turret',range(-8,3,2),range(-6,7,2))
    print(len(data),'组',len(seen),'面，车体边界（毫米）',bounds,'顶高 2630，炮口 (0,2010,4870)')


def main():
    groups = ['"'+name+'":'+json.dumps(vars(p),separators=(',',':')) for name,p in build().parts.items()]
    raw = ('{\n'+',\n'.join(groups)+'\n}\n').encode('utf-8')
    verify(json.loads(raw))
    path = OUT / 'tank.json'
    if not path.exists() or path.read_bytes()!=raw:
        path.write_bytes(raw)


if __name__ == '__main__':
    main()
