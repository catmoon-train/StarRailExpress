"""在主仓执行 python -X utf8 -B tools/road_mech_models.py，生成凌霄和磐岳。

装配基准为站姿。桥舱和轮眉在锁车坐标中放样再逆装回机体，翼、喷管、武器在各自
关节坐标内制作。所有镜像同时反转绕序；最终交给 MechRig 的是同一套实体部件。
"""

import json
from math import cos, pi, radians, sin, tau

from road_vehicle_models import (ALLOY, BLACK, CHROME, HOLE, OUT, RUBBER, SIDES, STEEL,
                                 Model, Part, add, cross, lerp, scale, sub)


NIGHT, INK, IRON, MACHINE = '090f19', '141f2d', '3c4c61', '667b91'
COPPER, RED = 'd87a3c', 'ff3048'
CYAN, GOLD, HOT, ICE = '41f9ff', 'ffb72f', 'fff8b1', 'e5ffff'
GLOW = {int(c + 'ff', 16) for c in (CYAN, GOLD, HOT, ICE, RED, '12cde8', 'ff7113')}
ZERO = (0, 0, 0)


class Finish:
    def __init__(self, aerial):
        self.air = aerial
        if aerial:
            self.hull, self.face, self.edge = 'd9e7f3', 'fafcff', '94b1cb'
            self.dark, self.mid, self.accent = '102447', '22477e', 'ff6927'
            self.lamp, self.hot, self.strip = CYAN, ICE, '12cde8'
        else:
            self.hull, self.face, self.edge = '47505c', '687381', '303947'
            self.dark, self.mid, self.accent = '252936', 'bc5015', 'ff991d'
            self.lamp, self.hot, self.strip = GOLD, HOT, 'ff7113'


def local():
    return Part(ZERO)


def install(dst, src, pivot=ZERO, source=ZERO, rx=0, rz=0, side=1):
    """先绕局部 X，再绕 Z，最后沿机体正中镜像；含三角扇的第四个重复顶点。"""
    c, s = cos(radians(rx)), sin(radians(rx))
    u, v = cos(radians(rz)), sin(radians(rz))

    def point(x, y, z):
        x, y, z = sub((x, y, z), scale(source, 1000))
        y, z = y*c-z*s, y*s+z*c
        x, y, z = add((x*u-y*v, x*v+y*u, z), scale(pivot, 1000))
        return round(x*side), round(y), round(z)

    for color, row, *coords in src.faces:
        q = [point(*coords[i:i+3]) for i in range(0, 12, 3)]
        if side < 0:
            q = [q[2], q[1], q[0], q[0]] if q[2] == q[3] else q[::-1]
        dst.faces.append([color, row, *(x for a in q for x in a)])


def pair(m, key, pivot, src, source=None, rx=0, rz=0, start=0):
    for i, s in enumerate(SIDES):
        name = key.format(i + start)
        part = m.part(name, (pivot[0]*s, *pivot[1:]))
        install(part, src, pivot, source if source is not None else pivot, rx, rz, s)


def twins(dst, src):
    for s in SIDES:
        install(dst, src, side=s)


def skin(p, color, pts, normal):
    if len(pts) <= 4:
        p.face(color, *pts, normal=normal)
    else:
        for i in range(1, len(pts)-1):
            p.face(color, pts[0], pts[i], pts[i+1], normal=normal)


def plate(p, color, pts, out, rim=IRON):
    """斜切薄板：正反面、厚度、压暗的侧边。"""
    q = [sub(a, out) for a in pts]
    skin(p, color, pts, out)
    skin(p, rim, q, scale(out, -1))
    for i in range(len(q)):
        p.face(rim, pts[i-1], pts[i], q[i], q[i-1], normal=sub(pts[i], pts[i-2]))


def mask(p, color, z, depth, *xy, rim=IRON):
    pts = [(x, y, z) for x, y in xy]
    if depth:
        plate(p, color, pts, (0, 0, depth), rim)
    else:
        skin(p, color, pts, (0, 0, 1))


def shell(p, color, edge, *rings):
    """上下可偏心的多截面铠壳。各站为高度、中心 X/Z、半宽、半深和切角。"""
    prev = None
    for y, x, z, w, h, d in rings:
        assert 0 < d < min(w, h)
        q = [(x+a, y, z+b) for a, b in ((-w+d,h), (w-d,h), (w,h-d), (w,-h+d),
                                         (w-d,-h), (-w+d,-h), (-w,-h+d), (-w,h-d))]
        if prev:
            for i in range(8):
                p.face(edge if not i % 2 else color, prev[i-1], prev[i], q[i], q[i-1])
        else:
            skin(p, edge, q, (0, -1, 0))
        prev = q
    skin(p, color, prev, (0, 1, 0))


def piston(p, a, b, r):
    for u, v, w, color in ((0,.47,1,IRON),(.47,.56,1.16,COPPER),(.56,.91,.65,CHROME),(.91,1,1,INK)):
        p.beam(color, lerp(a,b,u), lerp(a,b,v), r*w)


def pivot_cap(p, c, center, r):
    p.lathe(center, 'x', 1, 10, (-.066,r), (INK,0,r), (MACHINE,.027,.83*r),
            (c.dark,.032,.64*r), (c.accent,.046,.47*r), (IRON,.046,0))
    p.box(CHROME, center[0]+.048, center[1], center[2], .009, .47*r, .052*r, 38)


def emblem(p, c, x, y, z, w):
    # 凌霄是断开的燕翅，磐岳是并排的山脊和点阵。
    for s in SIDES:
        q = ((.03,-.55),(.9,.23),(1,.51),(.03,-.06)) if c.air else ((.04,.6),(.91,-.26),(.91,-.62),(.04,.17))
        mask(p, c.accent, z, 0, *((x+s*u*w,y+v*w) for u,v in q))
    p.box(c.hot, x, y+(.24 if c.air else -.26)*w, z, .23*w, .23*w, .004, 45, 'z')


