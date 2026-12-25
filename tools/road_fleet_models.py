"""在主仓执行 python -X utf8 -B tools/road_fleet_models.py，生成并校验四款载具。

沿用 road_vehicle_models 的右手车身坐标：+X 左、+Y 上、+Z 前。
各活动组写静止时的绝对位置，pivot 单位为格，面顶点量化为毫米。
"""

import json
from math import cos, hypot, isfinite, radians, sin, tau

from road_vehicle_models import (ALLOY, AMBER, BLACK, CHROME, GLASS, HOLE, ICE, MINT,
                                 OUT, RED, RUBBER, SIDES, STEEL, TRIM, WHITE, Model,
                                 add, cross, lens, lerp, orbit, scale, steering, sub, unit)


COPPER, BRASS, BONE = 'bf6733', 'f3b54b', 'f6ebcd'
GRAPHITE, INK, SILVER = '434c59', '10161f', 'c5ccd0'


def band(p, a, b, colors):
    """两道逆时针截面之间的蒙皮，截面可沿任意轴放置。"""
    for i, color in enumerate(colors):
        p.face(color, a[i-1], a[i], b[i], b[i-1])


def fairing(p, colors, *stations, x=0):
    # 沿 Z 放样。低面数下也给顶面、两条折线、腹面各自分配材料。
    prev = None
    for z,w,low,high,dx,dy in stations:
        ring = [(x+u,v,z) for u,v in ((-w+dx,low),(w-dx,low),(w,low+dy),(w,high-dy),
                                       (w-dx,high),(-w+dx,high),(-w,high-dy),(-w,low+dy))]
        if prev:
            band(p,prev,ring,[colors[i] for i in (1,0,1,2,3,4,3,2)])
        if not prev or z == stations[-1][0]:
            for i in range(1,7):
                p.face(colors[2],ring[0],ring[i],ring[i+1],normal=(0,0,1 if prev else -1))
        prev = ring


def tube(p, color, a, b, r, n=6):
    # 两端嵌入接头的圆管不封底。
    axis = unit(sub(b,a))
    u = unit(cross(axis,(1,0,0) if abs(axis[0]) < .95 else (0,1,0)))
    v = cross(axis,u)
    offsets = [add(scale(u,r*cos(i*tau/n)),scale(v,r*sin(i*tau/n))) for i in range(n)]
    band(p,[add(a,d) for d in offsets],[add(b,d) for d in offsets],[color]*n)


def plate(p, color, edge, q, out):
    # 异形护板。正面四边形，背面向内退一个 out 向量。
    if sum(a*b for a,b in zip(cross(sub(q[1],q[0]),sub(q[2],q[0])),out)) < 0:
        q = q[::-1]
    back = [sub(v,out) for v in q]
    p.face(color,*q)
    p.face(edge,*back[::-1])
    band(p,back,q,[edge]*4)


# 「夜隼」：保留原机舱、门铰、滑橇、传动和桨盘，替换救援涂装与外部挂载。
PINE, MOSS, SAGE, SHADE = '344740','56694d','899272','202f2d'
MOUNT = (0,.78,1.88)


def airframe(m):
    base = json.loads((OUT/'helicopter.json').read_text(encoding='utf-8'))
    paint = {0xffbf0dff:0x56694dff, 0xdd8513ff:0x283732ff, 0xffbf42ff:0xede3bdff,
             0x242c32ff:0x1d2928ff, 0x5f6566ff:0x545f51ff, 0x72a6bc47:0x5aa5a950,
             0xc82e2eff:0x3c4a39ff, 0xeef4f7ff:0xc9b46aff, 0x1a8b56ff:0x3a434bff,
             0x3ec9a7ff:0x7ee8a2ff}
    for name,group in base.items():
        p = m.body if name == 'body' else m.part(name,group['pivot'])
        for f in group['faces']:
            if name in ('door2','door3') and (f[0]==0x09715dff or f[0]==0xffffffff and min(f[3::3])>730):
                continue  # 去掉后门的医疗底板和十字，保留门腰线。
            color = paint.get(f[0],f[0])
            if name.startswith('door') and f[0] == 0xffffffff:
                color = 0xb3a471ff
            p.faces.append([color,*f[1:]])

    b = m.body
    for s in SIDES:
        rear = m.part('door2' if s==1 else 'door3')
        for i,tone in enumerate((SAGE,BONE,BRASS)):
            z = -.423+i*.158
            rear.face(tone,*[(s*1.012,y,z+d) for y,d in ((.756,0),(.756,.114),(.997,.261),(.997,.147))],
                      normal=(s,0,0))
        # 斜切座舱肩甲、侧进气口、尾梁分色和尾翼识别标。
        for z,t,u,v in ((-1.13,-.28,.872,.935),(-.26,.618,.935,.928),(.635,1.384,.928,.876)):
            q = [(s*x,y,d) for x,y,d in ((u,1.895,z),(v,1.895,t),(v-.026,2.022,t-.132),(u-.02,2.042,z+.067))]
            plate(b,PINE,SHADE,q,(s*.071,0,0))
            for j in (.15,.84):
                b.box(SAGE,*lerp(lerp(q[0],q[3],.46),lerp(q[1],q[2],.46),j),.016,.029,.036)
        plate(b,SAGE,SHADE,[(s*x,y,z) for x,y,z in ((.772,.645,-1.435),(.999,.493,-.858),
              (1.018,1.331,-.861),(.801,1.189,-1.428))],(s*.068,0,0))
        for i in range(3):
            b.box(PINE,s*(.87+i*.051),.908,-1.29+i*.123,.053,.362,.086,17)
        b.beam(SHADE,(s*.398,1.217,-1.646),(s*.192,1.484,-3.42),.224,.075)
        b.beam(SAGE,(s*.352,1.293,-2.012),(s*.207,1.487,-3.295),.031,.081)
        for i in range(2):
            b.box(BRASS if i else BONE,s*.066,1.978+.125*i,-4.964-i*.021,.018,.076,.36,-12)
        # 由机腹横梁伸出的短翼，外沿托架紧贴弹巢回转轴，避开舱门下缘。
        b.beam(SHADE,(s*.767,.415,.34),(s*1.395,.444,.34),.131,.112)
        plate(b,MOSS,PINE,[(s*x,y,z) for x,y,z in ((.89,.521,-.112),(1.488,.533,.123),
              (1.488,.533,.508),(.89,.521,.878))],(0,.107,0))
        b.box(SHADE,s*1.38,.558,.34,.22,.166,.196)
        b.box(SAGE,s*1.38,.612,.34,.264,.064,.167)
        b.beam(TRIM,(s*1.475,.488,.359),(s*1.583,.831,.34),.064)
        b.lathe((s*1.38,.83,.34),'x',s,8,(.193,.086),(PINE,.234,.086),(SAGE,.246,.058),(STEEL,.246,0))
    # 装甲下颚与回转座。前灯仍使用原有的独立灯组。
    fairing(b,(SHADE,PINE,MOSS,SAGE,PINE),
            (1.357,.387,.269,.413,.091,.039),(1.865,.39,.222,.598,.075,.064),
            (2.138,.222,.305,.699,.042,.065),(2.434,.186,.49,.771,.056,.053))
    b.lathe(MOUNT,'y',1,12,(-.546,0),(BLACK,-.546,.231),(STEEL,-.504,.291),(PINE,-.431,.302))


