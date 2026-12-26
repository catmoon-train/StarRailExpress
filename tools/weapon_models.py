"""静态枪族；以握把上端附近为原点，枪口朝 -Z。"""
from weapon_atlas import Model

SRE = 'starrailexpress'
NR = 'noellesroles'
SE = 'stupid_express'
# 机匣、金属镶边、握片、镜片
FINISH = {
    'revolver': '556980 d6a558 955339 83e4fe',
    'standard_revolver': '8294a7 c0d2dd 453e41 86ebcf',
    'once_revolver': '8f7861 f7bd5b 7d482f feb951',
    'bandit_revolver': '514347 b86542 683f34 e66148',
    'patroller_revolver': '356a89 b8cfda 32455a 80ecfa',
    'sheriff_revolver': '243f69 f1be60 865035 fdde87',
    'silenced_revolver': '394451 789781 33403c b4e985',
    'executioner_gun': '672d40 d0ac72 321f2b f4525b',
    'zero_one_five_gun': 'd8e0dc 37b8be 273c4e a2ffff',
    'door_exorcist_revolver': 'e5dfca f4b447 503747 80fcfa',
    'derringer': 'b1bcca dca760 8e5331 ffd27e',
    'desperado_gun': '745963 eb8c47 65392b fbc77b',
    'short_shotgun': '536875 c98342 9a5533 ffab62',
    'sniper_rifle': '647974 d5b870 53483c 8deae1',
    'fire_gun': '943a29 f49d37 743523 ffdc67',
    'flamethrower': 'b44a32 f1af49 713a27 ffe16e',
    'trapper_net_gun': '287472 f8a949 254553 94ffdb',
    'halloween_fright_gun': '624181 f28338 503656 b8ff62',
    'chair_shock_gun': '3859a0 dba46a 173863 66faff',
    'chair_cannon': '586679 c3924d 765843 ffbc62',
}


def sides(mat): return {'east':mat,'west':mat}


def grip(m,short=False):
    b = m.box
    pivot = ('x',-22.5,(0,-.5,2))
    bottom = -3.99 if short else -5.1
    b('black',-.86,bottom,1.06,.86,.32,3.27,rot=pivot)
    b('grip',-.96,bottom+.27,1.22,.96,-.82,3.16,rot=pivot)
    b('trim',-1,bottom,1.02,1,bottom+.29,3.31,rot=pivot)
    b('iron',-.93,bottom-.27,.98,.93,bottom,3.34,rot=pivot)
    b('trim',-1.01,bottom+.65,1.79,1.01,bottom+1.13,2.27,rot=pivot)
    b('iron',-.37,-2.38,-1.31,.37,-.42,-.95)
    b('iron',-.35,-2.51,-1.28,.35,-2.17,2.08)
    b('trim',-.21,-1.96,.08,.21,-.52,.49,rot=('x',22.5,(0,-.6,.25)))


def muzzle(m,z,r,y,x=0,mat='iron'):
    m.tube(mat,z,z+.65,r,x,y)
    a = r*.72
    m.box('black',x-a,y-a,z-.06,x+a,y+a,z+.03,faces={'north':'bore'})