def helmet(m, c):
    p = m.part('head', (0,5,0))
    a = c.air
    shell(p, c.dark, INK, (4.635,0,.061,.22,.235,.09), (4.90,0,.045,.361,.329,.105),
          (5.20,0,0,.36,.327,.11), (5.405,0,-.046,.254,.209,.105))
    shell(p, c.hull, c.edge, (5.097,0,-.01,.389,.36,.13), (5.272,0,-.033,.375,.332,.125),
          (5.445 if a else 5.416,0,-.066,.235,.221,.101))
    # 内凹光学槽、下颌、腮板、后脑导风鳍。
    mask(p, NIGHT, .399, .137, (-.341,5.18),(.341,5.18),(.254,4.885),(-.254,4.885))
    q = local()
    q.lathe((.34,5.015,-.06), 'x', 1, 10, (-.1,.163), (IRON,.05,.182), (c.face,.102,.151),
            (c.dark,.112,.102), (c.strip,.113,.087), (MACHINE,.118,0))
    mask(q,c.hull,.402,.201,(.151,4.832),(.282,5.028),(.368,5.038),(.396,4.743),(.259,4.686),rim=c.edge)
    mask(q,c.mid,.407,0,(.262,4.81),(.354,4.96),(.37,4.889),(.274,4.759))
    q.beam(c.edge,(.31,5.05,-.25),(.302,4.678,-.382),.105,.129)
    for i in range(3):
        q.box(INK,.328,4.786+i*.037,.408,.07,.014,.012,-19,'z')
    if a:
        # 游隼面甲：双折线目镜、前压眉梁和两片向后卷取的耳羽。
        mask(q,c.lamp,.411,0,(.024,5.032),(.309,5.115),(.237,5.013),(.071,4.985))
        mask(q,c.hot,.413,0,(.075,5.018),(.231,5.07),(.165,5.024))
        mask(q,c.face,.432,.131,(0,5.058),(.343,5.146),(.31,5.245),(.066,5.277),rim=c.edge)
        plate(q,c.face,[(.285,5.075,.201),(.393,5.165,.19),(.579,5.553,-.435),(.42,5.422,-.403)],
              (.055,.008,.01),c.mid)
        q.beam(c.accent,(.42,5.205,.125),(.552,5.506,-.361),.04,.045)
        q.beam(c.mid,(.379,5.021,.101),(.574,5.24,-.515),.065,.062)
        mask(q,c.face,.464,.115,(0,4.783),(.168,4.866),(.182,4.972),(0,4.939),rim=c.edge)
        q.beam(IRON,(.043,4.824,.469),(.154,4.901,.469),.017)
        shell(p,c.mid,c.dark,(5.122,0,.29,.081,.151,.035),(5.386,0,.068,.079,.234,.024),
              (5.6,0,-.158,.027,.119,.011))
        mask(p,c.strip,.46,.08,(0,5.133),(.041,5.209),(0,5.302),(-.041,5.209))
        mask(p,c.accent,.488,.105,(-.053,4.846),(.053,4.846),(.04,4.707),(-.04,4.707))
    else:
        # 盾式眉甲与偏置三目测距器；下颌是分段陶瓷呼吸栅。
        mask(q,c.accent,.454,.16,(0,5.15),(.368,5.189),(.354,5.316),(0,5.342),rim=c.mid)
        mask(q,c.lamp,.417,0,(.071,4.986),(.312,5.053),(.312,5.119),(.071,5.076))
        q.box(c.hull,.449,5.23,-.089,.124,.495,.168,-12)
        q.box(c.accent,.449,5.491,-.144,.09,.158,.104,-12)
        q.box(c.hot,.449,5.568,-.162,.072,.044,.084,-12)
        q.box(c.dark,.142,5.426,-.062,.131,.103,.342)
        q.box(c.lamp,.142,5.425,.113,.074,.043,.014)
        mask(p,INK,.472,.114,(-.18,4.957),(.18,4.957),(.128,4.702),(-.128,4.702))
        for i in range(3):
            p.box(c.face,0,4.756+i*.058,.475,.215+.029*i,.028,.042)
        for x,y,r in ((0,5.049,.115),(-.259,5.078,.053),(-.154,5.054,.038)):
            p.lathe((x,y,.417),'z',1,10,(-.056,r),(IRON,.031,r),(c.mid,.058,.79*r),
                    (c.lamp,.064,.65*r),(c.hot,.071,0))
    twins(p,q)