def rocket_pod(m, s):
    x = s*1.38
    root = (x,.83,.34)
    p = m.part('podL' if s==1 else 'podR',root)
    # 七管蜂窝弹巢；中心发射筒是弹道轴，端面距回转轴 1.02 格。
    p.lathe(root,'z',1,12,(-.663,0),(HOLE,-.663,.176),(STEEL,-.706,.183),(BLACK,-.706,.213),
            (PINE,-.599,.229),(SAGE,-.532,.229),(MOSS,.515,.229),(SHADE,.568,.23),
            (BRASS,.614,.23),(PINE,.807,.216),(STEEL,.872,.202),(INK,.872,0))
    for i in range(7):
        a = i*tau/6
        r = .134 if i else 0
        c = orbit(root,'z',0,r*cos(a),r*sin(a))
        d = .978 if i else 1.02
        p.lathe(c,'z',1,8,(.866,.061),(GRAPHITE,d-.012,.061),(ALLOY,d,.052),
                (BLACK,d,.046),(HOLE,d-.065,.042),(INK,d-.065,0))
        p.lathe(c,'z',-1,6,(.664,.049),(TRIM,.699,.045),(BLACK,.699,0))
    for t in SIDES:
        p.box(SHADE,x+t*.225,.83,.682,.018,.041,.381)
        p.box(BONE,x+t*.235,.83,.794,.005,.021,.107)


def turret(m):
    p = m.part('gunshipMount',MOUNT)
    g = m.part('gunshipBarrel',MOUNT)
    # 前脸下半嵌入机鼻，双耳护住炮闩；机炮可绕自身轴滚转，重炮随炮塔。
    fairing(p,(INK,SHADE,PINE,MOSS,SHADE),
            (1.842,.184,.201,.528,.049,.061),(2.129,.19,.228,.714,.041,.082),
            (2.517,.217,.396,.893,.059,.084),(2.677,.182,.568,.874,.058,.066))
    for s in SIDES:
        p.beam(GRAPHITE,(s*.151,.355,2.167),(s*.165,.6,2.591),.056,.065)
        p.box(STEEL,s*.171,.662,2.556,.071,.171,.193)
    p.lathe(MOUNT,'z',1,12,(.675,.141),(TRIM,.843,.143),(ALLOY,.867,.114),(HOLE,.867,.083))
    g.lathe(MOUNT,'z',1,10,(.765,.101),(BLACK,.956,.106),(STEEL,1.004,.094),
            (GRAPHITE,1.333,.079),(TRIM,1.397,.083),(ALLOY,1.428,.089),(BLACK,1.445,.08),
            (STEEL,1.531,.08),(ALLOY,1.54,.068),(BLACK,1.54,.042),(HOLE,1.424,.039),(INK,1.424,0))
    for i in range(5):
        a = tau*(i+.5)/5
        g.box(INK,.078*cos(a),.78+.078*sin(a),3.069,.026,.04,.254,i*72+36,'z')
    h = (.26,.78,1.88)
    p.lathe(h,'z',1,10,(.413,.154),(PINE,.752,.155),(STEEL,.818,.132),(BLACK,.882,.131),
            (GRAPHITE,1.132,.088),(BRASS,1.171,.091),(BLACK,1.196,.114),(TRIM,1.337,.114),
            (SILVER,1.35,.103),(BLACK,1.35,.073),(HOLE,1.219,.069),(INK,1.219,0))
    for s in SIDES:
        for i in range(2):
            p.box(HOLE,.26+s*.11,.78,3.111+i*.056,.012,.068,.033)
    # 光电吊舱：主镜头、测距窗和下方的红外副镜共用俯仰架。
    c = (-.26,.764,2.55)
    p.lathe(c,'z',1,12,(-.25,.162),(SHADE,.04,.168),(MOSS,.128,.127),
            (STEEL,.151,.098),(BLACK,.149,.079),('136071',.16,.067),('24bed0',.171,0))
    p.box(ICE,-.286,.788,2.721,.033,.021,.007)
    p.box(BLACK,-.27,.599,2.556,.173,.094,.194)
    p.box('e95639',-.221,.597,2.656,.051,.038,.009)
    p.box(MINT,-.305,.6,2.657,.064,.032,.011)


def gunship(m):
    airframe(m)
    for s in SIDES:
        rocket_pod(m,s)
    turret(m)


# 「潮线」：深 V 快艇。站位依次为纵坐标、舷缘半宽、舷高、龙骨高、腰线相对高度。
NAVY, DEEP, SEA, FOAM, CORAL = '102539','115573','08adc2','eafbfd','ff653c'
OAK, TEAK, PLY = '74422b','bd7544','da9858'
HULL = [(-2.48,1.084,1.19,.096,.52),(-1.52,1.248,1.22,.027,.4),
        (-.82,1.3,1.23,0,.28),(.34,1.3,1.256,.025,.41),(1.006,1.263,1.29,.095,.51),
        (1.51,1.176,1.325,.171,.62),(2.119,.986,1.373,.307,.73),
        (2.662,.702,1.414,.521,.76),(3.081,.336,1.442,.747,.69),(3.3,.048,1.464,1.036,.33)]
PROP = (0,.248,-3.187)


