#version 150
uniform sampler2D SceneColor;
uniform sampler2D SceneDepth;
uniform int UseScene;
in vec4 tint;
in vec3 accent;
in vec3 point;
in vec3 eye;
in vec2 pulse;
in vec2 response;
in float facing;
flat in int flags;
flat in float phase;
out vec4 fragColor;

// Fold twenty equilateral faces onto one triangular grid. An integral number
// of cells along each edge gives the twelve five-way junctions a closed seam.
vec2 geodesic(vec3 unit) {
    const vec3 mirror = vec3(.809016994, .309016994, -.5);
    vec3 p = abs(unit);
    p -= 2. * min(0., dot(p, mirror)) * mirror;
    p -= 2. * min(0., dot(p, mirror.yzx)) * mirror.yzx;
    p -= 2. * min(0., dot(p, mirror.zxy)) * mirror.zxy;
    p = p / (p.x + p.y + p.z) - vec3(0., .618033989, .381966011);
    const vec3 axis = vec3(.381966011, -.618033989, .236067978);
    const vec3 up = vec3(.577350269);
    return vec2(dot(p, axis), dot(p, cross(up, axis))) * (14. / dot(axis, axis));
}

float lattice(vec2 p, float aa, float flow, float hit) {
    const vec2 pitch = vec2(1., 1.732050808);
    vec2 a = p - pitch * floor(p / pitch + .5);
    vec2 b = mod(p, pitch) - .5 * pitch;
    vec2 h = abs(dot(a,a) < dot(b,b) ? a : b);
    float d = .5 - max(h.x, dot(h, vec2(.5, .866025404)));
    float width = .017 + .021 * hit;
    float wire = (1. - smoothstep(max(0., width-aa), width+aa, d))
                   * min(1., (2. * width) / aa);
    float junction = smoothstep(.468, .562, length(h));
    float fine = 1. - smoothstep(.16, .55, aa);
    float inner = 1. - smoothstep(.006, .019 + aa, abs(d - .085));
    float charge = flow * flow;
    float cell = smoothstep(.19, .83, hit);
    float halo = 1. - smoothstep(.0, .105, d);
    return (wire * (.32 + .25 * flow + .33 * cell + .20 * junction)
          + inner * (.32 * charge + .54 * cell) + .12 * halo
          + junction * junction * (.22 + .51 * charge)
          + cell * .17 * (1. - halo)) * fine + .035 * (1. - fine);
}

float hash(vec2 cell) {
    vec3 n = fract(cell.xyx * vec3(.1031, .1030, .0973));
    n += dot(n, n.yzx + 33.33);
    return fract((n.x + n.y) * n.z);
}

// Bind each light to a cell as it follows the flow. The smaller trailing
// specks catch up with it when a wave passes through.
float motes(vec2 p, float aa, float hit) {
    vec2 cell = floor(p);
    float seed = hash(cell);
    float t = phase * 4. + seed * 6.2831853;
    vec2 orbit = vec2(sin(t), cos(t + cell.x * .34));
    vec2 dir = vec2(cos(t), -sin(t + cell.x * .34));
    vec2 q = fract(p) - .5 - .245 * orbit;
    float blink = .5 + .5 * sin(phase * 11. + seed * 43.);
    float size = .028 + .014 * seed + .007 * hit;
    float d = max(abs(q.x), abs(q.y));
    float core = (1. - smoothstep(size - aa, size + aa, d)) * min(1., size / aa);
    float halo = max(0., 1. - length(q) * 6.2);
    vec2 trace = abs(q + dir * (.083 - .031 * hit));
    float tail = 1. - smoothstep(.014 - aa, .021 + aa, max(trace.x,trace.y));
    float light = .58 + .42 * blink * blink + hit;
    return (core + .37 * halo * halo + .48 * tail * blink) * light
         * (1. - smoothstep(.08, .25, aa));
}