def torso(m, c):
    p = m.body
    p.pivot = (0,4,0)
    a = c.air
    shell(p,c.dark,IRON,(3.405,0,.037,.542,.339,.14),(3.83,0,.065,.846,.454,.17),
          (4.315,0,.045,.995,.453,.219),(4.568,0,-.018,.7,.376,.13))
    p.lathe((0,4.491,0),'y',1,12,(0,.375),(STEEL,.113,.328),(INK,.207,.307),(MACHINE,.277,.253))
    # 斜切锁骨横跨左右，外肩留出独立悬挂的轮井。胸口从最深的散热器向外逐层包覆。
    q = local()
    q.box(IRON,.861,4.1,0,.266,.381,.443)
    q.beam(c.hull,(.283,4.444,.37),(.632,4.672,-.136),.141,.202)
    q.beam(c.accent,(.385,4.492,.339),(.529,4.595,.11),.043,.054)
    plate(q,c.hull,[(.176,4.282,.678),(.804,4.503,.521),(1.041,4.305,.341),(.327,4.054,.735)],
          (0,.046,.206),c.edge)
    plate(q,c.face if a else c.accent,[(.173,4.282,.683),(.803,4.505,.526),(.768,4.567,.455),(.288,4.452,.557)],
          (0,.052,.084),c.mid)
    q.beam(c.mid if a else NIGHT,(.34,4.083,.735),(.939,4.308,.436),.056,.068)
    q.beam(c.lamp,(.356,4.089,.768),(.807,4.257,.545),.022,.038)
    mask(q,NIGHT,.548,.201,(.474,3.655),(.872,3.806),(.931,4.151),(.458,4.044))
    for i in range(4):
        q.box(c.edge if a else MACHINE,.696,3.782+i*.073,.555,.337,.034,.081,14,'z')
    if a:
        plate(q,c.mid,[(.159,3.768,.653),(.431,3.91,.60),(.872,3.797,.533),(.384,3.469,.49)],
              (0,-.037,.155),c.dark)
        q.beam(c.hull,(.224,3.617,.59),(.743,3.712,.54),.077)
        mask(q,c.accent,.591,.049,(.731,3.761),(.821,3.795),(.873,4.022),(.79,3.994))
    else:
        mask(q,c.hull,.617,.24,(.267,3.482),(.763,3.597),(.938,3.826),(.379,3.76),rim=c.edge)
        mask(q,c.accent,.623,0,(.318,3.534),(.414,3.555),(.525,3.738),(.419,3.729))
        mask(q,c.hull,.595,.239,(.831,3.79),(1.021,3.922),(.987,4.274),(.89,4.139))
        q.box(c.lamp,.938,4.037,.609,.067,.157,.031,-8,'z')
        for i in range(3):
            q.box(ALLOY,.58+i*.071,3.663,.626,.033,.047,.019,25,'z')
    # 后甲锁至扩散器；尾部灯带在直立时是双侧锁骨定位灯。
    q.box(c.dark,.57,4.581,-.088,.656,.239,.55)
    q.box(c.hull,.642,4.689,-.031,.557,.169,.392,13,'z')
    q.box(RED,.692,4.814,-.036,.401,.026,.065,13,'z')
    twins(p,q)
    if a:
        mask(p,c.dark,.713,.236,(0,3.485),(.32,3.949),(.245,4.31),(-.245,4.31),(-.32,3.949))
        mask(p,c.face,.754,.097,(0,3.606),(.264,4.105),(0,4.257),(-.264,4.105),rim=c.edge)
        mask(p,c.mid,.764,0,(0,3.678),(.194,4.084),(-.194,4.084))
        mask(p,c.strip,.768,0,(0,3.761),(.127,4.064),(-.127,4.064))
        mask(p,c.hot,.771,0,(0,3.857),(.079,4.038),(-.079,4.038))
        emblem(p,c,0,4.147,.765,.094)
    else:
        p.lathe((0,3.966,.488),'z',1,12,(0,.412),(c.edge,.155,.41),(c.hull,.241,.353),
                (c.accent,.252,.281),(NIGHT,.217,.219),(c.lamp,.22,.164),(c.hot,.231,0))
        for s in SIDES:
            p.box(IRON,s*.275,3.963,.752,.076,.269,.058)
        p.box(c.face,0,3.556,.641,.505,.158,.073)
        emblem(p,c,0,3.556,.682,.11)
    p = m.part('waist',(0,3.2,0))
    shell(p,INK,IRON,(2.828,0,0,.395,.245,.086),(3.572,0,0,.52,.35,.16))
    for i in range(3):
        p.box(c.mid if i==1 else c.hull,0,3.014+i*.152,.285+.033*i,.77+.062*i,.117,.19,-11)
    for s in SIDES:
        piston(p,(s*.409,2.941,.223),(s*.638,3.549,.295),.097)
        piston(p,(s*.497,2.938,-.095),(s*.63,3.565,-.166),.132)
    p = m.part('hip',(0,2.62,0))
    shell(p,c.dark,IRON,(2.256,0,0,.295,.258,.091),(2.62,0,0,.772,.366,.147),
          (2.916,0,0,.681,.319,.089))
    p.box(c.hull,0,2.773,.316,1.118,.129,.125)
    mask(p,c.mid,.443,.247,(-.229,2.816),(.229,2.816),(.13,2.301),(-.13,2.301))
    mask(p,c.hull,.459,.063,(-.167,2.725),(.167,2.725),(.094,2.464),(-.094,2.464))
    p.box(c.lamp,0,2.665,.472,.197,.04,.037)
    q = local()
    mask(q,c.hull,.543,.195,(.269,2.721),(.673,2.765),(.86,2.21),(.398,2.098),(.225,2.25),rim=c.edge)
    mask(q,c.dark,.552,.024,(.251,2.394),(.751,2.571),(.79,2.433),(.277,2.287))
    mask(q,c.accent,.557,0,(.28,2.337),(.525,2.42),(.507,2.371),(.298,2.305))
    q.box(c.edge,.49,2.685,.553,.251,.041,.042,6,'z')
    pair(m,'skirt{}',(.48,2.7,.405),q)
    # 背部的两条脊梁落入轮距内，构成车底护板和前后舱之间的承力件。
    p = m.part('frame',(0,3.38,-.356))
    mask(p,INK,-.292,.134,(-.707,2.061),(.707,2.061),(.868,2.76),(.868,4.292),
         (.604,4.646),(-.604,4.646),(-.868,4.292),(-.868,2.76))
    for s in SIDES:
        p.box(IRON,s*.614,3.346,-.433,.107,2.489,.082)
        p.box(c.edge,s*.511,3.331,-.45,.052,2.067,.051)
        for i in range(3):
            p.beam(STEEL,(s*.602,2.369+.758*i,-.451),(s*.036,2.744+.758*i,-.451),.067)


def legs(m, c):
    p = local()
    a = c.air
    w = .297 if a else .353
    shell(p,c.edge,IRON,(1.548,.5,.177,.213,.224,.076),(2.092,.5,.064,w,.278,.105),
          (2.588,.5,.013,w-.01,.271,.106))
    shell(p,c.hull,c.edge,(1.762,.5,.209,w-.046,.207,.08),(2.035,.5,.188,w+.025,.258,.073),
          (2.385,.5,.126,w+.008,.243,.082))
    mask(p,c.mid,.454,.095,(.331,1.903),(.661,1.903),(.609,1.839),(.37,1.839))
    for i in range(2):
        p.box(IRON,.5,1.972+i*.054,.449,.357,.019,.029)
    piston(p,(.267,1.532,.04),(.239,2.303,-.162),.084)
    piston(p,(.709,1.553,.014),(.76,2.388,-.185),.112)
    pivot_cap(p,c,(.821,2.534,.016),.206)
    pair(m,'thigh{}',(.5,2.62,0),p)

    p = local()
    p.lathe((.5,1.52,.19),'x',1,10,(-.32,0),(IRON,-.32,.192),(INK,.311,.216),(MACHINE,.316,0))
    pivot_cap(p,c,(.806,1.52,.19),.236)
    shell(p,c.dark,IRON,(.365,.5,.029,.238,.22,.081),(.948,.5,.036,w,.25,.083),
          (1.478,.5,.162,.271,.291,.097))
    piston(p,(.336,.426,-.11),(.321,1.394,-.166),.087)
    piston(p,(.524,.48,-.188),(.554,1.405,-.123),.103)
    # 膝盾和胫骨装甲拉平后成为分体引擎盖。中线压出导流槽，两侧与轮眉交叠。
    shell(p,c.hull,c.edge,(.379,.491,.242,.321,.198,.087),(.889,.476,.263,.391,.245,.085),
          (1.282,.493,.293,.366,.286,.089))
    plate(p,c.face if a else c.hull,[(.042,.235,.441),(.872,.338,.483),(.928,1.336,.68),(.017,1.35,.62)],
          (0,0,.146),c.edge)
    plate(p,c.mid if a else c.edge,[(.042,.238,.445),(.17,.386,.483),(.291,1.339,.65),(.015,1.339,.631)],
          (0,0,.029),c.dark)
    p.beam(c.strip,(.161,.446,.505),(.255,1.245,.651),.021,.033)
    plate(p,c.dark,[(0,.24,.407),(.122,.271,.419),(.097,1.373,.607),(0,1.377,.601)],(0,0,.067))
    p.beam(c.edge,(.638,.443,.511),(.819,1.264,.686),.019,.047)
    if a:
        mask(p,c.dark,.684,.253,(.231,1.544),(.471,1.72),(.783,1.521),(.514,1.044),(.287,1.205))
        mask(p,c.hull,.728,.073,(.26,1.53),(.47,1.701),(.748,1.51),(.494,1.235),rim=c.edge)
        mask(p,c.accent,.735,0,(.34,1.483),(.605,1.41),(.495,1.301))
        mask(p,c.lamp,.689,0,(.436,1.219),(.605,1.32),(.518,1.139))
    else:
        mask(p,c.edge,.719,.329,(.152,1.539),(.247,1.707),(.774,1.707),(.897,1.523),(.758,1.118),(.26,1.118))
        mask(p,c.accent,.753,.045,(.22,1.524),(.293,1.638),(.731,1.638),(.805,1.524),(.736,1.335),(.269,1.335))
        p.box(c.dark,.508,1.233,.725,.424,.12,.046)
        p.box(c.lamp,.508,1.233,.751,.344,.038,.012)
        for i in range(4):
            p.box(INK,.378+i*.093,1.475,.757,.051,.133,.01,21,'z')
        for i in range(3):
            p.box(c.accent,.526,.682+i*.093,.566+i*.019,.321,.046,.039,-11)
    pair(m,'shin{}',(.5,1.52,.19),p)

    # 脚底分跟、掌、趾三段，前缘就是车首分流唇和进气格栅。
    p = local()
    p.box(INK,.5,.121,.079,.696,.153,.871)
    for z, length, width in ((-.241,.248,.728),(.143,.356,.795),(.506,.31,.865)):
        p.box(RUBBER,.5,.053,z,width,.106,length)
        p.box(c.mid,.5,.119,z,width+.019,.046,length)
    p.box(IRON,.499,.277,-.172,.684,.288,.421)
    p.box(c.hull,.502,.252,-.349,.689,.229,.134)
    pivot_cap(p,c,(.803,.42,0),.153)
    shell(p,c.dark,IRON,(.121,.489,.35,.428,.298,.057),(.269,.498,.357,.412,.285,.074),
          (.463,.5,.117,.308,.172,.06))
    mask(p,c.hull,.648,.17,(.035,.137),(.955,.137),(.872,.349),(.157,.359),rim=c.edge)
    mask(p,NIGHT,.658,.038,(.059,.153),(.776,.153),(.704,.316),(.159,.328))
    for i in range(3):
        p.box(IRON,.411,.185+.045*i,.662,.64-.057*i,.015,.024)
    p.box(c.dark,.475,.082,.622,.928,.096,.156)
    p.box(c.accent,.462,.137,.686,.802,.024,.021)
    p.box(c.lamp,.814,.256,.656,.106,.037,.023)
    mask(p,c.dark,.64,.193,(0,.058),(.096,.058),(.168,.267),(.128,.359),(0,.381))
    p.box(c.mid,.059,.191,.659,.117,.062,.061)
    plate(p,c.hull,[(.102,.311,.651),(.884,.319,.654),(.812,.533,.193),(.16,.543,.196)],
          (0,.084,.041),c.edge)
    p.beam(c.mid,(.319,.348,.606),(.389,.534,.222),.028,.072)
    pair(m,'foot{}',(.5,.42,0),p)