def hull(b):
    def inside(pt):
        x,y,z = pt
        return [(x*.93,.678,z),(x*.93,.772,z),(x*.974,y-.171,z),(x*.974,y-.141,z),pt]

    # 每侧由龙骨至舷内侧共用相邻边，主水线在 .48，至艏部随龙骨上扬。
    colors = [NAVY,DEEP,NAVY,FOAM,SEA,DEEP,NAVY,CORAL,FOAM,GRAPHITE,CHROME,FOAM,WHITE,FOAM]
    for s in SIDES:
        prev = None
        for i,(z,w,h,k,f) in enumerate(HULL):
            line = max(.48,k+.184)
            belt = line+(h-.132-line)*f
            side = [(s*w*x,y,z) for x,y in ((0,k),(.693,line-.118),(.872,line-.085),(.903,line),
                    (.908,line+.025),(.93,belt),(.941,belt+.023),(.965,h-.18),(.974,h-.146),
                    (.992,h-.098),(1,h-.055),(.996,h-.04),(.962,h),(.837,h),(.804,h-.045))]
            center = (0,h-.016,z)
            if prev:
                for j,c in enumerate(colors):
                    q = (prev[j],prev[j+1],side[j+1],side[j])
                    b.face(c,*(q if s>0 else q[::-1]))
                if i==1 or i>=6:
                    b.face(FOAM,prev[-1],old_center,center,side[-1],normal=(0,1,0))
                    # 前甲板分色，后甲板留出检修口。
                    if i>=6:
                        for color,a,d in ((NAVY,.059,.314),(CORAL,.33,.378),(SEA,.418,.455)):
                            b.face(color,*(add(lerp(u,v,t),(0,.004,0)) for u,v,t in
                                    ((old_center,prev[-1],a),(old_center,prev[-1],d),
                                     (center,side[-1],d),(center,side[-1],a))),normal=(0,1,0))
                else:
                    a,d = inside(prev[-1]),inside(side[-1])
                    for j,c in enumerate((NAVY,FOAM,TEAK,WHITE)):
                        b.face(c,a[j],d[j],d[j+1],a[j+1],normal=(-s,0,0))
                    b.face(OAK,(0,.678,prev[0][2]),a[0],d[0],(0,.678,z),normal=(0,1,0))
            if i in (0,9):
                # 舷唇向内折返，单独封口，以免扇形端盖翻过折线而重叠。
                b.face(FOAM,*side[-4:],normal=(0,0,1 if i else -1))
                end = side[:-3] + [side[-1],center]
                for j,(a,d) in enumerate(zip(end,end[1:])):
                    b.face(NAVY if j<3 else DEEP if j<8 else FOAM,(0,line+.014,z),a,d,
                           normal=(0,0,1 if i else -1))
            if i in (1,5):
                n = (0,0,1 if i==1 else -1)
                # 前后舱壁接到地板，不用箱体填满船舱。
                edge = inside(side[-1])
                for a,d in zip(edge,edge[1:]):
                    b.face(FOAM,(0,.678,z),a,d,normal=n)
                b.face(FOAM,(0,.678,z),side[-1],center,normal=n)
            prev,old_center = side,center
    for j in range(-7,8):
        b.box(PLY if j%3==0 else TEAK,j*.116,.682,-.005,.109,.011,3.019)
    for z in (-1.314,-.404,.92):
        b.box(OAK,0,.689,z,1.73,.004,.013)


def deck(m):
    b = m.body
    fairing(b,(NAVY,DEEP,FOAM,WHITE,FOAM),(-2.456,.712,1.147,1.26,.079,.031),
            (-1.629,.891,1.16,1.295,.099,.034))
    for i in range(-5,6):
        b.box(TEAK if i%2 else PLY,i*.113,1.28,-2.04,.106,.014,.724,-2.43)
    b.box(ALLOY,0,1.307,-1.749,.251,.019,.088)
    for s in SIDES:
        # 两侧跳板、包胶护舷、把手与尾灯。
        b.box(NAVY,s*.723,.644,-2.692,.563,.105,.479)
        for i in range(5):
            b.box(TEAK if i else PLY,s*(.51+i*.105),.708,-2.701,.098,.028,.407)
        b.beam(CHROME,(s*.813,.29,-2.411),(s*.813,.626,-2.845),.044)
        b.box(NAVY,s*.74,.964,-2.487,.331,.139,.082)
        b.box(CHROME,s*.74,.963,-2.535,.303,.108,.024)
        m.part('tail').box(RED,s*.735,.965,-2.555,.26,.072,.022)
        b.beam(ALLOY,(s*.732,1.224,-1.683),(s*.732,1.45,-1.664),.038)
        b.beam(CHROME,(s*.732,1.45,-1.664),(s*.97,1.395,-1.67),.038)
        b.beam(ALLOY,(s*.97,1.395,-1.67),(s*1.119,1.211,-1.834),.038)
        # 沿舷缘放样的低栏杆和四只系缆桩。
        for segment in (HULL[:4],HULL[5:]):
            pts = []
            for j,(z,w,h,k,f) in enumerate(segment):
                foot = (s*w*.895,h-.006,z)
                pt = add(foot,(0,.183 if z<1 else .267 if z<3.1 else .181,0))
                if z>3.1:
                    pt = (s*.043,pt[1],3.267)
                else:
                    if z<1:
                        foot = add(foot,(0,0,.124 if not j else -.073))
                        pt = add(pt,(0,0,.217 if not j else -.159))
                    b.beam(ALLOY,foot,pt,.024)
                    b.box(CHROME,*foot,.073,.035,.071)
                if pts:
                    b.beam(CHROME,pts[-1],pt,.029)
                pts.append(pt)
        for x,y,z in ((1.023,1.214,-2.105),(.763,1.39,2.347)):
            b.box(TRIM,s*x,y,z,.094,.029,.202)
            b.box(CHROME,s*x,y+.048,z,.044,.086,.08)
            b.box(ALLOY,s*x,y+.092,z,.055,.033,.26)
        # 前灯和航行标识灯。
        b.box(NAVY,s*.654,1.441,2.326,.216,.187,.273)
        lens(m,s,s*.654,1.45,2.482,.081)
        b.box(TRIM,s*1.096,1.321,1.377,.079,.053,.199)
        m.turn(s).box(RED if s==1 else MINT,s*1.096,1.356,1.377,.066,.034,.16)
    b.box(CHROME,0,1.639,3.267,.093,.029,.028)
    # 可折叠登艇梯与后桅灯。
    for x in (.604,.877):
        b.beam(CHROME,(x,.73,-2.843),(x,.729,-3.016),.036)
        b.beam(ALLOY,(x,.729,-3.016),(x,.227,-3.025),.039)
    for y in (.243,.476,.696):
        b.box(TRIM,.741,y,-3.027,.276,.038,.071)
        b.box(ALLOY,.741,y+.02,-3.027,.213,.011,.064)
    b.box(NAVY,-.958,1.236,-2.202,.139,.106,.141)
    b.beam(CHROME,(-.958,1.266,-2.202),(-.958,2.013,-2.373),.033)
    b.lathe((-.958,2,-2.373),'y',1,8,(-.026,.058),(NAVY,.043,.066),
            (ICE,.127,.066),(STEEL,.15,.046),(TRIM,.15,0))


def boat_seat(m,i,x,z):
    p = m.part('seat'+str(i),(x,1.04,z))
    p.lathe((x,.683,z),'y',1,10,(0,.188),(STEEL,.038,.183),(ALLOY,.063,.09),
            (CHROME,.192,.09),(BLACK,.218,.164),(RUBBER,.265,.22))
    fairing(p,(NAVY,SEA,FOAM,WHITE,BONE),(z-.288,.292,.919,1.038,.042,.027),
            (z+.197,.309,.923,1.038,.046,.037),(z+.289,.253,.941,1.038,.035,.025),x=x)
    p.box(BONE,x,1.026,z,.394,.028,.426)
    p.box(NAVY,x,1.313,z-.29,.596,.644,.131,-11)
    p.box(FOAM,x,1.352,z-.244,.558,.595,.129,-11)
    p.box(BONE,x,1.327,z-.184,.369,.533,.073,-11)
    p.box(SEA,x,1.518,z-.186,.375,.06,.02,-11)
    for k in range(4):
        p.box('d2b594',x,1.156+k*.067,z-.11-k*.013,.334,.009,.011,-11)
    for s in SIDES:
        p.box(FOAM,x+s*.253,1.329,z-.171,.105,.55,.154,-11)
        p.box(SEA,x+s*.252,1.323,z-.091,.091,.525,.018,-11)
        p.box(FOAM,x+s*.257,1.038,z,.109,.091,.427,6)
        p.box(ALLOY,x+s*.176,1.498,z-.416,.027,.09,.096)
    p.box(CHROME,x,1.524,z-.464,.394,.03,.044)