// Surface functions use network coordinates for flat fields and a unit direction on shells.
float bell(float x) { return exp(-x*x); }
float line(float x, float w, float aa) {
    return (1.-smoothstep(max(0.,w-aa), w+aa, abs(x))) * min(1., 1.7*w/max(.0001,aa));
}
float filament(vec2 p, vec2 a, vec2 b, float w, float aa) {
    vec2 v = b-a;
    return line(length(p-a-v*clamp(dot(p-a,v)/max(.00001,dot(v,v)),0.,1.)),w,aa);
}
float star(vec2 q, float aa, float radius) {
    float r = length(q);
    float crosshair = bell(min(abs(q.x),abs(q.y))/max(aa,.006))*bell(r/(radius*4.));
    return line(r,radius,aa)+.28*bell(r/(radius*3.))+.45*crosshair;
}

vec3 aurora(float x, float a, float pull, float detail, bool shell) {
    vec3 energy = vec3(0.);
    // Every angular frequency is integral at the meridian and at the clock wrap.
    float flow = x+.051*cos(x*5.+phase*7.)+.015*sin(12.*x-phase*13.)+
                 .064*pull*sin(6.*x-phase*4.);
    for (int j=0;j<3;++j) {
        if (float(j)>detail) break;
        float f=flow+1.37*float(j);
        float anchor=.82+.16*float(j)+.138*sin(f*3.-phase*4.)+
                    .091*cos(f*5.+phase*6.)+.042*sin(9.*f-phase*5.);
        if (j==2) anchor=.52+.204*sin(f*2.-phase*3.)+.12*cos(f*3.+phase*6.);
        float r=a-anchor+pull*.44;
        // Latitude is bounded on a dome. Flat fields can be far from their network root.
        if (!shell) r=mod(r+.42,.84)-.42;
        float z=f+(.075+.04*float(j))*sin(4.*f+phase*4.)+r*(.17*sin(f*3.+phase*6.)+.138);
        float fibers=.51+.24*pow(abs(sin(z*83.+phase*8.)),2.)+.19*pow(abs(cos(z*208.-phase*6.)),2.);
        float billow=.72+.28*cos(z*31.-phase*4.)*sin(z*16.+phase*2.);
        // Give conditionals their own expressions so shader rewriters preserve precedence.
        float falloff = r < 0. ? 51. : 5.2;
        float high=exp(-abs(r)*falloff)*fibers*billow;
        float weight = j == 2 ? .26 : j == 1 ? .63 : 1.;
        float w=weight*(.81+.19*sin(f*4.+phase*8.));
        if (!shell) w*=1.-smoothstep(.32,.42,abs(r));
        vec3 base=j==1?accent:mix(tint.rgb,accent,.15+.11*sin(f*4.+phase*6.));
        energy+=w*(1.+.61*pull)*(mix(base,accent,smoothstep(.0,.29,r))*(high*.91+.16*bell(r*5.))
            +mix(base,vec3(1.),.21)*(.39*bell(r*65.)+.14*bell(r*211.)));
    }
    return shell ? energy*(1.-smoothstep(1.14,1.57,abs(a))) : energy;
}