def arms(m,c):
    p = local()
    p.box(INK,1.36,3.739,-.047,.358,.839,.354)
    shell(p,c.mid,c.dark,(3.465,1.36,-.04,.213,.191,.081),(3.734,1.36,-.023,.253,.268,.082),
          (4.153,1.36,0,.262,.24,.078))
    piston(p,(1.196,3.34,.032),(1.19,3.94,.179),.084)
    piston(p,(1.56,3.34,.048),(1.571,3.892,.104),.081)
    p.box(c.hull,1.363,3.615,.198,.334,.239,.121,9)
    p.box(c.edge,1.36,3.663,.274,.23,.043,.04)
    pair(m,'upper{}',(1.36,4.1,0),p)
    p = local()
    p.lathe((1.36,3.27,-.05),'x',1,10,(-.235,0),(IRON,-.245,.173),(INK,.225,.183),(STEEL,.231,0))
    pivot_cap(p,c,(1.576,3.27,-.05),.19)
    p.beam(IRON,(1.36,3.27,-.05),(1.36,2.54,.432),.284,.276)
    shell(p,c.hull,c.edge,(2.592,1.36,.372,.179,.163,.053),(2.84,1.36,.239,.258,.264,.068),
          (3.147,1.36,.069,.251,.232,.083))
    mask(p,c.dark,.489,.145,(1.145,2.88),(1.57,2.871),(1.491,2.648),(1.209,2.639))
    p.beam(c.accent,(1.168,2.897,.494),(1.531,2.897,.494),.045)
    p.beam(c.edge,(1.143,2.841,.404),(1.149,3.276,.104),.091,.077)
    for i in range(3):
        p.box(c.dark,1.356,2.956+i*.061,.434-i*.044,.262,.031,.051,-34)
    pair(m,'lower{}',(1.36,3.27,-.05),p)
    # 侧腕盾随前臂展开为车顶耳轴座。
    p = local()
    shell(p,c.hull,c.edge,(-.38,0,0,.162,.221,.069),(-.131,0,0,.175,.268,.063),
          (.256,0,0,.123,.181,.055))
    p.box(INK,0,.248,0,.281,.122,.362)
    p.lathe(ZERO,'y',1,10,(.301,.175),(STEEL,.332,.165),(c.lamp,.351,.161),(INK,.356,0))
    p.box(c.mid,.167,-.144,0,.041,.245,.347)
    for i in range(3):
        p.box(c.accent,.192,-.136,-.083+i*.077,.012,.171,.035,-26)
    pair(m,'pylon{}',(1.57,2.99,.22),p,ZERO)
    p = local()
    p.box(INK,1.36,2.524,.433,.322,.321,.249)
    p.box(IRON,1.46,2.51,.398,.175,.273,.264)
    p.box(c.hull,1.542,2.51,.396,.05,.253,.235)
    # 四根指节分别弯到掌心；拇指从内侧搭扣。
    for i in range(4):
        y = 2.383+i*.086
        z = .548-.012*abs(i-2)
        p.box(MACHINE,1.42,y,z,.153,.073,.127,-12,'y')
        p.box(INK,1.316,y,z+.033,.103,.071,.113)
        p.box(STEEL,1.25,y,z-.021,.078,.069,.112,31,'y')
        p.box(c.edge,1.439,y,z+.062,.073,.057,.027)
    p.beam(IRON,(1.219,2.644,.329),(1.161,2.649,.519),.099)
    p.beam(ALLOY,(1.161,2.649,.519),(1.224,2.567,.57),.091)
    p.box(c.dark,1.36,2.72,.429,.298,.076,.261)
    pair(m,'hand{}',(1.36,2.55,.43),p)