def helm(m):
    b = m.body
    fairing(b,(DEEP,NAVY,FOAM,SEA,NAVY),(1.118,.964,1.122,1.428,.085,.052),
            (1.376,1.068,1.053,1.471,.101,.072),(1.68,.86,1.217,1.383,.096,.048))
    b.box(BLACK,.52,1.432,1.121,.509,.217,.132)
    b.box(TRIM,.52,1.545,1.08,.543,.028,.184)
    for x in (.404,.636):
        b.lathe((x,1.444,1.052),'z',-1,16,(0,.088),(CHROME,.017,.081),(INK,.017,0))
        for i in range(10):
            a = radians(i*29-39)
            b.box(ICE if i<8 else CORAL,x+.059*cos(a),1.444+.059*sin(a),1.032,.017,.006,.004,i*29-39,'z')
        b.beam(CORAL,(x,1.444,1.028),(x+.042,1.455,1.028),.007)
    b.box(GRAPHITE,.52,1.396,1.012,.084,.067,.148)
    steering(m,.52,1.44,.93,.194,CORAL)
    b.box(BLACK,0,1.488,1.142,.335,.172,.085)
    b.decal(0,1.5,1.097,.29,.126,-1,5)
    for i in range(4):
        b.box(MINT if i<3 else CORAL,i*.064-.095,1.339,1.108,.043,.026,.031)
    b.box(TEAK,-.536,1.292,1.111,.66,.156,.023)
    b.box(CHROME,-.527,1.304,1.089,.196,.027,.042)
    b.box(NAVY,.939,1.09,.707,.19,.233,.376)
    b.beam(CHROME,(.939,1.194,.707),(.939,1.376,.829),.038)
    b.box(BLACK,.939,1.386,.829,.115,.077,.11,-31)
    b.box(CORAL,.875,1.392,.821,.016,.043,.048,-31)
    # 折角前风挡延伸到两侧，玻璃和固定框架分组。
    g = m.part('windscreen')
    for s in SIDES:
        low = [(0,1.381,1.671),(s*.864,1.34,1.597),(s*1.121,1.313,1.285),(s*1.19,1.26,.136)]
        top = [(0,1.906,1.043),(s*.839,1.886,.999),(s*1.097,1.784,.733)]
        for i in range(2):
            g.face(GLASS,low[i],low[i+1],top[i+1],top[i],normal=(s,0,1))
            b.beam(BLACK,low[i],low[i+1],.042)
            b.beam(CHROME,top[i],top[i+1],.039)
            b.beam(NAVY,low[i+1],top[i+1],.036)
        g.face('4194b56a',low[2],low[3],top[2],normal=(s,0,0))
        b.beam(CHROME,top[2],low[3],.037)
        b.beam(NAVY,low[2],low[3],.048)
    b.beam(TRIM,low[0],top[0],.028)


def outboard(m):
    b = m.body
    fairing(b,(INK,GRAPHITE,NAVY,DEEP,TRIM),(-3.242,.212,.921,1.469,.075,.092),
            (-3.121,.302,.815,1.61,.064,.116),(-2.719,.298,.842,1.627,.078,.103),
            (-2.6,.202,.947,1.49,.061,.108))
    b.box(STEEL,0,1.353,-3.245,.331,.132,.026)
    for i in range(3):
        b.box(INK,0,1.31+i*.043,-3.263,.294,.024,.014)
    for s in SIDES:
        b.beam(STEEL,(s*.146,.723,-2.45),(s*.146,.941,-2.815),.138)
        b.box(SEA,s*.303,1.272,-2.913,.013,.184,.405,12)
        b.box(CORAL,s*.309,1.123,-2.944,.014,.039,.372,12)
        for i in range(3):
            b.box(FOAM,s*.314,1.28-i*.014,-2.838-i*.062,.014,.126,.029,-22)
    fairing(b,(INK,BLACK,TRIM,GRAPHITE,BLACK),(-3.088,.076,.192,.882,.029,.078),
            (-2.857,.11,.132,.937,.043,.086),(-2.669,.053,.213,.869,.02,.082))
    b.box(TRIM,0,.524,-2.951,.417,.045,.551)
    b.lathe((0,.248,-3.098),'z',1,10,(-.049,.07),(STEEL,.063,.11),(TRIM,.311,.101),(NAVY,.482,0))
    p = m.part('propeller',PROP)
    p.lathe(PROP,'z',1,10,(-.113,0),(STEEL,-.081,.049),(BRASS,-.043,.069),
            (ALLOY,.053,.068),(STEEL,.064,0))
    for i in range(3):
        a = i*tau/3
        def blade(r,t,d):
            return orbit(PROP,'z',d,r*cos(a)-t*sin(a),r*sin(a)+t*cos(a))
        for r,w,t in ((.047,.024,0),(.154,.067,.015),(.206,.055,.042),(.22,.016,.052)):
            q = [blade(r,t+j*w,j*w*.56+k*.008) for j,k in ((-1,-1),(1,-1),(1,1),(-1,1))]
            if r>.047:
                band(p,prev,q,[STEEL,CHROME,ALLOY,SILVER])
            prev = q
        p.face(ALLOY,*prev)


def speedboat(m):
    hull(m.body)
    deck(m)
    for i in range(4):
        boat_seat(m,i,SIDES[i%2]*.52,.55 if i<2 else -.76)
    helm(m)
    outboard(m)


# 两轮车共用空心轮辋、轮毂、刹车盘和挡泥板。轴向深度为 X，局部角从 +Y 转向 +Z。
RUBY, SCARLET, WINE = 'd02333','ff493a','7a122b'
JADE, TURQUOISE, TEAL = '10bba3','58f1cc','147475'
MOTO_AXLE, BIKE_AXLE = (0,.36,.79),(0,.345,.602)
MOTO_CRANK, BIKE_CRANK = (0,.331,-.066),(0,.308,-.086)


def disc(p,center,x,r):
    p.lathe(center,'x',1,16,(x-.007,r*.69),(STEEL,x-.007,r),(ALLOY,x,r),
            (SILVER,x,r*.69),(GRAPHITE,x-.007,r*.69))
    for i in range(16):
        a = tau*i/16
        p.face(GRAPHITE,*(orbit(center,'x',x+.001,r*k*cos(t),r*k*sin(t))
               for k,t in ((.79,a-.044),(.9,a-.012),(.9,a+.066),(.79,a+.034))),normal=(1,0,0))
        if i%4 == 0:
            p.beam(STEEL,orbit(center,'x',x-.004,.015*cos(a),.015*sin(a)),
                   orbit(center,'x',x-.004,r*.74*cos(a+.24),r*.74*sin(a+.24)),r*.137,.006)