def pistol(m):
    b,n = m.box,m.name
    small = n in ('derringer','desperado_gun')
    grip(m,small)
    b('iron',-1,-.98,-1.84,1,.41,3.19)
    b('hull',-.96,.2,-1,.96,1.97,3.02,faces=sides('panel'))
    b('steel',-.38,1.29,2.46,.38,2.34,3.36,rot=('x',22.5,(0,1.4,2.8)))
    b('trim',-1.04,-.74,1.9,1.04,-.21,2.47)
    if small:
        for y in (.14,1.31):
            m.tube('hull',-4.43,.37,.61,y=y)
            muzzle(m,-4.7,.64,y,mat='steel')
        b('trim',-.22,1.87,-4.23,.22,2.26,-3.69)
        b('trim',-.79,-.24,-2.13,.79,1.83,-1.77)
        return
    end = {'once_revolver':-5,'bandit_revolver':-6,'patroller_revolver':-6.8,'executioner_gun':-9.5,
           'door_exorcist_revolver':-9,'sheriff_revolver':-8.5,'silenced_revolver':-6}.get(n,-7.6)
    b('hull',-.81,.98,end,.81,2.13,2.39)
    b('trim',-.79,.32,end+.35,.79,.96,-1.63)
    b('steel',-.59,.86,end+.08,.59,1.05,-1.49)
    b('black',-.48,2.1,end+.31,.48,2.32,2.23)
    b('hull',-.24,2.28,end+.46,.24,2.88,end+1.05)
    b('glow',-.16,2.59,end+.97,.16,2.84,end+1.09)
    for s in (-1,1):
        x = .56*s
        b('iron',x-.16,2.1,1.45,x+.16,2.69,2.28)
    if n == 'zero_one_five_gun':
        b('hull',-1.16,-.06,end+.12,1.16,2.05,2.77,faces=sides('panel'))
        for z in (-4.8,-3.88,-2.96): b('glow',-1.21,.5,z,1.21,1.46,z+.34,rot=('x',22.5,(0,1,z)))
    if n == 'standard_revolver':
        b('iron',-.85,-.06,end+.41,.85,.53,-2.37,faces=sides('vents'))
    elif n == 'patroller_revolver':
        b('black',-.58,-.33,end+1.07,.58,.4,-2.32)
        b('steel',-.51,-.26,end+.85,.51,.33,end+1.16,faces={'north':'lens'})
        for i in range(3):
            z = end+1.4+i*.81
            b('glow',-.84,1.21,z,.84,1.66,z+.42)
    elif n == 'bandit_revolver':
        b('grip',-.85,.12,end+.65,.85,.7,-2.32)
        b('trim',-.44,1.8,2.9,.44,2.99,3.47,rot=('x',22.5,(0,2,3.1)))
    elif n == 'once_revolver':
        b('stripe',-.87,.76,end+.58,.87,2.21,end+1.5)
    elif n == 'executioner_gun':
        b('black',-1.03,-.6,end+.31,1.03,.28,-2.76,faces=sides('vents'))
        b('steel',-.46,-.91,end+.26,.46,-.49,-3.81)
    elif n == 'fire_gun':
        m.tube('trim',end-.64,end+.74,1.07,y=1.44)
        muzzle(m,end-.9,.95,1.44,mat='black')
        b('safety',-.45,-.66,end+.36,.45,.2,-2.88)
    if n != 'zero_one_five_gun':
        m.tube('black',-2.4,1.17,1.51,y=.49)
        m.tube('hull',-2.23,.95,1.58,y=.49)
        b('iron',-1.62,.17,-1.83,1.62,.81,.46)
        b('steel',-1.64,.29,-1.69,1.64,.5,.21)
        for z in (-2.34,.81): m.tube('trim',z,z+.21,1.61,y=.49)
    if n == 'silenced_revolver':
        m.tube('black',-10.83,end+.24,1.02,y=1.44)
        m.tube('trim',-7.07,-6.68,1.06,y=1.44)
        muzzle(m,-11.22,1.05,1.44)
    elif n != 'fire_gun': muzzle(m,end-.36,.83,1.44,mat='steel')
    if n in ('door_exorcist_revolver','sheriff_revolver','executioner_gun','fire_gun','halloween_fright_gun'):
        b('hull',-1.7,-.41,-1.55,1.7,1.39,.25,faces=sides('badge'))
        b('hull',-.83,-.09,end+.82,.83,.41,-2.12)
        for i in range(3):
            z = end+1.18+i*.87
            b('glow' if i==0 else 'trim',-.84,.93,z,.84,1.95,z+.29,rot=('x',22.5,(0,1.4,z)))
    if n == 'door_exorcist_revolver':
        b('trim',-.89,1.46,end+2.04,.89,3.18,end+2.53)
        b('trim',-.92,2.47,end+1.48,.92,2.86,end+3.09)
    if n == 'halloween_fright_gun':
        for z in (-4.65,-3.27): b('trim',-.39,2.17,z,.39,3.31,z+.64,rot=('x',-22.5,(0,2.2,z)))