vec3 material(int id, bool shell, vec3 n, vec3 p, vec2 uv, float aa, float rim,
              float hit, float front, float pressure, float opening, int quality) {
    vec3 base=tint.rgb;
    vec3 core=mix(base,vec3(1.),.68);
    float charge=clamp(hit+.78*pressure+front+.63*opening,0.,1.);
    // Runes light up under the ring on flat fields too.
    float wave=shell || id==13 ? hit : 0.;
    float t=phase;
    float x=shell?atan(n.x,n.z+.000001):p.x*.41;
    float a=shell?asin(clamp(n.y,-1.,1.)):p.y*.34;
    vec3 light=base*(.048+rim*.23);
    if (id==4 || id==10) {
        // Barycentric edge distance and a different grazing response on each facet.
        vec2 b=vec2(uv.x-uv.y*.57735027,uv.y*1.15470054);
        vec2 f=fract(b);
        float side=step(1.,f.x+f.y);
        f=mix(f,1.-f,side);
        vec3 bary=vec3(f,1.-f.x-f.y);
        float edge=min(min(bary.x,bary.y),bary.z);
        float seed=hash(floor(b)+side*7.);
        float glint=bell((sin(p.x*.79-p.y*.91+p.z*.27+t*7.+seed*.25)-1.)*8.);
        float latch=smoothstep(.07,.4,charge);
        vec3 shine=id==4?mix(base,core,.32*seed):
            mix(base,.56+.44*cos(vec3(0.,2.094,4.189)+seed*4.+rim*6.+t*2.+bary.y*.55),.79);
        light+=shine*(.03+.23*rim+.12*glint+.48*latch)*(.18+seed*.82)*(.30+.7*bary.x);
        light+=mix(shine,core,.44)*(.13+.31*glint+.11*rim+.74*latch)*
            (line(edge,.009+.017*latch,aa)+.31*latch*line(edge-.054,.009,aa));
    } else if (id==5) {
        float spear=pow(abs(sin(x*84.+a*3.-phase*11.)),8.);
        light+=aurora(x-.341,a,min(1.,pressure+.28*hit),float(quality),shell)
              *(1.32+wave*(.37+1.45*spear));
        light+=mix(base,accent,.38)*(.045+.17*rim);
        float fibers=shell ? .012+.67*spear*spear : .14+.24*spear;
        light+=mix(base,core,.56+.31*spear)*(.10*pressure+hit*fibers);
    } else if (id==6) {
        light=mix(vec3(.143,.148,.481),vec3(.356,.22,.73),.5+.5*sin(x*5.+phase*4.+a*8.))*(.29+rim*.91)+base*.04;
        light+=mix(core,accent,.34)*(.11*rim+.16*pressure);
        vec2 cell=floor(uv), q=fract(uv);
        int stars = shell ? 3 : 1;
        for(int j=0;j<stars;++j) {
            vec2 key=cell+float(j)*5.77;
            float seed=hash(key);
            vec2 spot=.09+.82*vec2(seed,hash(key.yx+1.2));
            float flicker=.36+.64*abs(cos(seed*45.+t*(8.+floor(seed*13.))));
            light+=mix(core,accent,seed)*star(q-spot,aa,.007+.009*seed)*flicker;
        }
    } else if (id==7 || id==15) {
        vec3 d=p*.88;
        d+=.47*sin(d.zxy*1.37+t*vec3(2.,-3.,4.));
        vec3 shift = id==15 ? vec3(.52,-.34,.22) : vec3(.27,.32,-.19);
        d+=wave*shift;
        vec3 v=sin(d*1.91+sin(d.yzx*1.53-t*3.)+t*vec3(4.,-5.,3.));
        float c=v.x+v.y*.61+v.z*.77;
        float caustic=bell((abs(c)-.27)*6.)*.28+bell(c*4.)*.37;
        float shimmer = id==15 ? caustic*(.45+.55*abs(v.z)) :
                (.059+.4*rim)*bell((c+.23)*2.7)+.08*abs(v.y);
        light+=mix(base,core,.43)*shimmer;
        if(id==15)light+=vec3(.015,.081,.146)*(1.+v.y*.65);
        float gain = id==15 ? 1.30 : .93;
        light+=mix(core,accent,.28)*wave*caustic*gain;
    } else if(id==8 || id==12) {
        vec2 d=shell?vec2(x*3.81971863,a*3.8):p.xy;
        float f=id==8?d.y+.53*sin(d.x*1.570796+t*2.)+.26*sin(d.x*.785398-d.y*1.19-t*3.):
            d.y+.18*sin(d.x*3.141593+t*4.);
        float g=id==8?f*1.52:d.x+.19*sin(d.y*3.1-t*4.);
        float width=.17+.26*wave;
        float weft=line(sin(g*12.56637),width,aa*10.);
        float warp=line(sin(f*12.56637),width,aa*10.);
        float flow=pow(.5+.5*cos(d.x*2.094395+floor(f*4.)-t*19.),7.);
        float weftLight = id==8 ? .061 : .18;
        float weftHit = id==8 ? .43 : .75;
        light+=mix(base,core,.47*flow)*(warp*(.19+.57*flow)+weft*weftLight);
        light+=core*wave*(warp*.94+weft*weftHit);
    } else if((id==9 && shell) || id==13) {
        vec2 g=uv*1.3, c=floor(g), q=fract(g);
        float seed=hash(c);
        if(id==9) {
            if(seed>.5)q=q.yx;
            vec2 elbow=vec2(.5, .5);
            float width=.018+.029*wave;
            float path=filament(q,vec2(0.,.5),elbow,width,aa)+filament(q,elbow,
                seed>.31?vec2(.5,1.):vec2(1.,.5),width,aa);
            float runner=pow(.5+.5*cos((q.x+q.y+seed)*6.283185-t*13.),14.);
            light+=mix(base,core,min(1.,runner+wave))*(.23+.69*runner+.95*wave)*path+
                accent*line(length(q-elbow)-.086,width,aa)*(.56+wave);
        } else {
            q-=.5;
            float r=length(q), f=atan(q.y,q.x+.00001);
            float ring=line(r-.375,.011+.018*wave,aa)*smoothstep(-.7,.1,sin(3.*f+t*2.+seed*24.));
            if(seed>.5) q.x=-q.x;
            float width=.016+.022*wave;
            float rune=filament(q,vec2(0.,-.255),vec2(0.,.255),width,aa)
                +filament(q,vec2(0.,-.22),vec2(.18,-.06),width,aa)
                +filament(q,vec2(-.18,.14),vec2(.13,-.13),width,aa);
            if(seed>.33)rune+=filament(q,vec2(.17,-.06),vec2(-.09,.19),width,aa);
            float runeHit = shell ? .57*ring+.67*rune : .75*ring+1.15*rune;
            light+=mix(base,accent,seed)*(.1+.57*pow(.5+.5*sin(t*5.+seed*6.28),3.)+.55*charge)
                 *(.62*ring+rune)+core*wave*runeHit;
        }
    } else if(id==11) {
        float lens=pow(rim,3.);
        float angle=shell ? rim*54.+x*7. : 24.*sqrt(rim)+x*7.-a*2.;
        float band=pow(.5+.5*sin(angle-t*14.+3.2*hit),3.);
        float flatBand = shell ? 0. : .036;
        float rings=(.19*rim+flatBand)*band;
        if (wave>0.) {
            // Squared incidence crowds the resting bands at the rim. Carry their phase
            // into the center at linear incidence so the first flash has dark gaps too.
            float crest=.5+.5*sin(54.*sqrt(rim)+x*7.-t*14.+3.2*wave);
            rings+=.43*wave*crest*crest*crest*crest;
        }
        light=vec3(.005,.004,.014)+mix(accent,core,rim)*(.82*lens+rings);
    } else if(id==14) {
        light=base*(.004+.054*rim+.21*charge);
    } else if(id==16) {
        vec2 cell=floor(uv),q=fract(uv)-.5;
        float s=hash(cell);
        q-=.29*vec2(sin(t*4.+s*53.),cos(t*7.+s*37.));
        float b=length(q);
        light+=mix(base,vec3(1.,.935,.48),.69)*(.1+.84*pow(.5+.5*sin(t*8.+s*22.),3.)+wave)*
              (line(b,.024+.024*wave,aa)+(.41+.54*wave)*bell(b*9.6)+.064*bell(b*3.7));
    }
    bool patterned=shell && id>=5 && id<=16 && id!=6 && id!=10 && id!=14;
    float fill=patterned ? (id==11 || id==5 ? .014 : .055) : .25;
    float pressureGain = id==5 ? .044 : .24;
    light+=mix(accent,core,.61)*(front*.81+pressure*pressureGain+hit*fill+.26*opening);
    return light;
}