def running_gear(m,motor):
    front = MOTO_AXLE if motor else BIKE_AXLE
    fork = m.part('fork',front)
    for i in range(2):
        c = (0,front[1],front[2]*SIDES[i])
        p = m.part('wheel'+str(i),c)
        if motor:
            d = .097 if i else .076
            p.lathe(c,'x',1,24,(-.56*d,.214),(GRAPHITE,-.79*d,.23),(RUBY,-.81*d,.242),
                    (BLACK,-d,.307),(RUBBER,-.72*d,.345),('30343c',-.31*d,.36),
                    (RUBBER,.31*d,.36),('30343c',.72*d,.345),(RUBBER,d,.307),
                    (BLACK,.81*d,.242),(SCARLET,.79*d,.23),(GRAPHITE,.56*d,.214),(INK,-.56*d,.214))
            # 五对偏转的铸造辐条，留空轮心可见内侧刹车盘。
            for j in range(5):
                a = tau*j/5
                for s in SIDES:
                    t = a+.14+s*.192
                    p.beam(STEEL if s>0 else GRAPHITE,orbit(c,'x',0,.042*cos(a),.042*sin(a)),
                           orbit(c,'x',s*.012,.222*cos(t),.222*sin(t)),.027,.036)
            p.lathe(c,'x',1,10,(-.156,0),(ALLOY,-.156,.029),(TRIM,-.061,.059),
                    (BLACK,.064,.059),(TRIM,.159,.031),(ALLOY,.159,0))
            disc(p,c,.093,.134 if i else .166)
            if i:
                p.lathe(c,'x',-1,12,(.102,.027),(TRIM,.104,.107),(STEEL,.12,.104),(GRAPHITE,.12,.026))
        else:
            p.lathe(c,'x',1,24,(-.012,.272),(TRIM,-.018,.293),(CHROME,-.018,.304),
                    (TEAK,-.027,.325),(BLACK,-.019,.34),(RUBBER,-.009,.345),
                    (BLACK,.009,.345),(RUBBER,.019,.34),(BLACK,.027,.325),
                    (TEAK,.018,.304),(CHROME,.018,.293),(TRIM,.012,.272),(BLACK,-.012,.272))
            p.lathe(c,'x',1,8,(-.081,0),(ALLOY,-.081,.013),(TRIM,-.032,.029),
                    (SILVER,.032,.029),(TRIM,.078,.012),(ALLOY,.078,0))
            for j in range(24):
                a,s = tau*j/24,SIDES[j%2]
                t = a+(.573 if j%4<2 else -.573)
                p.beam(ALLOY if s>0 else STEEL,orbit(c,'x',s*.026,.024*cos(t),.024*sin(t)),
                       orbit(c,'x',s*.006,.277*cos(a),.277*sin(a)),.004)
            disc(p,c,.044,.079)
            if i:
                p.lathe(c,'x',-1,12,(.035,.019),(TRIM,.046,.056),(STEEL,.06,.052),(ALLOY,.06,.012))
        for s in SIDES:
            p.box(BRASS if motor else AMBER,*add(c,(s*(.063 if motor else .018),.227 if motor else .259,0)),
                  .006,.013 if motor else .042,.044)
    return fork


def fender(p,center,r,w,lo,hi,count,color,edge):
    for i in range(count+1):
        a = radians(lo+(hi-lo)*i/count)
        q = [orbit(center,'x',x*w,(r+v*w)*cos(a),(r+v*w)*sin(a))
             for x,v in ((-1,0),(1,0),(1,.205),(-1,.205))]
        if i:
            band(p,prev,q,(edge,BLACK,edge,color))
        else:
            p.face(edge,*q[::-1])
        prev = q
    p.face(edge,*prev)


def handlebars(f,y,z,w,accent):
    # 车把、刹把、线缆都跟前叉转向，握把末端控制整车宽。
    d = 1 if w>.4 else .73
    f.box(GRAPHITE,0,y-.049*d,z+.046*d,w*.82,.032*d,.032*d)
    for s in SIDES:
        a = (s*w*.41,y-.049*d,z+.046*d)
        t = (s*w*.69,y,z)
        f.beam(TRIM,a,t,.032*d)
        f.lathe((0,y,z),'x',s,8,(w*.671,.018*d),(STEEL,w*.706,.032*d),
                (BLACK,w*.903,.032*d),(accent,w*.951,.032*d),(RUBBER,w,.028*d),(INK,w,0))
        f.box(BLACK,s*.637*w,y+.005,z+.011*d,.061*d,.067*d,.081*d)
        f.box(accent,s*.637*w,y+.008,z-.03*d,.024*d,.018*d,.01*d)
        elbow = (s*.72*w,y+.006*d,z+.108*d)
        f.beam(TRIM,(s*.644*w,y,z+.025*d),elbow,.019*d)
        f.beam(ALLOY,elbow,(s*.938*w,y-.032*d,z+.086*d),.016*d)
        f.beam(INK,elbow,(s*.247*w,y-.11*d,z+.172*d),.009*d)
        f.beam(INK,(s*.247*w,y-.11*d,z+.172*d),(s*.17*w,y-.273*d,z+.126*d),.009*d)
    f.box(TRIM,0,y-.047*d,z+.046*d,.147*d,.056*d,.071*d)