def long_gun(m):
    b,n = m.box,m.name
    grip(m)
    b('iron',-1.08,-1.03,-3.1,1.08,1.6,3.68)
    b('hull',-1.19,-.54,-2.89,1.19,1.44,3.48,faces=sides('panel'))
    if n == 'short_shotgun':
        for x in (-.84,.84):
            m.tube('iron',-10.46,2.84,.82,x,1.48)
            muzzle(m,-10.66,.83,1.48,x,'steel')
        b('trim',-1.74,.69,-3.28,1.74,2.27,-2.63)
        b('grip',-1.47,-.51,-8.82,1.47,.86,-3.34)
        for i in range(6):
            z = -8.49+i*.79
            b('rubber',-1.51,-.56,z,1.51,.73,z+.26)
        b('steel',-.19,1.67,-10.32,.19,2.29,-2.95)
        b('glow',-.15,2.23,-10.01,.15,2.56,-9.41)
    elif n == 'sniper_rifle':
        b('hull',-1.05,-.41,-12.55,1.05,1.82,-3.06,faces=sides('vents'))
        b('black',-.82,1.73,-12.66,.82,2.12,3.97)
        b('rubber',-.94,-3.94,-5.91,.94,-.21,-3.34,faces=sides('bolts'))
        b('trim',-1,-4.11,-5.99,1,-3.74,-3.27)
        m.tube('iron',-23,-12.48,.64,y=.95)
        m.tube('steel',-14.3,-12.56,.79,y=.95)
        b('black',-.96,.03,-23.81,.96,1.88,-20.89,faces=sides('vents')|{'north':'bore'})
        b('trim',-.83,.16,-20.9,.83,1.74,-20.49)
        b('iron',-1,.28,3.4,1,1.61,13.47)
        b('grip',-1.12,.7,6.25,1.12,1.96,12.92)
        b('hull',-.68,-2.6,5.43,.68,-1.73,13.06,rot=('x',22.5,(0,-2.17,12.79)))
        b('rubber',-1.14,-3.09,12.79,1.14,1.95,14.05)
        for z in (-5.41,1.19): b('iron',-.71,2,z,.71,3.77,z+1.07)
        m.tube('black',-7.62,4.84,.91,y=3.96)
        for z in (-8.36,3.26):
            m.tube('iron',z,z+2,1.29,y=3.96)
            m.tube('trim',z+.48,z+.78,1.33,y=3.96)
        for z,f in [(-8.41,'north'),(5.23,'south')]: b('black',-.91,3.05,z,.91,4.87,z+.08,faces={f:'lens'})
        b('iron',-.65,4.54,-2.1,.65,5.61,-.82)
        b('steel',-1.82,3.43,-2.17,1.82,4.49,-.74,faces=sides('dial'))
    elif n == 'trapper_net_gun':
        for z,r,mat in [(-8.6,2.48,'trim'),(-7.6,2.21,'hull'),(-6.6,1.99,'iron'),(-5.6,1.74,'hull'),(-4.6,1.54,'iron')]:
            m.tube(mat,z,z+1.63,r,y=.56)
        b('black',-1.8,-1.24,-8.69,1.8,2.36,-8.58,faces={'north':'net'})
        for x in (-1.45,1.45):
            m.tube('trim',-3.69,1.58,.63,x,.48)
            m.tube('glow',-2.85,.65,.67,x,.48)
        b('hull',-.89,1.52,-1.6,.89,2.61,.62,faces={'south':'scope'})
    else:
        m.tube('black',-11.94,-2.88,1.03,y=.79)
        b('iron',-1.22,-.48,-10.24,1.22,2.06,-4.61,faces=sides('vents'))
        muzzle(m,-12.26,1.32,.79,mat='trim')
        m.tube('safety',-11.28,-10.78,1.12,y=.79)
        for x in (-1.78,1.78):
            m.tube('hull',-3.12,4.26,1.05,x,.13)
            for z in (-2.86,3.24): m.tube('steel',z,z+.45,1.13,x,.13)
            b('iron',x-.72,-.59,4.22,x+.72,.85,4.38,faces={'south':'dial'})
        b('trim',-.33,-.99,-12.45,.33,-.33,-10.21)
        b('glow',-.18,-.92,-12.92,.18,-.48,-12.37)
        for z in (-2.3,2.39): b('steel',-.46,1.57,z,.46,3.24,z+.64)
        b('rubber',-.62,3.09,-2.43,.62,3.71,3.23)


def module(m):
    b = m.box
    b('iron',-2.9,-3,-3,2.9,-1,3,faces=sides('bolts'))
    b('hull',-2,-1,-2.41,2,2.55,2.67,faces=sides('panel'))
    m.tube('black',2.6,7.52,1.22,y=.9)
    for z in (3.1,4.38,5.66): m.tube('glow' if m.name.endswith('gun') else 'steel',z,z+.63,1.37,y=.9)
    b('iron',-1,-.1,7.5,1,1.9,7.61,faces={'south':'bore'})


def guns():
    for name,colors in FINISH.items():
        m = Model(name)
        namespace = NR
        if name in ('revolver','standard_revolver','derringer','sniper_rifle','door_exorcist_revolver'): namespace = SRE
        if name in ('fire_gun','flamethrower'): namespace = SE
        if name.startswith('chair_'): module(m)
        elif name in ('short_shotgun','sniper_rifle','trapper_net_gun','flamethrower'): long_gun(m)
        else: pistol(m)
        yield namespace,m,dict(zip(('hull','trim','grip','glow'),colors.split()))
