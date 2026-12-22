"""赛道防撞件和防盗锁。复用方块纹理，按模型坐标着色。"""
import json
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/noellesroles'
PALETTE = dict(rubber='black_concrete', tread='gray_concrete', yellow='yellow_concrete',
               gold='gold_block', steel='iron_block', dark='polished_deepslate', light='light_blue_concrete')


def save(path, data):
    out = ROOT / (path + '.json')
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(data, ensure_ascii=False, indent=2) + '\n', encoding='utf8')


def model(path, pieces, item=False):
    textures = {key: 'minecraft:block/' + block for key, block in PALETTE.items() if any(p[0] == key for p in pieces)}
    textures['particle'] = '#' + pieces[0][0]
    data = {'parent': 'minecraft:block/block', 'textures': textures}
    if item:
        data['display'] = {'gui': {'rotation': [12, 155, -24], 'scale': [1, 1, 1]},
                           'thirdperson_righthand': {'rotation': [0, 90, 0], 'translation': [0, 2, 0], 'scale': [.55]*3},
                           'firstperson_righthand': {'rotation': [0, -135, 15], 'scale': [.48]*3}}
    data['elements'] = [{'from': a, 'to': b, 'faces': {face: {'texture': '#' + key}
                         for face in ('up','down','north','south','east','west')}} for key, a, b in pieces]
    save('models/' + path, data)


def post(x, z):
    return [('rubber', [x-2,0,z-2], [x+2,16,z+2])] + [
        ('yellow', [x-2.1,h,z-2.1], [x+2.1,h+1,z+2.1]) for h in (2,13)]


def generate():
    model('block/rubber_block', [(key, [0,a,0], [16,b,16]) for key,a,b in (
        ('rubber',0,2), ('yellow',2,3), ('rubber',3,5), ('tread',5,6), ('rubber',6,10),
        ('tread',10,11), ('rubber',11,13), ('yellow',13,14), ('rubber',14,16))])
    save('blockstates/rubber_block', {'variants': {'': {'model': 'noellesroles:block/rubber_block'}}})
    save('models/item/rubber_block', {'parent': 'noellesroles:block/rubber_block'})
    model('block/rubber_fence_post', post(8,8))
    model('block/rubber_fence_side', [('tread', [7,y,0], [9,y+3,6]) for y in (6,12)])
    model('item/rubber_fence', post(2.2,8) + post(13.8,8) + [('tread',[4.2,y,7],[11.8,y+3,9]) for y in (6,12)])
    save('blockstates/rubber_fence', {'multipart': [{'apply': {'model':'noellesroles:block/rubber_fence_post'}}] + [
        {'when': {d:'true'}, 'apply': {'model':'noellesroles:block/rubber_fence_side','y':i*90, 'uvlock':True}}
        for i,d in enumerate(('north','east','south','west'))]})
    model('item/vehicle_lock', [('gold',[2,1,5],[14,9,11]), ('dark',[2,2,4.8],[14,4,11.2]),
        ('steel',[4,9,7],[6,14,9]), ('steel',[10,9,7],[12,14,9]), ('steel',[5,14,7],[11,16,9]),
        ('rubber',[7,5,4.8],[9,7,11.2]), ('rubber',[7.5,4,4.8],[8.5,5,11.2])], True)
    model('item/vehicle_lock_key', [('dark',[4,9,6],[12,15,10]), ('light',[5,11,5.8],[11,13,10.2]),
        ('gold',[7,1,7],[9,9,9]), ('gold',[9,1,7],[11,3,9]), ('gold',[9,4,7],[10,5,9]),
        ('steel',[6,8,6.5],[10,9,9.5])], True)


if __name__ == '__main__':
    generate()