# 「赤隼」：双梁车架、裸露双缸、倒置前减震和短尾。
def motor_drive(m):
    b = m.body
    fairing(b,(INK,BLACK,GRAPHITE,STEEL,TRIM),(-.35,.128,.277,.49,.042,.052),
            (-.13,.193,.19,.586,.051,.081),(.19,.19,.207,.56,.052,.064),(.301,.136,.316,.53,.039,.05))
    b.box(BLACK,0,.58,.272,.351,.296,.072,-17)
    for i in range(7):
        b.box(STEEL,0,.476+i*.035,.355-i*.011,.302,.013,.02,-17)
    crank = m.part('crank',MOTO_CRANK)
    for s in SIDES:
        # 缸体散热翅、曲轴箱、两路排气歧管。
        b.box(TRIM,.094*s,.616,.041,.162,.308,.208,12)
        for i in range(5):
            b.box(ALLOY,s*.097,.551+.041*i,.031+.009*i,.185,.014,.231,12)
        b.lathe((0,.389,-.031),'x',s,12,(.151,.144),(BLACK,.193,.151),(STEEL,.213,.126),
                (GRAPHITE,.224,.117),(TRIM,.224,.084),(BLACK,.227,.076),(COPPER,.227,0))
        for i in range(6):
            a = i*tau/6
            b.box(SILVER,s*.224,.389+.104*cos(a),-.031+.104*sin(a),.012,.014,.014)
        path = [(s*x,y,z) for x,y,z in ((.109,.632,.13),(.125,.565,.224),(.146,.328,.325),
                (.142,.195,.22),(.15,.159,-.068),(.205,.213,-.293),(.218,.276,-.455))]
        for i,(a,d) in enumerate(zip(path,path[1:])):
            tube(b,COPPER if i<3 else STEEL,lerp(a,d,-.06),lerp(a,d,1.06),.035,8)
        # 抬升的消音器尾口与隔热片。
        c = (s*.224,.287,-.449)
        b.lathe(c,'z',-1,10,(-.067,.034),(STEEL,.018,.084),(TRIM,.328,.091),
                (ALLOY,.362,.088),(BLACK,.403,.076),(STEEL,.406,.058),(HOLE,.339,.053),(INK,.339,0))
        b.box(GRAPHITE,s*.305,.299,-.617,.025,.069,.25)
        b.box(SCARLET,s*.319,.303,-.634,.006,.018,.174)
        b.beam(BLACK,(s*.139,.356,-.133),(s*.135,.36,-.79),.081,.048)
        b.beam(STEEL,(s*.125,.581,-.273),(s*.132,.362,-.717),.056,.043)
        b.beam(TRIM,(s*.121,.412,-.24),(s*.152,.881,.416),.078,.039)
        b.beam(RUBY,(s*.131,.522,-.25),(s*.148,.817,-.789),.044,.029)
        b.beam(WINE,(s*.138,.401,-.222),(s*.151,.822,-.626),.031,.023)
        a,d = (s*.131,.423,-.642),(s*.159,.762,-.374)
        tube(b,BLACK,a,d,.031)
        for i in range(6):
            tube(b,BRASS,lerp(a,d,.21+i*.108),lerp(a,d,.252+i*.108),.037)
        # 左右脚踏同轴，踏杆、滚花和端盖属于 crank。
        crank.beam(GRAPHITE,(s*.147,.409,-.146),(s*.248,.331,-.066),.044)
        crank.lathe(MOTO_CRANK,'x',s,8,(.217,.021),(STEEL,.264,.026),
                    (BLACK,.347,.028),(SILVER,.357,.024),(TRIM,.357,0))
        for i in range(3):
            crank.box(STEEL,s*(.279+.024*i),.359,-.066,.009,.008,.029)
    for y in (.258,.461):
        b.beam(STEEL,(-.109,y,-.79),(-.109,y-.021,-.174),.012,.016)
    b.box(RUBY,.109,.481,-.751,.059,.073,.098,11)


def motorcycle(m):
    b = m.body
    f = running_gear(m,True)
    motor_drive(m)
    fender(f,MOTO_AXLE,.38,.098,-61,71.8,12,RUBY,SCARLET)
    fender(b,(0,.36,-.79),.386,.107,-36,66,9,GRAPHITE,BLACK)
    f.box(RUBY,.112,.437,.661,.054,.122,.065,-25)
    for s in SIDES:
        x = s*.129
        a,d = (x,.35,.795),(x,1.156,.494)
        tube(f,CHROME,a,d,.026,8)
        tube(f,BLACK,a,lerp(a,d,.31),.041,8)
        tube(f,BRASS,lerp(a,d,.48),d,.039,8)
        for i in (.29,.496,.883,.982):
            tube(f,GRAPHITE,lerp(a,d,i-.018),lerp(a,d,i+.018),.046,8)
        f.beam(WINE,(x,.521,.732),(s*.085,.738,.847),.043,.026)
        f.beam(ALLOY,(x,1.117,.513),(s*.048,1.141,.409),.038)
        f.beam(BLACK,(x,.362,.79),(x,.452,.649),.026)
    f.box(TRIM,0,1.045,.53,.335,.061,.129,-21)
    handlebars(f,1.194,.363,.455,SCARLET)
    # 跑车油箱、侧整流板、进气鳃和上挑的双色尾壳。
    scheme = (BLACK,WINE,RUBY,SCARLET,RUBY)
    fairing(b,scheme,(-.149,.119,.692,.851,.048,.042),(-.022,.191,.635,1.003,.069,.091),
            (.164,.223,.592,1.064,.068,.098),(.329,.176,.674,1.031,.049,.062),(.472,.113,.831,.97,.032,.048))
    b.lathe((0,1.053,.176),'y',1,12,(-.028,.071),(ALLOY,.009,.067),(TRIM,.016,.054),(BLACK,.016,0))
    b.box(CHROME,0,1.071,.174,.028,.006,.048)
    fairing(b,scheme,(-1.023,.091,.896,.968,.031,.027),(-.825,.173,.766,.975,.058,.044),
            (-.503,.188,.706,.881,.045,.056),(-.286,.137,.645,.797,.04,.051),(.017,.148,.639,.827,.038,.049))
    p = m.part('seat0',(0,.85,-.21))
    fairing(p,(HOLE,WINE,INK,RUBBER,BLACK),(-.781,.127,.897,.985,.038,.039),
            (-.576,.174,.814,.961,.041,.046),(-.392,.181,.738,.85,.035,.029),
            (-.074,.119,.761,.85,.029,.021),(-.018,.106,.814,.931,.023,.044))
    for i in range(4):
        p.box('39363d',0,.852,-.354+i*.067,.189-i*.012,.005,.009)
    for s in SIDES:
        q = [(s*x,y,z) for x,y,z in ((.196,.679,-.107),(.209,.491,.244),(.191,.909,.493),(.239,.931,.115))]
        plate(b,RUBY,WINE,q,(s*.062,0,0))
        b.beam(WHITE,(s*.242,.897,.085),(s*.202,.876,.461),.048,.015)
        b.beam(WINE,(s*.236,.846,.083),(s*.214,.815,.414),.027,.017)
        for i in range(3):
            b.box(INK,s*(.231-.004*i),.726-i*.015,.135+i*.069,.02,.123,.044,-27)
        b.beam(WHITE,(s*.184,.862,-.793),(s*.19,.793,-.5),.032,.012)
        b.beam(TRIM,(s*.11,.888,-.906),(s*.179,.874,-.98),.019)
        m.turn(s).box(AMBER,s*.177,.874,-.99,.061,.037,.056)
    b.box(BLACK,0,.928,-1.021,.179,.067,.049)
    m.part('tail').box(RED,0,.932,-1.05,.162,.043,.022)
    b.beam(TRIM,(0,.884,-.911),(0,.748,-1.124),.028,.054)
    b.box(BLACK,0,.696,-1.14,.194,.127,.029,15)
    b.box(BONE,0,.693,-1.155,.168,.087,.008,15)

    # 固定双目灯罩和风挡；前叉在整流罩后方转动。
    fairing(b,scheme,(.42,.128,.898,1.116,.056,.066),(.561,.237,.885,1.187,.071,.078),
            (.735,.224,.859,1.139,.057,.064),(.907,.14,.888,1.001,.04,.038))
    b.box(TRIM,0,1.166,.531,.218,.107,.064,-16)
    b.box(INK,0,1.17,.495,.192,.089,.013,-16)
    for i in range(7):
        b.box(MINT if i<5 else AMBER,(i-3)*.022,1.168,.486,.014,.014+i*.005,.006,-16)
    for s in SIDES:
        q = [(s*x,y,z) for x,y,z in ((.013,.941,.923),(.161,.963,.901),(.235,1.084,.759),(.082,1.029,.897))]
        plate(b,BLACK,WINE,q,(0,0,.047))
        u,v,t,w = q
        m.lamp(s).face(ICE,*[add(a,(0,.004,.008)) for a in
                       (lerp(u,w,.29),lerp(v,t,.31),lerp(v,t,.87),lerp(u,w,.61))],normal=(s,0,1))
        m.lamp(s).beam('78d8ff',lerp(v,t,.071),lerp(v,t,.83),.017)
        m.turn(s).box(AMBER,s*.224,1.04,.749,.026,.062,.073,20)
        low = [(0,1.046,.838),(s*.2,1.11,.701)]
        high = [(0,1.406,.582),(s*.147,1.352,.51)]
        m.part('windscreen').face('4376958c',*low,*high[::-1],normal=(s,0,1))
        b.beam(BLACK,low[1],high[1],.024)
        b.beam(BLACK,(s*.193,1.147,.611),(s*.35,1.415,.495),.019)
        b.box(INK,s*.376,1.428,.502,.144,.084,.069)
        b.box('9dc4cf',s*.376,1.427,.466,.123,.064,.009)
        b.box(RUBY,s*.376,1.434,.539,.12,.058,.012)


