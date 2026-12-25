"""静态武器生成、检查和预览：python -B tools/weapon_studio.py --help"""
import argparse
import json
from itertools import chain, combinations
from pathlib import Path
from weapon_atlas import ASSETS, ROOT, AXES, DENSITY, PAD, bake, encode, png
from weapon_models import guns, SRE, NR
from road_launcher_models import launchers


def view(scale, rotation=(0,0,0), translation=(0,0,0)):
    return dict(rotation=rotation, translation=translation, scale=[scale]*3)


def display(name, parts):
    launcher = name in ('rpg','rpg_empty','niaoshoushou_missile')
    z1 = min(e['from'][2] for e in parts)-8
    z2 = max(e['to'][2] for e in parts)-8
    scale = round(min(1.29,14/(z2-z1)),3)
    center = round((z1+z2)*.46*scale,3)
    result = {'gui':view(scale,(17,-67,0),(center,.46 if not launcher else 0,0)),
              'fixed':view(scale,(0,-90,0),(center,0,0)), 'ground':view(min(.48,scale),(0,90,0),(0,3,0))}
    for hand in ('righthand','lefthand'):
        first,third = view(.81,(0,5,0),(.81,2.1,-.8)),view(.84,(0,0,0),(0,2.3,-1.9))
        if launcher:
            first,third = view(.7),view(.86,translation=(.6,1.25,3))
        elif name == 'sniper_rifle':
            first,third = view(.55,(0,-10,0),(-3.75,4.5,2.5)),view(.45,(5.25,-7.87,-1.28),(.75,1.1,-2.1))
        elif name == 'flamethrower':
            first,third = view(.82,(-4,-6,-2),(.25,2.75,-2.75)),view(.72,(90,0,0),(0,1.1,2.7))
        result['firstperson_'+hand] = first
        result['thirdperson_'+hand] = third
    return result


def validate(name, parts, size):
    islands = set()
    for p in parts:
        lengths = [max(1,round((b-a)*DENSITY)) for a,b in zip(p['from'],p['to'])]
        for f, face in p['faces'].items():
            x,y,r,b = [v*size/16 for v in face['uv']]
            i,j = AXES[f]
            if not (PAD<=x<r<=size-PAD and PAD<=y<b<=size-PAD and
                    (r-x,b-y)==(lengths[i],lengths[j]) and face['texture']=='#body'):
                raise ValueError((name,f,face))
            islands.add((x,y,r,b))
    for a,c in combinations(islands,2):
        if all(a[i]<c[i+2]+2*PAD and c[i]<a[i+2]+2*PAD for i in (0,1)):
            raise ValueError((name,'UV overlap',a,c))


def build(only):
    files, previews = {},{}
    for ns,m,colors in chain(guns(),launchers()):
        name = m.name
        if only and name not in only: continue
        mark = {'niaoshoushou_missile':'wing','door_exorcist_revolver':'cross','sheriff_revolver':'star',
                'executioner_gun':'skull','fire_gun':'flame','halloween_fright_gun':'jack'}.get(name,'bolt')
        parts,image = bake(m.elements,colors,mark)
        validate(name,parts,image.width)
        texture = name if name in ('sniper_rifle','rpg','niaoshoushou_missile') else 'armory/'+name
        files[ASSETS/ns/f'textures/item/{texture}.png'] = png(image)
        meta = {'textures':{'body':f'{ns}:item/{texture}','particle':'#body'}}
        base = ASSETS/ns/'models/item'
        if name == 'rpg':
            empty = parts[:m.empty_count]
            files[base/'rpg_empty.json'] = encode(meta|{'display':display('rpg_empty',empty)},empty)
            previews['rpg_empty'] = empty,image
            meta['overrides'] = [{'predicate':{'cooldown':.001},'model':'noellesroles:item/rpg_empty'}]
        if not name.endswith('_flight'): meta['display'] = display(name,parts)
        files[base/f'{name}.json'] = encode(meta,parts)
        previews[name] = parts,image
        if name in ('revolver','standard_revolver','derringer'):
            alias = (json.dumps({'parent':f'{SRE}:item/{name}'},indent=2)+'\n').encode()
            files[ROOT/f'generated/assets/trainmurdermystery/models/item/{name}.json'] = alias
            if name == 'revolver': files[ASSETS/NR/'models/item/fake_revolver.json'] = alias
    if missing := set(only)-previews.keys(): raise SystemExit('未知型号（空筒请选 rpg）: '+str(missing))
    return files,previews


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument('--write',action='store_true',help='写入选中的模型、图集与别名')
    mode.add_argument('--check',action='store_true',help='与磁盘逐项比对，不一致返回非零')
    parser.add_argument('--only',nargs='+',default=[],help='物品 ID（不带命名空间），默认全部静态枪')
    parser.add_argument('--preview',type=Path,help='输出带贴图的 PNG 拼图')
    parser.add_argument('--angle',choices=['iso','side','rear','top'],default='iso')
    args = parser.parse_args(argv)
    files,previews = build(args.only)
    changes = []
    for path,data in files.items():
        before = path.read_bytes() if path.exists() else b''
        if path.suffix == '.json': before = before.replace(b'\r\n',b'\n')
        if before != data:
            changes.append(path)
            if args.write:
                path.parent.mkdir(exist_ok=True,parents=True)
                path.write_bytes(data)
    if args.preview:
        from weapon_preview import sheet
        sheet(previews,args.preview,args.angle)
    print(f'{len(previews)} models / {len(files)} files / {len(changes)} '+('written' if args.write else 'different'))
    if args.check and changes: raise SystemExit('\n'.join(str(x) for x in changes))


if __name__ == '__main__': main()
