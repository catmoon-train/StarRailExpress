"""静态武器正交预览。读取实际 UV 和旋转轴，按像素深度测试，不依赖 GPU。"""
import math
from itertools import product
import numpy as np
from PIL import Image, ImageDraw, ImageFont

# 位序 xyz：每面依次为左上、右上、左下。
CORNERS = dict(north=(6,2,4),south=(3,7,1),east=(7,6,5),west=(2,3,0),up=(2,6,3),down=(1,5,0))
VIEWS = dict(iso=(-1,.48,-.52),side=(-1,0,0),rear=(-.42,.35,1),top=(-.01,1,0))


def mesh(parts):
    for p in parts:
        pts = np.array(list(product(*zip(p['from'],p['to']))),float)
        if rot := p.get('rotation'):
            axis = 'xyz'.index(rot['axis'])
            ij = [(axis+1)%3,(axis+2)%3]
            a = math.radians(rot['angle'])
            c,s = math.cos(a),math.sin(a)
            pts -= rot['origin']
            pts[:,ij] = pts[:,ij] @ np.array([[c,s],[-s,c]])
            pts += rot['origin']
        for f,face in p['faces'].items():
            yield pts[list(CORNERS[f])],face['uv']


def render(parts,image,angle,width,height):
    depth = np.full((height,width),-np.inf)
    canvas = np.full((height,width,3),(28,36,50),dtype=np.uint8)
    texture = np.asarray(image)
    eye = np.array(VIEWS[angle],float)
    eye /= np.linalg.norm(eye)
    right = np.cross((0,1,0),eye)
    right /= np.linalg.norm(right)
    matrix = np.stack([right,np.cross(right,eye),eye],axis=1)
    quads = [(p@matrix,uv) for p,uv in mesh(parts)]
    points = np.vstack([p for p,_ in quads])[:,:2]
    center = (points.max(0)+points.min(0))/2
    scale = min((width-24,height-20)/np.ptp(points,axis=0))
    for p,uv in quads:
        p[:,:2] = (p[:,:2]-center)*scale + (width/2,height/2)
        a,b,c = p
        u,v = b-a,c-a
        det = u[0]*v[1]-u[1]*v[0]
        if det <= .0001: continue
        corners = np.vstack([p,b+c-a])
        x0,y0 = np.maximum(0,np.floor(corners.min(0)[:2]).astype(int))
        x1,y1 = np.minimum((width,height),np.ceil(corners.max(0)[:2]).astype(int))
        y,x = np.ogrid[y0:y1,x0:x1]
        dx,dy = x+.5-a[0],y+.5-a[1]
        i,j = (dx*v[1]-dy*v[0])/det,(dy*u[0]-dx*u[1])/det
        z = a[2]+i*u[2]+j*v[2]
        dst = depth[y0:y1,x0:x1]
        mask = (i>=0)&(j>=0)&(i<1)&(j<1)&(z>dst)
        if not mask.any(): continue
        dst[mask] = z[mask]
        l,t,r,bottom = np.array(uv)*image.width/16
        texels = texture[(t+j[mask]*(bottom-t)).astype(int),(l+i[mask]*(r-l)).astype(int)]
        normal = np.cross(u/[scale,scale,1],v/[scale,scale,1])
        light = .72+.31*max(0,normal@[-.36,-.72,.59]/np.linalg.norm(normal))
        canvas[y0:y1,x0:x1][mask] = np.minimum(255,texels*light)
    return Image.fromarray(canvas)


def sheet(models,out,angle):
    cols = min(3,len(models))
    w,h = (460,258) if len(models)>3 else (640,360)
    result = Image.new('RGB',(w*cols,h*math.ceil(len(models)/cols)),'#101723')
    draw = ImageDraw.Draw(result)
    for index,(name,(parts,image)) in enumerate(models.items()):
        x,y = index%cols*w,index//cols*h
        result.paste(render(parts,image,angle,w-4,h-31),(x+2,y+29))
        draw.text((x+14,y+7),name.upper().replace('_',' '),font=ImageFont.load_default(size=15),fill='#d9e7fb')
        draw.text((x+w-72,y+8),f'{image.width}px',fill='#82bfc9')
    out.parent.mkdir(exist_ok=True,parents=True)
    result.save(out)
