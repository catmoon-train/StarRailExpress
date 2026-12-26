"""发射器握点与瞄准高度由 LauncherAnimation 决定。飞行模型沿 TankShellRenderer 的 +Z。"""
from weapon_atlas import Model
from weapon_models import NR, sides

RPG = dict(hull='939554',shade='505e40',grip='a86139',trim='e1aa50',glow='e3ff7b',iron='495456')
GUIDED = dict(hull='e0e9e5',shade='26467b',grip='345584',trim='ff8735',glow='54ecfa',iron='52637d')


def hardware(m, guided):
    b = m.box
    z, rear, front = (-.85,2.63,-8.24) if guided else (-.74,1.61,-6.43)
    pivot = ('x',-22.5,(0,-2.1,z))
    b('iron',-1.04,-2.59,z-3.1,1.04,-1.25,z+1.15)
    b('grip',-.81,-5.95,z-.89,.81,-1.85,z+.89,rot=pivot)
    b('rubber',-.91,-6.27,z-.98,.91,-5.86,z+.98,rot=pivot)
    b('black',-.39,-4.05,z-2.58,.39,-2.26,z-2.21)
    b('iron',-.36,-4.17,z-2.62,.36,-3.86,z+.24)
    b('trim',-.24,-3.55,z-1.66,.24,-2.31,z-1.35,rot=pivot)
    b('safety',-1.1,-2.45,z-.28,1.1,-1.89,z+.29)
    b('black',-.78,1.3,rear-.85,.78,3.51,rear+.85)
    b('iron',-1.72,3.41,rear-.87,1.72,4.07,rear+.85)
    for x in (-1.51,1.51):
        b('shade',x-.23,4.04,rear-.56,x+.23,6.61,rear+.65)
        b('glow',x-.17,5.14,rear+.64,x+.17,5.48,rear+.73)
    b('steel',-1.76,6.48,rear-.63,1.76,6.9,rear+.69)
    b('black',-.42,1.35,front,.42,4.54,front+.67)
    b('trim',-.16,4.47,front,.16,4.98,front+.65)
    b('glow',-.15,4.96,front,.15,5.22,front+.69)


def rpg():
    m = Model('rpg')
    t,b = m.tube,m.box
    t('iron',-8.42,13.62,1.39)
    t('steel',-8.65,-7.56,1.82)
    b('black',-1.3,-1.3,-8.7,1.3,1.3,-8.61,faces={'north':'bore'})
    t('trim',-7.07,-6.72,1.56)
    t('shade',-4.11,3.45,1.63)
    t('grip',3.41,10.73,1.78)
    for z in (3.34,6.7,10.49):
        t('iron',z,z+.47,1.96)
        b('steel',-2.06,-.39,z-.08,2.06,.39,z+.55)
    t('stripe',11.21,12.03,1.56)
    for start,end,r,mat in ((13.5,14.7,1.7,'steel'),(14.65,15.84,2.05,'iron'),
                            (15.8,16.83,2.41,'black'),(16.8,17.34,2.62,'trim')):
        t(mat,start,end,r)
    b('black',-1.93,-1.93,17.33,1.93,1.93,17.41,faces={'south':'bore'})
    b('rubber',-1.34,-2.42,7.47,1.34,-1.41,10.41)
    b('iron',-1.75,-.94,-3.81,1.75,1,2.89,faces=sides('bolts'))
    b('hull',-1.83,-.87,.16,1.83,.87,1.9,faces=sides('badge'))
    b('shade',-1.8,-.52,-3.48,1.8,.55,-.41,faces=sides('vents'))
    b('grip',-.67,-4.41,-6.33,.67,-1.17,-5.12,rot=('x',22.5,(0,-1.4,-5.9)))
    b('rubber',-.8,-4.65,-6.46,.8,-4.26,-5.03,rot=('x',22.5,(0,-1.4,-5.9)))
    b('black',-.68,1.2,4.15,.68,2.03,9.68)
    b('grip',-.85,1.94,4.02,.85,2.42,9.85)
    hardware(m,False)
    m.empty_count = len(m.elements)
    for start,end,r,mat in ((-10.63,-8.64,1.04,'black'),(-11.52,-10.58,1.52,'shade'),
                            (-13.55,-11.47,2.09,'hull'),(-14.11,-13.5,2.13,'trim'),
                            (-14.98,-14.06,1.9,'hull'),(-15.82,-14.93,1.52,'hull'),(-16.68,-15.77,1.04,'shade')):
        t(mat,start,end,r)
    b('steel',-.56,-.56,-17.5,.56,.56,-16.64)
    b('trim',-.38,-.38,-17.92,.38,.38,-17.44)
    return m