def wheels(m,c):
    p = local()
    a = c.air
    # 前后车轮同径，轮毂内收，胎肩压纹。两种底盘分别用涡扇辐条和铣槽重轮。
    n, r = (20,.357) if a else (20,.305)
    p.lathe(ZERO,'x',1,n,(-.161,0),(BLACK,-.17,.431),(RUBBER,-.135,.51),(BLACK,.125,.51),
            (RUBBER,.177,.456),('303640',.179,r+.033),(INK,.181,r),(c.edge,.186,r-.021),
            (STEEL,.122,r-.04),(HOLE,.122,0))
    for i in range(n):
        t = tau*i/n
        p.face('313842',*((x,.51*cos(t+b),.51*sin(t+b)) for x,b in
                          ((-.132,0),(.126,.093),(.126,.147),(-.132,.051))))
    p.lathe(ZERO,'x',1,10,(.128,.141),(IRON,.197,.133),(c.accent,.204,.105),(c.dark,.215,.075),
            (c.edge,.215,0))
    k = 5 if a else 8
    for i in range(k):
        t = tau*i/k
        u = .36 if a else .062
        p.face(c.hull if a else MACHINE,*((x,d*cos(t+b),d*sin(t+b)) for x,d,b in
                ((.183,.096,-.213),(.176,r-.019,u-.118),(.176,r-.015,u+.126),(.184,.097,.31))),normal=(1,0,0))
        p.box(c.accent if a else CHROME,.187,.16*cos(t+u),.16*sin(t+u),.02,.055,.03,360*i/k)
    for front in (True,False):
        pivot = (.976,.99,-.1) if front else (1.48 if a else 1.605,4.105,-.27)
        k = 0 if front else 2
        pair(m,'wheel{}',pivot,p,ZERO,90 if front else 0,start=k)
        pair(m,'fender{}',pivot,fender(c,front),(1.17,.51,1.94 if front else -1.94),90 if front else 0,start=k)


def fender(c,front):
    p = local()
    a = c.air
    z = 1.94 if front else -1.94
    top = (1.157 if a else 1.233) if front else (1.245 if a else 1.365)
    # 轮眉以轮轴的半圆为内边，外沿折到车头和车尾，侧唇故意留出一圈暗缝。
    def section(i):
        t = i*pi/12
        h = top - (.116 if a else .04) * cos(t)**2
        return ((.867,.51+.543*sin(t),z+.543*cos(t)),(1.394,.51+.543*sin(t),z+.543*cos(t)),
                (1.397,.51+.573*sin(t),z+.573*cos(t)),(1.384,h-.043,z+.591*cos(t)),
                (1.292,h,z+.591*cos(t)),(.82,h-.014,z+.591*cos(t)))
    for i in range(12):
        u,v = section(i),section(i+1)
        for j,(color,n) in enumerate(((INK,(0,-1,0)),(c.dark,(1,0,0)),(c.hull,(1,0,0)),
                                     (c.edge,(1,1,0)),(c.face if a else c.hull,(0,1,0)),(IRON,(-1,0,0)))):
            p.face(color,u[j],v[j],v[(j+1)%6],u[(j+1)%6],normal=n)
    p.box(IRON,.869,.556,z,.165,.223,.171)
    # 靠近车门的护角；肩甲正面也使用这块零件。
    s = 1 if front else -1
    p.box(c.dark,1.099,.616,s*1.337,.503,.722,.191)
    p.box(c.hull,1.072,.847,s*1.322,.547,.536,.182)
    p.box(c.mid,1.095,.348,s*1.319,.571,.172,.199)
    if front:
        p.box(c.dark,1.102,.541,2.604,.539,.566,.207)
        p.box(INK,1.095,.308,2.661,.55,.137,.321)
        p.box(c.accent,1.114,.375,2.79,.531,.026,.109)
        p.box(c.hull,1.093,.789,2.617,.561,.371,.194,-14 if a else -6)
        mask(p,NIGHT,2.769,.106,(.791,.651),(1.316,.731),(1.355,.946),(.866,.829))
        if a:
            mask(p,c.lamp,2.775,0,(.805,.697),(1.296,.776),(1.317,.883),(.886,.767))
            mask(p,c.hot,2.778,0,(.886,.72),(1.275,.803),(1.291,.843))
            mask(p,c.hull,2.726,.064,(.859,.439),(1.094,.437),(1.022,.642),(.845,.664))
            p.box(c.accent,1.292,.513,2.73,.061,.16,.048,19,'z')
        else:
            p.box(c.accent,1.107,.997,2.618,.532,.136,.294)
            for x in (.972,1.219):
                p.lathe((x,.79,2.767),'z',1,8,(-.033,.118),(IRON,.025,.118),(c.lamp,.034,.085),(c.hot,.046,0))
            p.box(c.face,1.097,.474,2.732,.538,.138,.176)
            p.box(INK,1.09,.481,2.828,.312,.055,.021)
        for i in range(3):
            p.box(IRON,1.163,.45+.054*i,2.715,.223,.022,.032)
        p.box(c.hull,1.096,1.029 if a else 1.104,2.524,.488,.133,.279,16 if a else 10)
    else:
        # 肩部正面进气格与小队徽。磐岳的叠片宽肩延伸到轮眉上方。
        mask(p,c.hull, -1.12,.239,(.799,.642),(1.308,.567),(1.379,1.108),(.825,1.214),rim=c.edge)
        mask(p,c.dark,-1.11,.049,(.842,.662),(1.292,.614),(1.307,.867),(.851,.947))
        for i in range(3):
            p.box(MACHINE,1.077,.703+i*.066,-1.099,.364,.025,.033,-8,'z')
        emblem(p,c,1.075,1.024,-1.107,.147)
        p.box(c.hull,1.09,.732,-2.633,.576,.728,.291)
        p.box(INK,1.091,.419,-2.727,.599,.316,.285)
        p.box(c.mid,1.105,.313,-2.814,.557,.125,.153)
        p.box(NIGHT,1.062,.881,-2.779,.581,.255,.105)
        for i in range(2):
            p.box(RED,1.06,.827+.104*i,-2.837,.492,.044,.036,8,'z')
        if a:
            p.box(c.mid,1.123,1.197,-1.884,.381,.097,1.266)
            p.box(c.face,1.026,1.243,-1.844,.22,.075,1.025)
            p.box(c.accent,1.243,1.253,-1.745,.087,.041,.423)
        else:
            p.box(c.edge,1.074,1.286,-1.916,.622,.267,1.283)
            for i in range(3):
                p.box(c.hull,1.073,1.396,-1.507-i*.422,.592,.168,.377)
                p.box(MACHINE,1.381,1.277,-1.515-i*.422,.038,.133,.25)
                p.box(c.accent,1.252,1.479,-1.507-i*.422,.145,.043,.38)
            p.box(c.accent,1.076,1.256,-1.235,.545,.156,.176)
            p.box(c.lamp,1.076,1.267,-1.137,.326,.057,.032)
    return p


