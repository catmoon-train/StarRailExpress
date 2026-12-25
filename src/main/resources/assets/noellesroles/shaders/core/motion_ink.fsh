#version 150
in vec4 paint;
in vec2 local;
flat in int brush;
uniform vec2 Motion;
out vec4 fragColor;

// 只对局部能量核积分。线宽下限由像素足迹决定，远处细线不闪烁。
float band(float d, float width, float aa) {
    return 1.0 - smoothstep(width, width + aa, abs(d));
}
vec2 turn(vec2 p, float t) {
    float s = sin(t), c = cos(t);
    return vec2(c*p.x-s*p.y, s*p.x+c*p.y);
}
void main() {
    if (brush == 0) { fragColor = paint; return; }
    float light = Motion.y;
    float t = Motion.x * (0.55 + 0.45*light);
    vec2 p = local;
    float r = length(p);
    float aa = clamp(fwidth(r), .004, .19);
    if (r > 2.48) discard;
    float a = atan(p.y, p.x + .00001);
    vec3 ink = vec3(.018, .014, .068);
    vec3 hue = paint.rgb;
    vec3 white = vec3(1.0,.975,.93);
    float mask = 1.0 - smoothstep(.98-aa,1.0+aa,r);
    float halo = exp(-3.2*abs(r-.86));
    float alpha = max(mask, halo*.66*light);
    vec3 col;
    if (brush == 1) {
        // 暗心前后两条折射弧；近侧穿过暗心，远侧被遮挡。
        vec2 q = turn(p,.35+.09*sin(t*1.3));
        float stream = sin(3.0*a + 6.2*r + 2.6*t + .5*sin(5.0*a-1.4*t));
        float wisp = smoothstep(.48,1.0,stream)*band(r-1.15,.05,.61);
        float lens = q.y + .08*sin(3.0*q.x + t) - .16/(q.x*q.x+.28);
        float disk = band(lens, .022, aa+.024)*band(r,.96,1.27);
        float fillet = band(r-.88-.047*stream,.034,aa);
        col = mix(ink,hue,smoothstep(.46,.9,r));
        col += vec3(.09,.71,.85)*(fillet + .54*wisp);
        col = mix(col,vec3(.75,1.0,1.0),disk);
        alpha = max(alpha,max(wisp*.76,disk));
    } else if (brush == 2 || brush == 4) {
        // 逆光边与不对称喷口。火焰面片才有破碎外沿。
        float fire = brush == 4 ? 1.0 : 0.0;
        vec2 q = turn(p,-.37+.09*sin(t));
        float lobes = sin(5.0*a-2.7*t)+.48*cos(11.0*a+3.0*t);
        float edge = r - (.035 + .11*fire)*lobes;
        float rim = band(edge-.78,.055,aa);
        float star = pow(max(0.0,1.0-abs(q.x*q.y)*9.0),4.0) * band(r,.64,1.42);
        float core = 1.0-smoothstep(.21,.58,edge);
        col = mix(hue*.81,hue + vec3(.3,.22,.035),rim + .6*halo);
        col = mix(col,white,max(core,star));
        col += vec3(.45,.12,.02)*band(edge-.6,.05,aa);
        alpha = max(alpha,max(star,band(edge-.94,.065,aa)));
    } else if (brush == 3) {
        // 两股颜色始终分居流线两侧，只在锋面汇成白紫。
        vec2 q = turn(p,2.45*r - t*1.7);
        float seam = q.y + .085*sin(q.x*6.0 + t*2.0);
        vec3 split = mix(vec3(.96,.075,.34),vec3(.09,.47,1.0),smoothstep(-.20,.20,seam));
        float knot = band(seam,.008,aa+.045) * band(r,.78,.9);
        float rim = band(r-.9+.055*sin(4.0*a-3.0*t),.044,aa);
        col = mix(split,hue,.24+.38*halo);
        col = mix(col,white,max(knot,1.0-smoothstep(.14,.5,r)));
        col += rim*vec3(.5,.38,.6);
        alpha = max(alpha,knot);
    } else {
        // 雷核：方形断口，白色十字负形。
        vec2 q = abs(floor(turn(p,.785398)*20.0+.5)/20.0);
        float square = max(q.x,q.y);
        float facets = band(square-.81,.034,aa);
        float slit = band(min(q.x,q.y),.02,aa)*band(square,.48,.75);
        col = mix(ink,hue,max(facets,smoothstep(.53,.91,square)));
        col = mix(col,white,slit);
        alpha = max(facets,max(slit,1.0-smoothstep(.86,.98,square))) + .24*halo;
    }
    alpha = min(1.0,alpha) * (1.0-smoothstep(2.04,2.46,r));
    fragColor = vec4(clamp(col,0.0,1.0)*(.79+.21*light),paint.a*alpha);
}