def guided():
    m = Model('niaoshoushou_missile')
    t,b = m.tube,m.box
    t('iron',-12.36,11.98,2.07)
    for z in (-12.62,11.33):
        t('shade',z,z+1.27,2.71)
        t('trim',z+.39,z+.72,2.8)
    b('black',-1.98,-1.98,-12.68,1.98,1.98,-12.58,faces={'north':'bore'})
    b('iron',-1.87,-1.87,12.58,1.87,1.87,12.68,faces={'south':'vents'})
    for a,c in ((-10.97,-6.24),(-5.62,3.92),(4.64,10.88)): t('hull',a,c,2.4)
    for z in (-6.25,3.91): t('glow',z,z+.64,2.29)
    b('black',-1.26,-2.96,-9.67,1.26,-2.29,7.68)
    b('shade',-1.47,-3.54,-8.75,1.47,-2.93,-5.1)
    b('rubber',-1.23,-3.79,5.05,1.23,-2.85,9.77)
    b('shade',-.99,2.26,-9.28,.99,2.97,6.74)
    for s in (-1,1):
        x = s*2.56
        b('shade',x-.41,-1.37,-10.46,x+.41,1.39,-6.71,faces=sides('vents'))
        b('shade',x-.38,-.73,-5.16,x+.38,.76,3.48)
        b('glow',x-.43,-.15,-4.54,x+.43,.17,-.52)
        b('shade',x-.5,-1.43,.12,x+.5,1.46,3.04,faces=sides('badge'))
        b('trim',x-.35,-1.41,5.28,x+.35,1.47,6.12)
        for i in range(3):
            z = 6.55+i*1.25
            b('shade',x-.44,-1.14,z,x+.44,1.16,z+.94,rot=('x',-22.5,(x,0,z)))
        b('hull',x-.51,-.38,6.44,x+.51,.38,10.27)
    b('iron',-3.9,.28,-.81,-1.58,1.42,.11)
    b('black',-5.56,-.15,-.92,-3.33,3.09,.1,faces={'south':'scope'})
    b('trim',-5.61,3.05,-1.13,-3.27,3.41,.35)
    b('glow',-5.34,-.49,-.77,-4.38,-.11,.17)
    b('safety',-4.23,-.49,-.77,-3.69,-.11,.17)
    for z,height in ((1.37,5.86),(2.24,4.89)):
        b('iron',1.66,1.19,z,2.46,2.9,z+.68)
        b('black',1.89,2.88,z+.17,2.23,height,z+.51)
        b('trim',1.85,height-.04,z+.13,2.27,height+.41,z+.55)
    hardware(m,True)
    return m


def flight(wing):
    m = Model('niaoshoushou_flight' if wing else 'rpg_flight')
    t,b = m.tube,m.box
    t('shade',-6.4,2.7,.72)
    t('hull',-3.4 if wing else .1,4.12,1.13)
    t('trim',3.2,3.59,1.17)
    t('shade',4.1,5.21,.87)
    b('black',-.57,-.57,5.17,.57,.57,5.95,faces={'south':'lens' if wing else 'steel'})
    b('glow',-.49,-.49,-6.55,.49,.49,-6.36)
    for s in (-1,1):
        y = 1.26*s
        b('shade',-.12,y- .66,-6.15,.12,y+.66,-4.01)
        x = 1.31*s
        b('trim',x-.69,-.14,-6.09,x+.69,.14,-4.45)
        if wing:
            x = 3.64*s
            b('hull',x-3.17,-.16,-1.16,x+3.17,.16,1.26,rot=('y',22.5*s,(0,0,0)))
            x = 6.68*s
            b('trim',x-.39,-.19,-1.18,x+.39,.19,1.28,rot=('y',22.5*s,(0,0,0)))
    return m


def launchers():
    yield NR,rpg(),RPG
    yield NR,guided(),GUIDED
    yield NR,flight(False),RPG
    yield NR,flight(True),GUIDED


if __name__ == '__main__':
    from weapon_studio import main
    main(['--write','--only','rpg','niaoshoushou_missile','rpg_flight','niaoshoushou_flight'])