def canopy(m,c):
    p = local()
    a = c.air
    # 整体桥舱，底色封住内部。玻璃与深色内衬间隔 12 毫米，斜向反射带沿玻璃切线铺设。
    base, top = 1.17, 1.786
    w, u = (1.012,.704) if a else (1.064,.841)
    rear, front, r, f = (-1.414,1.462,-.554,.34) if a else (-1.344,1.358,-.754,.696)
    p.loft(c.dark, (rear,.875,.893,1.16,.076,.046),(-.795,1.184,.713,1.177,.091,.068),
           (.665,1.178,.726,1.178,.098,.069),(front,.948,.92,1.164,.046,.044))
    p.loft(c.hull,(r-.086,u-.015,1.74,1.82,.041,.019),(r+.15,u+.012,1.751,1.843,.059,.036),
           (f-.146,u+.014,1.752,1.843,.059,.036),(f+.061,u-.024,1.751,1.815,.042,.02))

    def glass(q, n):
        def line(t):
            return lerp(q[0],q[3],t),lerp(q[1],q[2],t)
        last = 0
        for y, tone in ((.22,'102037'),(.69,'182f49' if a else '263443'),(.94,'28617a' if a else '404d57'),(1,'112539')):
            x1,x2 = line(last)
            x4,x3 = line(y)
            p.face(tone,x1,x2,x3,x4,normal=n)
            last = y
        p.face('71c9f042' if a else '94b4c647',*(add(x,n) for x in q),normal=n)
        for f1,f2 in ((.32,.475),(.514,.536)):
            pt = (lerp(q[0],q[1],f1-.179),lerp(q[0],q[1],f2-.179),lerp(q[3],q[2],f2),lerp(q[3],q[2],f1))
            p.face('75cee636',*(add(x,scale(n,1.23)) for x in pt),normal=n)
        for i in ((1,3) if n[0] else range(4)):
            p.beam(NIGHT,q[i-1],q[i],.063 if a else .081)

    for s in SIDES:
        z,t = (front,f) if s==1 else (rear,r)
        glass([(-w,base,z),(w,base,z),(u,top,t),(-u,top,t)],(0,.012,s*.012))
        glass([(s*w,base,front),(s*w,base,rear),(s*u,top,r),(s*u,top,f)],(s*.012,.006,0))
        p.beam(c.hull,(s*(w+.018),base,z),(s*(u+.011),top,t),.088 if a else .136)
        p.beam(c.hull,(s*(u+.012),top,r),(s*(u+.012),top,f),.089)
        p.beam(c.edge,(s*w,base+.009,rear),(s*w,base+.009,front),.065)
        p.beam(c.mid,(s*.556,1.846,r+.166),(s*.556,1.846,f-.161),.008,.051)
        p.beam(c.dark,(s*w,base,-.605),(s*u,top,-.295),.107)
        p.box(c.hull,s*1.146,1.03,-.012,.234,.288,2.529)
        p.box(c.mid,s*1.248,1.047,-.19,.083,.077,1.971)
        p.box(c.lamp,s*1.243,1.121,.786,.062,.028,.266)
        p.box(INK,s*1.262,1.133,-.815,.05,.042,.269)
        p.box(c.face,s*1.289,1.135,-.82,.021,.024,.144)
        p.beam(INK,(s*.799,base+.066,front-.026),(s*.173,base+.08,front-.045),.026)
    if not a:
        p.beam(c.hull,(0,base,front),(0,top,f),.116)
        p.box(c.edge,0,1.797,f+.043,1.674,.092,.121)
        for i in range(5):
            p.box(c.hot,.232*(i-2),1.803,f+.108,.151,.036,.022)
    pivot = (0,3.46,-.425)
    install(m.part('canopy',pivot),p,pivot,(0,1.10,.02),-90)


def wings(m,c):
    p = local()
    if not c.air:
        # 磐岳的背负式抗冲板降到车身两侧，形成带踏杠的三段厚门。
        p.box(INK,1.246,.696,0,.172,.862,2.535)
        p.box(c.edge,1.287,.288,0,.221,.153,2.659)
        for i in range(3):
            z = -.835+i*.834
            plate(p,c.hull,[(1.376,y,z+t) for y,t in ((.384,-.399),(.382,.293),(.605,.402),
                  (1.016,.4),(1.042,-.303),(.88,-.396))],(.112,0,0),c.edge)
            p.box(c.accent,1.385,.496,z,.026,.101,.667)
            p.box(c.face,1.389,.906,z,.021,.142,.477)
            for b in SIDES:
                p.box(INK,1.401,.908,z+b*.154,.012,.063,.063,45)
        for i in range(5):
            p.box(c.edge,1.402,.494,.629+.094*i,.012,.121,.051,-25)
        pair(m,'wing{}',(.965,3.575,-.838),p,(1.335,.725,0),-90)
        return
    # 凌霄的刀翼在车形态翻转为侧裙；主梁、前缘、分缝、定位灯分开加工。
    def blade(color,h,thick,*xz):
        plate(p,color,[(x,h,z) for x,z in xz],(0,thick,0),c.edge)

    blade(c.dark,.024,.084,(-.074,-.48),(.296,.34),(1.488,.166),(2.546,-.513),(2.451,-.644),(.674,-.619))
    blade(c.hull,.054,.068,(.012,-.389),(.337,.311),(1.42,.138),(1.099,-.407))
    blade(c.face,.056,.067,(1.16,-.409),(1.477,.121),(2.516,-.52),(2.05,-.579))
    blade(c.mid,.06,.057,(.634,-.423),(1.16,-.437),(2.064,-.589),(.657,-.598))
    blade(c.accent,.065,.019,(1.936,-.183),(2.043,-.246),(2.245,-.553),(2.163,-.559))
    blade(c.strip,.065,.024,(.364,.211),(1.35,.059),(1.263,.008),(.435,.136))
    p.beam(c.mid,(.236,.024,.335),(1.459,.023,.156),.046)
    p.beam(c.lamp,(1.437,.046,.154),(2.389,.036,-.463),.032)
    p.beam(IRON,(.017,-.064,-.251),(1.69,-.047,-.372),.045)
    for i in range(4):
        p.box(c.mid,.48+i*.104,.062,-.153,.043,.018,.171,28,'y')
    pair(m,'wing{}',(.625,3.83,-1.12),p,ZERO,-54,47)
    p = local()
    blade(c.mid,.043,.081,(-.022,.131),(-.022,-.156),(1.306,-.274),(1.363,-.031))
    blade(c.hull,.056,.038,(.019,.146),(.141,-.071),(1.295,-.186),(1.273,-.012))
    p.beam(c.lamp,(.017,.014,-.167),(1.257,.014,-.269),.029)
    p.box(c.accent,1.303,.04,-.154,.072,.168,.318,8)
    p.box(c.dark,.832,-.132,-.062,.072,.246,.186,-11)
    pair(m,'quill{}',(.545,3.57,-1.08),p,ZERO,-64,-45)


