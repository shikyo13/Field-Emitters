#version 150
in vec4 tint;
in vec3 accent;
in vec3 point;
in vec3 eye;
in vec2 pulse;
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

void main() {
    // Borders and mechanical light strips share the same draw call.
    if ((flags & 1024) == 0) {
        fragColor = tint;
        return;
    }
    bool shell = (flags & 4) != 0;
    int pattern = flags & 3;
    vec3 unit = shell ? normalize(point) : vec3(0., 0., 1.);
    vec3 p = shell ? unit * 8. : vec3(point.xy, 0.);
    vec3 face = cross(dFdx(eye), dFdy(eye));
    float incidence = (flags & 8) != 0 ? abs(facing)
        : abs(dot(face, eye)) * inversesqrt(max(1.e-24, dot(face,face)*dot(eye,eye)));
    float rim = max(0., 1. - incidence);
    rim *= rim;
    float footprint = max(.0001, max(length(dFdx(p)), length(dFdy(p))));
    float hit = pulse.x;
    float front = pulse.y;
    float sweep = .5 + .5 * cos(dot(p, vec3(.76, -.89, .49)) + phase * 9.);
    float flow = sweep * sweep * sweep * sweep;
    float base = (shell ? .064 : .092) + rim * .19;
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
        } else detail = motes(p.xy, aa, hit);
        glow = detail * .46 + hit * .29;
    } else {
        vec3 q = p * .78;
        q += .38 * sin(q.zxy * .91 + vec3(phase*2., -phase*3., phase*2.));
        float n = sin(q.x * 1.32 + sin(q.z + phase*2.) + phase*3.) +
                  sin(q.y * 1.71 + q.z * .65 + sin(q.x * .81 - phase*2.) - phase*3.) +
                  .34 * sin(q.z*2.07 - q.x*.48 + phase*2.);
        float slope = max(.14, length(vec3(cos(q.x*1.32 + sin(q.z+phase*2.) + phase*3.),
            cos(q.y*1.71 + q.z*.65 + sin(q.x*.81-phase*2.) - phase*3.), .46*cos(q.z*2.07 - q.x*.48 + phase*2.))));
        float f = abs(n) / slope;
        float aa = max(.004, fwidth(n)*.55/slope);
        float vein = (1. - smoothstep(.025-aa, .025+aa, f)) * min(1., .07/aa);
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
    float contact = hit * .31;
    if (pattern == 0) {
        contact += detail * hit * .62;
    } else if (pattern == 1) {
        contact += .15 * hit * hit;
        glow += .14 * hit;
    } else if (pattern == 2) {
        contact += hit * detail;
    } else {
        contact += (.16 + detail * .52) * hit;
    }
    float opacity = base + detail + contact + front * .63;
    float mixWeight = (pattern >= 2 ? detail : 0.) + contact + front * .46;
    vec3 energy = mix(tint.rgb, accent, clamp(mixWeight / max(opacity, .001), 0., 1.));
    vec3 color = mix(energy, vec3(1.), clamp(glow + front * .42, 0., .65));
    fragColor = vec4(color, min(.93, opacity) * tint.a);
}