# 「薄荷」：细管旅行车、棕边胎、皮鞍、黄铜铃和后架帆布包。
def pedals(m):
    b = m.body
    c = BIKE_CRANK
    p = m.part('crank',c)
    p.lathe(c,'x',-1,16,(.049,.074),(STEEL,.049,.105),(ALLOY,.063,.104),
            (GRAPHITE,.063,.073),(BLACK,.049,.074))
    for i in range(5):
        a = i*tau/5
        p.beam(TRIM,(-.055,c[1],c[2]),orbit(c,'x',-.055,.088*cos(a),.088*sin(a)),.019,.012)
        p.box(CHROME,*orbit(c,'x',-.066,.085*cos(a),.085*sin(a)),.008,.011,.011)
    for s in SIDES:
        b.beam(BLACK,(-.056,.345+s*.051,-.602),(-.056,.308+s*.105,-.086),.013,.012)
        b.beam(STEEL,(-.063,.345+s*.051,-.602),(-.063,.308+s*.105,-.086),.006,.003)
        # 两曲柄同一横轴，相差半圈。每个踏板前后均有反光片。
        p.lathe(c,'x',s,8,(.013,.02),(STEEL,.077,.024),(ALLOY,.086,.016),(BLACK,.086,0))
        foot = (s*.094,.308-s*.064,-.086+s*.159)
        p.beam(GRAPHITE,(s*.073,.308,-.086),foot,.023,.017)
        p.box(BLACK,s*.144,foot[1],foot[2],.122,.022,.071)
        for t in SIDES:
            p.box(STEEL,s*.152,foot[1],foot[2]+t*.031,.109,.029,.01)
            p.box(AMBER,s*.152,foot[1],foot[2]+t*.037,.078,.016,.004)


def bicycle(m):
    b = m.body
    f = running_gear(m,False)
    pedals(m)
    # 三角车架和双色金属接头。
    head,neck,post = (0,.812,.483),(0,1.022,.435),(0,.767,-.192)
    tube(b,JADE,head,neck,.037,8)
    tube(b,JADE,BIKE_CRANK,head,.034,8)
    tube(b,TEAL,BIKE_CRANK,post,.029,8)
    tube(b,JADE,post,lerp(head,neck,.619),.026,8)
    tube(b,CHROME,post,(0,.894,-.222),.021,8)
    for a,d,r in ((head,neck,.039),(BIKE_CRANK,head,.036),(post,lerp(head,neck,.619),.029),
                  (BIKE_CRANK,post,.031)):
        for u,v,tone in ((.006,.089,TEAL),(.104,.126,BONE),(.854,.934,TURQUOISE),(.934,.989,TEAL)):
            tube(b,tone,lerp(a,d,u),lerp(a,d,v),r,8)
    for i in range(3):
        tube(b,BONE,lerp(BIKE_CRANK,head,.48+i*.058),lerp(BIKE_CRANK,head,.512+i*.058),.036)
    b.lathe(BIKE_CRANK,'x',1,10,(-.043,0),(TEAL,-.043,.048),(JADE,.042,.048),(TEAL,.042,0))
    fender(f,BIKE_AXLE,.362,.04,-57,75.25,13,TEAL,ALLOY)
    fender(b,(0,.345,-.602),.351,.035,-110,60,17,TEAL,ALLOY)
    for s in SIDES:
        a,d = (s*.066,.345,.602),(s*.052,.793,.491)
        tube(f,JADE,a,d,.018)
        tube(f,CHROME,lerp(a,d,.48),lerp(a,d,.898),.021)
        tube(f,TEAL,lerp(a,d,.447),lerp(a,d,.52),.024)
        f.beam(ALLOY,a,(s*.039,.495,.933),.008)
        rear = (s*.071,.345,-.602)
        tube(b,JADE,rear,(s*.035,.309,-.086),.015)
        tube(b,JADE,rear,(s*.023,.73,-.189),.014)
        b.beam(ALLOY,rear,(s*.033,.41,-.95),.009)
        b.beam(INK,rear,(s*.107,.758,-.795),.014)
        b.beam(INK,rear,(s*.107,.758,-.433),.014)
        b.beam(INK,(s*.107,.754,-.449),(s*.014,.785,-.194),.012)
        b.box(TRIM,s*.108,.755,-.649,.016,.021,.493)
        b.box(BLACK,s*.066,.345,-.602,.018,.047,.052)
        f.box(TRIM,s*.065,.345,.602,.016,.047,.054)
    b.box(COPPER,.049,.419,-.589,.024,.032,.053,-21)
    f.box(COPPER,.048,.401,.551,.023,.047,.035,-36)
    f.box(TEAL,0,.793,.491,.136,.048,.067)
    tube(f,STEEL,(0,.79,.49),(0,1.136,.414),.024,8)
    f.beam(TRIM,(0,1.115,.416),(0,1.147,.496),.046)
    handlebars(f,1.186,.459,.33,COPPER)
    f.box(BLACK,.173,1.185,.48,.029,.072,.039)
    f.lathe((.173,1.21,.48),'y',1,10,(0,.023),(COPPER,.016,.044),(BRASS,.043,.042),
            ('ffd782',.062,.028),(BRASS,.07,0))
    f.box(STEEL,.211,1.231,.444,.045,.01,.019)
    b.beam(TRIM,(0,.944,.443),(0,.886,.591),.027)
    b.box(BLACK,0,.917,.601,.196,.102,.101)
    for s in SIDES:
        lens(m,s,s*.048,.916,.668,.04)
    # 双轨皮鞍、工具包、尾灯、斜管水壶。
    p = m.part('seat0',(0,.94,-.23))
    fairing(p,(INK,OAK,COPPER,TEAK,OAK),(-.376,.062,.889,.928,.022,.011),
            (-.323,.104,.876,.94,.025,.019),(-.214,.075,.887,.94,.021,.015),
            (-.14,.039,.901,.94,.012,.012),(-.081,.032,.911,.939,.009,.01))
    for s in SIDES:
        p.beam(STEEL,(s*.062,.89,-.333),(s*.023,.868,-.219),.013)
        p.beam(STEEL,(s*.023,.868,-.219),(s*.027,.916,-.118),.012)
        p.box(BRASS,s*.084,.922,-.322,.014,.014,.012)
    p.box(TRIM,0,.868,-.221,.086,.041,.063)
    for i in range(5):
        b.box(TRIM,0,.755,-.871+i*.116,.216,.017,.018)
    fairing(b,(OAK,TEAK,'bc8144',PLY,BONE),(-.822,.132,.767,.919,.024,.043),
            (-.571,.132,.767,.919,.024,.043))
    for x in (-.086,.086):
        b.box(OAK,x,.923,-.695,.028,.012,.259)
        b.box(OAK,x,.844,-.825,.028,.155,.009)
        b.box(BRASS,x,.864,-.834,.033,.03,.01)
    b.box(BLACK,0,.731,-.896,.141,.071,.049)
    m.part('tail').box(RED,0,.732,-.925,.119,.049,.016)
    a,d = (0,.481,.04),(0,.654,.234)
    for t in (.21,.72):
        b.beam(TRIM,lerp(a,d,t),lerp(BIKE_CRANK,head,.29+t*.346),.014,.036)
    b.beam(INK,a,d,.045,.079)
    for u,v,tone,r in ((.013,.153,ALLOY,.043),(.153,.635,BONE,.042),(.635,.78,CORAL,.039),
                       (.78,.911,BONE,.034),(.911,1,BLACK,.022)):
        tube(b,tone,lerp(a,d,u),lerp(a,d,v),r,8)