def thrusters(m,c):
    # 喷管内圈为连续热壁，外喷口随冲刺伸出；车尾的两片导流板合为中间扩散器。
    pivot = (.46,3.75,-1.08)
    p = local()
    p.lathe(ZERO,'z',-1,12,(-.28,0),(IRON,-.264,.243),(c.dark,-.086,.331),
            (c.hull,.103,.384),(c.mid,.175,.365),(INK,.219,.327),(c.strip,.261,.303),(IRON,.407,.305))
    p.box(c.dark,0,.298,-.151,.913,.192,.613)
    p.box(c.hull,0,.388,-.268,.846,.114,.453)
    p.box(RED,0,.348,-.501,.748,.051,.024)
    p.box(INK,0,-.261,-.166,.862,.146,.526)
    for x in (-.332,0,.332):
        p.box(IRON,x,-.328,-.281,.041,.186,.438,-11)
    pair(m,'jet{}',pivot,p,ZERO,-52)
    p = local()
    p.lathe(ZERO,'z',-1,12,(.263,.291),(INK,.441,.355),(STEEL,.56,.326),(ALLOY,.58,.294),
            (NIGHT,.58,.241),(c.strip,.466,.228),(c.mid,.411,.167),(c.lamp,.406,.131),(c.hot,.401,0))
    for i in range(8):
        t = tau*i/8
        p.box(c.edge, .332*cos(t),.332*sin(t),-.465,.047,.137,.173,45*i,'z')
    pair(m,'nozzle{}',pivot,p,ZERO,-52)


GUN = (1.36,2.825,.555)
HILT = (1.36,2.55,.43)


def saber(m,c):
    p = local()
    # 叠压握把、配重、通电铜环、左右分叉的折刃护手。
    p.lathe(ZERO,'z',1,10,(-.378,0),(c.accent,-.378,.086),(c.dark,-.343,.114),
            (STEEL,-.282,.105),(c.lamp,-.268,.103),(INK,-.248,.084),(IRON,.184,.084),
            (COPPER,.193,.117),(c.mid,.246,.133),(c.hull,.311,.145),(c.dark,.356,.121),
            (MACHINE,.404,.136),(c.accent,.415,.116),(NIGHT,.415,.086),(c.hot,.407,0))
    for i in range(5):
        z = -.226+.081*i
        p.lathe(ZERO,'z',1,8,(z,.082),(NIGHT,z+.013,.096),(INK,z+.056,.087))
    for s in SIDES:
        plate(p,c.hull,[(s*x,.045,z) for x,z in ((.081,.192),(.279,.224),(.323,.382),(.116,.303))],
              (0,.09,0),c.edge)
        p.beam(c.mid,(s*.132,0,.236),(s*.305,0,.367),.115,.057)
        p.beam(c.lamp,(s*.167,.064,.26),(s*.292,.064,.35),.025,.022)
        p.box(c.accent,s*.152,0,.258,.055,.131,.115,19*s,'y')
    pair(m,'w{}_saber',HILT,p,ZERO)
    # 菱形截面；刃口、辉光槽、白热刃脊贯穿到实际剑尖。
    p = local()
    for s in SIDES:
        q = local()
        for sign in SIDES:
            for a,b,color in ((0,.34,c.hot),(.34,.79,c.lamp),(.79,1,c.strip)):
                def section(t,z,w,h):
                    return (t*w,sign*(1-t)*h,z)
                for start,end in (((.406,.081,.038),(.611,.139,.06)),((.611,.139,.06),(2.517,.096,.037))):
                    q.face(color,section(a,*start),section(b,*start),section(b,*end),section(a,*end),normal=(1,sign,0))
                q.face(color,section(a,*end),section(b,*end),(0,0,2.92),normal=(1,sign,0))
        install(p,q,side=s)
    pair(m,'w{}_saber_edge',HILT,p,ZERO)


def receiver(c,w,h,end):
    p = local()
    p.loft(c.dark,(-.346,w*.71,-h*.68,h*.69,.049,.057),(-.218,w,-h,h,.061,.062),
           (end-.116,w,-h,h,.067,.056),(end,w*.83,-h*.761,h*.781,.052,.05))
    p.box(INK,0,-.211,-.023,.227,.185,.183,-13)
    p.box(IRON,0,-.143,.146,.26,.125,.212)
    p.box(MACHINE,0,h+.024,.071,.135,.06,.491)
    for s in SIDES:
        p.box(c.hull,s*w,.015,.085,.059,h*1.32,.504)
        p.box(INK,s*(w+.031),.031,.079,.026,.109,.334)
        p.box(c.strip,s*(w+.044),.034,.078,.012,.04,.259)
        p.box(c.accent,s*(w+.034),-.034,-.124,.029,.128,.036,22)
    for i in range(4):
        p.box(IRON,0,h+.061,-.103+i*.091,.144,.026,.043)
    return p


def pulse(m,c):
    p = receiver(c,.142,.163,.536)
    p.lathe(ZERO,'z',1,10,(.475,.136),(MACHINE,.718,.121),(c.lamp,.806,.124),(IRON,.865,.115),
            (INK,1.245,.098),(c.accent,1.272,.117),(c.dark,1.418,.118),(MACHINE,1.47,.106),
            (INK,1.47,.076),(c.strip,1.423,.051),(c.hot,1.412,0))
    for s in SIDES:
        plate(p,c.hull,[(s*.157,y,z) for y,z in ((-.106,.412),(.163,.383),(.116,1.124),(-.04,1.225))],
              (s*.083,0,0),c.edge)
        p.box(c.mid,s*.159,.063,.797,.018,.071,.588,3)
        for j in range(3):
            p.box(c.lamp,s*.174,.061,.547+.108*j,.022,.04,.063,3)
    p.box(IRON,0,-.145,.536,.169,.087,.411)
    p.box(c.dark,0,-.244,.355,.167,.239,.209,-19)
    p.box(c.edge,0,-.339,.313,.189,.072,.241,-19)
    p.box(c.mid,0,.256,.113,.203,.109,.249)
    p.lathe((0,.263,.213),'z',1,8,(0,.08),(INK,.104,.069),(MACHINE,.111,.056),(c.lamp,.113,0))
    pair(m,'w{}_pulse',GUN,p,ZERO)