void main() {
    // Borders and mechanical light strips share the same draw call.
    if ((flags & 1024) == 0) {
        fragColor = tint;
        // Apply the same near fade to surface strokes without dimming borders or hardware.
        if ((flags & 512) != 0) fragColor.a *= smoothstep(.12,.77,length(eye));
        return;
    }
    bool shell = (flags & 32) != 0;
    int pattern = flags & 31;
    vec3 unit = shell ? normalize(point) : vec3(0., 0., 1.);
    vec3 p = shell ? unit * 8. : vec3(point.xy, 0.);
    vec3 face = cross(dFdx(eye), dFdy(eye));
    float incidence = (flags & 64) != 0 ? abs(facing)
        : abs(dot(face, eye)) * inversesqrt(max(1.e-24, dot(face,face)*dot(eye,eye)));
    float rim = max(0., 1. - incidence);
    rim *= rim;
    float footprint = max(.0001, max(length(dFdx(p)), length(dFdy(p))));
    float hit = pulse.x;
    float front = pulse.y;
    float pressure = response.x;
    float opening = response.y;
    float intensity = ((flags >> 11) & 3) == 0 ? .55 : ((flags >> 11) & 3) == 2 ? 1.29 : 1.;
    float nearFade = (flags & 8192) != 0 ? 1. : smoothstep(.12,.77,length(eye));
    float coverage = tint.a*nearFade*(1.-smoothstep(.39,.86,opening));
    float lip=opening*(1.-opening)*4.;
    front=max(front,lip*lip*.78);
    float pressureHit = pattern==5 ? .09 : .41;
    hit=min(1.,hit+pressure*pressureHit);
    if (pattern >= 4) {
        vec2 uv=shell?geodesic(unit)*(8./14.):p.xy*.86;
        vec3 radiance=material(pattern,shell,unit,p,uv,max(.001,footprint*.73),rim,
                               hit,front,pressure,opening,(flags>>7)&3);
        float brightest = max(max(radiance.r,radiance.g),radiance.b);
        float opacity = pattern == 11 ? .45+.49*rim : .034+brightest*.94;
        if(pattern==14)opacity=brightest;
        vec3 rgb=radiance/max(.105,brightest);
        rgb=mix(rgb,vec3(1.),smoothstep(.51,1.85,brightest)*.67);
        float alpha=clamp(opacity*intensity,0.,pattern==5?.86:.96)*coverage;
        if (UseScene!=0 && (flags&8192)==0 && (pattern==4 || pattern==7 ||
            pattern==10 || pattern==11 || pattern==15)) {
            vec2 pixel=1./vec2(textureSize(SceneColor,0));
            vec2 screen=gl_FragCoord.xy*pixel;
            vec2 bend=vec2(sin(p.x+p.z*.7+phase*3.),cos(p.y*.9-p.z+phase*4.));
            if (shell && (pattern==7 || pattern==15)) bend+=vec2(-bend.y,bend.x)*hit;
            float strength=pattern==11?rim*7.:pattern==7||pattern==15?1.45+rim*2.:brightest*3.;
            vec2 sampleAt=screen+pixel*bend*(strength+hit*2.)*coverage;
            if (texture(SceneDepth,sampleAt).r>gl_FragCoord.z+.000005) {
                float glass=clamp((.21+strength*.064)*coverage,0.,.66)*(1.-alpha);
                vec3 reflected=texture(SceneColor,sampleAt).rgb;
                rgb=(rgb*alpha+reflected*glass)/max(.001,glass+alpha);
                alpha+=glass;
            }
        }
        fragColor=vec4(rgb,alpha);
        return;
    }
    float sweep = .5 + .5 * cos(dot(p, vec3(.76, -.89, .49)) + phase * 9.);
    float flow = sweep * sweep * sweep * sweep;
    float base = shell ? .064 : .092;
    base += rim * .19;
    float detail;
    float glow;
    if (pattern == 0) {
        vec2 uv = shell ? geodesic(unit) : point.yx / .519615242;
        detail = lattice(uv, max(.003, footprint * 1.14), flow, hit);
        glow = detail * .30 + hit * .50;
        base += flow * .015;
    } else if (pattern == 1) {
        // Keep the middle clear. Two fine sheets of light travel along the rim.
        float drift = sin(p.x * .71 + p.z * .66 + phase * 3.);
        float band = sin(p.y * 1.48 + .82 * drift - phase * 6.);
        float silk = .5 + .5 * band;
        float line = smoothstep(.88, 1., silk);
        float shine = smoothstep(.89, 1., rim);
        detail = .021 * silk + .024 * line + rim * (.14 + .13 * flow + .16 * line) + shine * .21;
        glow = rim * .35 + hit * .28 + .23 * shine;
        base += .004;
    } else if (pattern == 2) {
        p *= 1.13;
        float aa = max(.002, footprint * .69);
        if (shell) {
            vec3 w = unit * unit;
            w *= w;
            w /= w.x + w.y + w.z;
            detail = dot(w, vec3(motes(p.zy, aa, hit), motes(p.xz, aa, hit), motes(p.xy, aa, hit)));
            detail *= 1.+1.65*hit;
        } else detail = motes(p.xy, aa, hit);
        glow = detail * .46 + hit * .29;
    } else {
        vec3 q = p * .78;
        q += .38 * sin(q.zxy * .91 + vec3(phase*2., -phase*3., phase*2.));
        float n = sin(q.x * 1.32 + sin(q.z + phase*2.) + phase*3.) +
                  sin(q.y * 1.71 + q.z * .65 + sin(q.x * .81 - phase*2.) - phase*3.) +
                  .34 * sin(q.z*2.07 - q.x*.48 + phase*2.);
        if (shell) n+=.43*hit;
        float slope = max(.14, length(vec3(cos(q.x*1.32 + sin(q.z+phase*2.) + phase*3.),
            cos(q.y*1.71 + q.z*.65 + sin(q.x*.81-phase*2.) - phase*3.), .46*cos(q.z*2.07 - q.x*.48 + phase*2.))));
        float f = abs(n) / slope;
        float aa = max(.004, fwidth(n)*.55/slope);
        float width = shell ? .025 + .036*hit : .025;
        float vein = (1. - smoothstep(width-aa, width+aa, f)) * min(1., 2.8*width/aa);
        float turbulence = sin(q.x * 3.7 + q.y * 2.2 + q.z * 2.8 + phase * 7.);
        float fork = n + .26 * sin(q.y * 3.1 - q.x * 1.9 + q.z * 3.2 - phase * 4.)
                       + turbulence * (.095 + .13 * hit);
        float branchWidth = max(.007, .6 * fwidth(fork));
        float branch = (1. - smoothstep(.012 - branchWidth, .017 + branchWidth, abs(fork)))
                       * min(1., .032 / branchWidth) * smoothstep(-.45, .67, turbulence);
        float haze = 1. - smoothstep(0., .29 + hit*.22, f);
        detail = (.62 * vein + .27 * haze * haze) * (.77 + .23 * flow)
               + branch * (.4 + hit * .54);
        glow = vein * .54 + hit * .28 + branch * .32;
    }
    float shellContact = pattern == 2 ? .105 : .059;
    float contactGain = shell && pattern != 1 ? shellContact : .31;
    float contact = hit * contactGain;
    if (pattern == 0) {
        contact += detail * hit * .62;
    } else if (pattern == 1) {
        contact += .15 * hit * hit;
        glow += .14 * hit;
    } else if (pattern == 2) {
        contact += hit * detail;
    } else {
        float veinContact = shell ? .04 + detail * .95 : .16 + detail * .52;
        contact += veinContact * hit;
    }
    float opacity = base + detail + contact + front * .63;
    float highlight = pattern >= 2 ? detail : 0.;
    float mixWeight = highlight + contact + front * .46;
    vec3 energy = mix(tint.rgb, accent, clamp(mixWeight / max(opacity, .001), 0., 1.));
    vec3 color = mix(energy, vec3(1.), clamp(glow + front * .42, 0., .65));
    fragColor = vec4(color, min(.93, opacity * intensity) * coverage);
}