def bounds(points):
    return tuple((min(axis),max(axis)) for axis in zip(*points))


def verify(build,data):
    # 对最终 JSON 的整数坐标检查，而非浮点建模数据。三角扇按渲染器约定复写第四点。
    seen,vertices = set(),{}
    for name,part in data.items():
        assert set(part)=={'pivot','faces'} and part['faces']
        assert len(part['pivot'])==3 and all(isfinite(x) for x in part['pivot'])
        points = vertices[name] = set()
        for f in part['faces']:
            assert len(f)==14 and all(type(x)==int for x in f)
            assert 0<f[0]<=0xffffffff and f[0]&255 and (f[1]==0 or f[1]==5 and name=='body')
            if name=='windscreen':
                assert f[0]&255<255
            q = tuple(zip(f[2::3],f[3::3],f[4::3]))
            a,b,c,d = q
            n = cross(sub(b,a),sub(c,a))
            assert any(n) and (c==d or sum(x*y for x,y in zip(n,cross(sub(c,a),sub(d,a))))>0),(name,q)
            key = tuple(sorted(set(q)))
            assert key not in seen,(name,q)
            seen.add(key)
            points.update(q)
    groups = {'body','left','right','tail','seat0'}
    pivots = {}
    if build==gunship:
        base = json.loads((OUT/'helicopter.json').read_text(encoding='utf-8'))
        groups.update(base)
        pivots.update({name:tuple(part['pivot']) for name,part in base.items()})
        pivots.update(gunshipMount=MOUNT,gunshipBarrel=MOUNT,podL=(1.38,.83,.34),podR=(-1.38,.83,.34))
        for name in ('rotor','tailRotor'):
            assert data[name]==base[name]
        for i in range(4):
            assert any(f[0]&255<255 for f in data['door'+str(i)]['faces'])
        for name,x,y,z in (('gunshipBarrel',0,780,3420),('gunshipMount',260,780,3230),
                           ('podL',1380,830,1360),('podR',-1380,830,1360)):
            tip = [(u,v) for u,v,w in vertices[name] if w==z]
            assert max(w for u,v,w in vertices[name])==z and len(tip)>=8
            assert all((2*x-u,2*y-v) in tip for u,v in tip),name
        assert bounds(vertices['body'])==((-1626,1626),(0,2510),(-5250,2550))
        print('  含主桨静姿',bounds(set.union(*vertices.values())))
        expected = ((-1626,1626),(0,2510),(-5250,3420))
    elif build==speedboat:
        groups.update(('windscreen','turnL','turnR'))
        pivots.update(steering=(.52,1.44,.93),propeller=PROP)
        pivots.update({'seat'+str(i):(.52*SIDES[i%2],1.04,.55 if i<2 else -.76) for i in range(4)})
        assert max(hypot(u,v-248) for u,v,w in vertices['propeller'])<232
        assert any(y==480 for x,y,z in vertices['body']) and len(seen)<=5000
        expected = ((-1300,1300),(0,2150),(-3300,3300))
    else:
        if build==motorcycle:
            groups.update(('windscreen','turnL','turnR'))
            front = MOTO_AXLE
            pivots.update(seat0=(0,.85,-.21),crank=MOTO_CRANK)
            expected = ((-455,455),(0,1470),(-1170,1170))
        else:
            front = BIKE_AXLE
            pivots.update(seat0=(0,.94,-.23),crank=BIKE_CRANK)
            expected = ((-330,330),(0,1280),(-960,960))
        pivots.update(fork=front,wheel0=front,wheel1=(0,front[1],-front[2]))
        for name in ('wheel0','wheel1','crank'):
            x,y,z = [round(1000*v) for v in pivots[name]]
            r = max(hypot(v-y,w-z) for u,v,w in vertices[name])
            if name=='crank':
                assert r<y
            else:
                assert abs(r-y)<1 and bounds(vertices[name])[1:]==((0,2*y),(z-y,z+y))
        assert 1500<=len(seen)<=3500
    groups.update(pivots)
    assert set(data)==groups,set(data)^groups
    for name,pivot in pivots.items():
        assert tuple(data[name]['pivot'])==pivot,(name,pivot)
        if name.startswith('seat'):
            assert any(all(v==round(pivot[1]*1000) for v in f[3::3]) for f in data[name]['faces'])
    box = bounds(set.union(*(q for name,q in vertices.items() if name!='rotor')))
    assert box==expected,(build.__name__,box)
    print(' ',len(data),'组',len(seen),'面，边界（不含主桨，毫米）',box)
    print(' ',','.join(data))


def main():
    assets = {}
    for build in (gunship,speedboat,motorcycle,bicycle):
        m = Model()
        build(m)
        lines = ['"'+name+'":'+json.dumps(vars(p),separators=(',',':')) for name,p in m.parts.items()]
        text = '{\n'+',\n'.join(lines)+'\n}\n'
        print(build.__name__)
        verify(build,json.loads(text))
        assets[OUT/(build.__name__+'.json')] = text.encode('utf-8')
    for path,raw in assets.items():
        if not path.exists() or path.read_bytes()!=raw:
            path.write_bytes(raw)


if __name__=='__main__':
    main()