def cannon(m,c):
    p = receiver(c,.227,.247,.528)
    # 侧置弹鼓、输弹齿和定子。五管转子在预旋和射击时单独变换。
    p.lathe((.173,-.067,.137),'x',1,12,(0,.252),(c.edge,.098,.252),(IRON,.124,.224),
            (c.accent,.126,.195),(INK,.129,.158),(STEEL,.131,.08),(c.dark,.134,0))
    for i in range(6):
        t = i*pi/5
        p.box(COPPER,.271,-.061-.204*cos(t),.127+.204*sin(t),.061,.071,.034,-36*i)
    p.lathe(ZERO,'z',1,12,(.315,.299),(c.hull,.527,.29),(c.mid,.571,.266),(NIGHT,.582,0))
    p.box(c.hull,0,.266,.319,.287,.157,.494)
    for i in range(3):
        p.box(INK,0,.349,.196+.12*i,.216,.027,.049)
    pair(m,'w{}_cannon',GUN,p,ZERO)
    p = local()
    p.lathe(ZERO,'z',1,10,(.54,.238),(STEEL,.747,.238),(INK,.769,.231),(IRON,.771,0))
    p.lathe(ZERO,'z',1,8,(.681,.074),(STEEL,2.039,.074),(c.strip,2.04,0))
    for i in range(5):
        x,y = .155*cos(i*tau/5),.155*sin(i*tau/5)
        p.lathe((x,y,0),'z',1,8,(.76,.075),(IRON,1.962,.069),(STEEL,2.07,.079),
                (ALLOY,2.1,.071),(INK,2.1,.047),(NIGHT,2.042,0))
    for z in (1.063,1.728):
        p.lathe(ZERO,'z',1,10,(z,0),(INK,z,.232),(MACHINE,z+.028,.258),(c.dark,z+.122,.258),
                (c.accent,z+.153,.258),(IRON,z+.155,0))
    pair(m,'w{}_cannon_rotor',GUN,p,ZERO)


def rocket(m,c):
    p = receiver(c,.244,.238,.451)
    p.loft(c.hull,(.257,.295,-.289,.324,.094,.105),(.793,.297,-.286,.307,.097,.054),
           (.96,.275,-.251,.288,.068,.093))
    p.loft(INK,(.936,.274,-.248,.283,.069,.088),(.999,.267,-.249,.281,.067,.089))
    for s in SIDES:
        p.box(c.mid,s*.293,.029,.591,.041,.271,.45)
        for j in range(4):
            p.box(c.accent,s*.315,.026,.448+.087*j,.014,.219,.044,-25)
        p.box(IRON,s*.226,-.233,.569,.091,.096,.443)
    # 三发品字形导弹，分离的发射筒、内壁、导向圈与红色整流帽。
    for x,y in ((0,.138),(.129,-.073),(-.129,-.073)):
        p.lathe((x,y,0),'z',1,10,(.985,.126),(MACHINE,1.058,.121),(c.edge,1.083,.102),
                (NIGHT,1.083,.081),(INK,1.028,.074),(c.accent,1.035,.064),('d94326',1.091,.036),(RED,1.11,0))
    p.box(c.dark,0,.317,.528,.254,.072,.293)
    p.box(c.lamp,0,.338,.679,.167,.033,.021)
    pair(m,'w{}_rocket',GUN,p,ZERO)


def beam(m,c):
    p = receiver(c,.198,.228,.538)
    p.lathe(ZERO,'z',1,12,(.474,.194),(c.mid,.712,.173),(c.strip,.804,.171),(INK,.85,.131),
            (STEEL,1.195,.108),(c.lamp,1.609,.094),(MACHINE,1.724,.123),(c.dark,1.829,.121),
            (c.accent,1.865,.105),(c.hot,1.865,.069),(c.lamp,1.816,0))
    for i in range(3):
        z = .875+i*.117
        p.lathe(ZERO,'z',1,8,(z,.101),(c.edge,z+.017,.141),(c.lamp,z+.065,.141),(INK,z+.077,.096))
    for s in SIDES:
        p.box(c.mid,s*.207,.016,.437,.061,.266,.33)
        p.box(c.lamp,s*.246,.016,.43,.023,.158,.088,45)
    pair(m,'w{}_beam',GUN,p,ZERO)
    for s in SIDES:
        p = local()
        p.loft(c.hull,(.317,.136,.111,.214,.054,.043),(.672,.175,.141,.296,.052,.048),
               (1.223,.128,.166,.244,.036,.024),(1.794,.083,.134,.181,.024,.015))
        p.box(INK,0,.264,.74,.13,.076,.556,6)
        p.box(c.accent,0,.287,.754,.075,.054,.245,6)
        for x in SIDES:
            p.beam(c.mid,(x*.156,.219,.711),(x*.088,.159,1.786),.034,.046)
            p.beam(c.lamp,(x*.165,.199,.716),(x*.104,.144,1.676),.024,.047)
        pair(m,'w{}_beam_'+('top' if s>0 else 'bottom'),GUN,p,ZERO,rz=0 if s>0 else 180)


def build(aerial):
    m = Model()
    c = Finish(aerial)
    for fn in (helmet,torso,legs,arms,wheels,canopy,wings,thrusters,saber,pulse,cannon,rocket,beam):
        fn(m,c)
    for p in m.parts.values():
        for face in p.faces:
            if face[0] in GLOW:
                face[1] = 5
    return m


def verify(data):
    count = 0
    for name,group in data.items():
        assert name and name.isascii() and len(group['pivot'])==3 and group['faces']
        for face in group['faces']:
            assert len(face)==14 and face[1] in (0,5) and all(isinstance(x,int) for x in face)
            a,b,c,d = [face[i:i+3] for i in range(2,14,3)]
            assert any(cross(sub(b,a),sub(c,a))), (name,face)
            assert c==d or any(cross(sub(c,a),sub(d,a))), (name,face)
            count += 1
    for i in range(2):
        assert min(f[j] for f in data['foot'+str(i)]['faces'] for j in range(3,14,3)) == 0
        for weapon,tip in (('saber_edge',2920),('pulse',1470),('cannon_rotor',2100),('rocket',1110),('beam',1865)):
            part = data[f'w{i}_{weapon}']
            assert max(f[j] for f in part['faces'] for j in range(4,14,3)) == round(part['pivot'][2]*1000)+tip
    return count


def main():
    for name in ('aether','bastion'):
        m = build(name=='aether')
        groups = ['"'+key+'":'+json.dumps(vars(p),separators=(',',':')) for key,p in m.parts.items()]
        raw = ('{\n'+',\n'.join(groups)+'\n}\n').encode('utf-8')
        print(name, len(groups), '组，', verify(json.loads(raw)), '面')
        path = OUT / (name+'.json')
        if not path.exists() or path.read_bytes()!=raw:
            path.write_bytes(raw)


if __name__ == '__main__':
    main()
