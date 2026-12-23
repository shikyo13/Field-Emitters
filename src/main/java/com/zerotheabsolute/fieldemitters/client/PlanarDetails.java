package com.zerotheabsolute.fieldemitters.client;

import com.zeromods.core.animation.EnergyColors;
import com.zeromods.core.animation.HexFieldPattern;
import com.zeromods.core.animation.ImpactWaves;

/** Fine geometry in network coordinates, shared by the native and shader-pack paths. */
final class PlanarDetails {
  @FunctionalInterface
  interface Vertex {
    void emit(float u, float v, int rgb, float alpha, float hit);
  }

  private final float left, right, bottom, top, phase, opacity, scale;
  private final int detail, color, accent, core;
  private final ImpactWaves waves;
  private final boolean subdivide;
  private final Vertex out;
  private float[] polygon, scratch;

  PlanarDetails(float left, float right, float bottom, float top, float scale, float phase, float opacity,
      int detail, int color, int accent, ImpactWaves waves, boolean subdivide, Vertex out) {
    this.scale = scale;
    this.left = left/scale;
    this.right = right/scale;
    this.bottom = bottom/scale;
    this.top = top/scale;
    this.phase = phase;
    this.opacity = opacity;
    this.detail = detail;
    this.color = color;
    this.accent = accent;
    this.core = EnergyColors.highlight(accent, .76f);
    this.waves = waves;
    this.subdivide = subdivide;
    this.out = scale == 1 ? out : (u, v, rgb, a, hit) -> out.emit(u*scale, v*scale, rgb, a, hit);
  }

  static boolean supports(int pattern, boolean pack) {
    return switch (pattern) {
      case FieldVisuals.STARS, FieldVisuals.CIRCUIT -> true;
      case FieldVisuals.GLASS, FieldVisuals.PRISM, FieldVisuals.FLUX, FieldVisuals.SILK,
          FieldVisuals.RUNES, FieldVisuals.FIREFLIES -> pack;
      default -> false;
    };
  }

  void draw(int pattern) {
    switch (pattern) {
      case FieldVisuals.STARS -> constellation();
      case FieldVisuals.CIRCUIT -> circuitry();
      case FieldVisuals.GLASS, FieldVisuals.PRISM -> facets(pattern == FieldVisuals.PRISM);
      case FieldVisuals.FLUX, FieldVisuals.SILK -> {
        boolean silk = pattern == FieldVisuals.SILK;
        strands(false, silk);
        if (silk) strands(true, true);
      }
      case FieldVisuals.RUNES -> runes();
      case FieldVisuals.FIREFLIES -> fireflies();
    }
  }

  // Offset rows make a triangular lattice. Each pair owns its lower and two sloping edges.
  private void facets(boolean prism) {
    final float pitch = 1.05f, rise = .909327f;
    int first = (int)Math.floor((bottom-.04f)/rise);
    for (int j = first; j*rise <= top+.04f; j++) {
      float y = j*rise, offset = (j & 1)*pitch*.5f;
      for (int i = (int)Math.floor((left-offset)/pitch)-1; i*pitch+offset <= right+.04f; i++) {
        float x = i*pitch+offset, u = x+pitch*.5f, v = y+rise;
        facet(x,y, x+pitch,y, u,v, hash(i,2*j),prism);
        facet(u,v, u+pitch,v, x+pitch,y, hash(i,2*j+1),prism);
        seam(x,y,x+pitch,y);
        seam(x,y,u,v);
        seam(x+pitch,y,u,v);
      }
    }
  }

  private void facet(float x, float y, float u, float v, float a, float b, int s, boolean prism) {
    float mid = (x+u+a)/3, height = (y+v+b)/3;
    float hit = energy(mid,height);
    float glint = Math.max(0, (float)Math.cos(mid*.87f - height*1.31f + phase*7 + (s & 255)*.006f));
    glint *= glint;
    glint *= glint;
    int tint = color;
    if (prism) {
      float turn = phase*2 + (s >>> 24)*.02454f;
      int spectrum = (int)(160 + 94*Math.cos(turn))<<16 | (int)(160 + 94*Math.cos(turn+2.0944))<<8
          | (int)(160 + 94*Math.cos(turn+4.1888));
      tint = EnergyColors.mix(color, spectrum, .81f);
    }
    float alpha = (.055f + (s >>> 24)*.00039f + glint*.17f + hit*.29f)*opacity;
    quad(x,y,u,v,a,b,a,b,EnergyColors.mix(tint,core,hit),Math.min(1,alpha),hit);
  }

  private void seam(float x, float y, float u, float v) {
    float hit = energy((x+u)*.5f, (y+v)*.5f);
    line(x,y,u,v,.010f + hit*.02f,EnergyColors.mix(color,core,.4f+hit),.31f + .64f*hit,hit);
  }

  private void strands(boolean warp, boolean silk) {
    float spacing = silk ? .40f : .36f;
    float step = detail == 0 ? .63f : detail == 1 ? .49f : detail == 2 ? .40f : .31f;
    float start = warp ? bottom : left, end = warp ? top : right;
    int first = (int)Math.floor(((warp ? left : bottom)-.62f)/spacing);
    int last = (int)Math.ceil(((warp ? right : top)+.62f)/spacing);
    for (int i = first; i <= last; i++) {
      int j = (int)Math.floor((start-.04f)/step);
      float x = j*step, y = strand(x, i*spacing, warp, silk);
      for (; x < end+.04f; j++) {
        float u = (j+1)*step, v = strand(u, i*spacing, warp, silk);
        float mid = (x+u)*.5f, across = (y+v)*.5f;
        float hit = warp ? energy(across,mid) : energy(mid,across);
        float glint = Math.max(0, (float)Math.sin(phase*12 - mid*2.1f + i*.52f));
        glint *= glint;
        float power = .30f + .30f*glint*glint + .67f*hit;
        int tint = EnergyColors.mix(warp ? accent : color,core,hit + .38f*glint);
        float r = (silk ? .014f : .019f) + hit*.021f;
        if (warp) line(y,x,v,u,r,tint,power*.84f,hit);
        else line(x,y,u,v,r,tint,power,hit);
        x = u;
        y = v;
      }
    }
  }

  private float strand(float x, float y, boolean warp, boolean silk) {
    if (silk) return y + .11f*(float)Math.sin(x*2.4f + phase*(warp ? -4 : 4) + y*.45f);
    return y + .41f*(float)Math.sin(1.5f*x + phase*4 + y*.69f)
        + .12f*(float)Math.sin(.78f*x - phase*3 - y*.54f);
  }

  private void fireflies() {
    int warm = EnergyColors.mix(color, 0xFFE26A, .77f);
    for (int i = (int)Math.floor(left)-1; i <= right+1; i++) {
      for (int j = (int)Math.floor(bottom)-1; j <= top+1; j++) {
        int s = hash(i,j);
        float offset = (s >>> 21)*.003068f;
        float x = i+.5f + .35f*(float)Math.sin(phase*(4+(s & 3)) + offset*2);
        float y = j+.5f + .29f*(float)Math.cos(phase*(6+(s & 1)) + offset*7);
        float hit = energy(x,y);
        float blink = .5f + .5f*(float)Math.sin(phase*7 + offset*5);
        float glow = Math.min(1,.29f + .71f*blink*blink + hit);
        float r = .021f + glow*.018f + hit*.034f;
        if (detail > 1) diamond(x,y,4*r,4*r,warm,glow*.12f,hit);
        if (detail > 0) diamond(x,y,2.1f*r,2.1f*r,warm,glow*.38f,hit);
        diamond(x,y,r,r,EnergyColors.highlight(warm, .47f+hit),glow,hit);
      }
    }
  }

  private static final float[] ARC = new float[20];
  static {
    for (int i = 0; i < ARC.length; i++) ARC[i] = (float)Math.cos(i*Math.PI/8);
  }

  private static final float RUNE_WAVE_SPEED = .20f;   // Blocks per tick
  /** The ring that lights the runes. It crosses one row of them at a time and leaves nothing lit behind it. */
  private static final HexFieldPattern.Style RUNE_WAVE = new HexFieldPattern.Style(32, RUNE_WAVE_SPEED, .40f,
      HexFieldPattern.Style.FIELD.impactColor(), 1);
  /** The same ring on the surface between the runes. Narrow, so the runes carry the light. */
  static final HexFieldPattern.Style RUNE_SURFACE_WAVE = new HexFieldPattern.Style(32, RUNE_WAVE_SPEED, .16f,
      HexFieldPattern.Style.FIELD.impactColor(), 1);

  private void runes() {
    final float step = 1.27f;
    for (int i = (int)Math.floor(left/step); i*step < right; i++) {
      for (int j = (int)Math.floor(bottom/step); j*step < top; j++) {
        float x = (i+.5f)*step, y = (j+.5f)*step;
        int s = hash(i,j);
        float hit = waves == ImpactWaves.NONE ? 0 : waves.sample(x*scale, y*scale, RUNE_WAVE);
        float pulse = .5f + .5f*(float)Math.sin(phase*5 + (s & 255));
        float power = .43f + .25f*pulse + .69f*hit;
        int hue = EnergyColors.mix(color, core, .28f + hit);
        float dx = s < 0 ? .20f : -.20f;
        glyph(x,y,dx,(s & 2) != 0,.020f + .020f*hit,hue,power,hit);
        if (hit > .04f && detail > 0) glyph(x,y,dx,(s & 2) != 0,.080f,accent,.34f*hit,hit);
        if (detail == 0) continue;
        for (int k = 0; k < 16; k++) {
          if (((k+s) & 7) < 2) continue;
          float glow = .34f + .14f*(float)Math.sin(phase*6 + k*.785398f + (s & 3));
          line(x+.45f*ARC[k],y+.45f*ARC[k+4],x+.45f*ARC[k+1],y+.45f*ARC[(k+5)%16],
              .013f + hit*.020f,EnergyColors.mix(accent, core, .5f*hit),glow+hit,hit);
        }
      }
    }
  }

  private void glyph(float x, float y, float dx, boolean tail, float width, int hue, float power, float hit) {
    line(x,y-.29f,x,y+.29f,width,hue,power,hit);
    line(x,y-.24f,x+dx,y-.05f,width*.9f,hue,power,hit);
    line(x-dx,y+.16f,x+dx*.72f,y-.14f,width*.9f,hue,power,hit);
    if (tail) line(x,y+.24f,x+dx,y+.08f,width*.9f,hue,power,hit);
  }

  private float energy(float x, float y) {
    return waves == ImpactWaves.NONE ? 0 : waves.sample(x*scale, y*scale, HexFieldPattern.Style.FIELD);
  }

  private static int hash(int x, int y) {
    int s = x * 0x9e3779b9 ^ y * 0x632be5ab ^ 0x68bc21eb;
    s = (s ^ s >>> 16) * 0x7feb352d;
    s = (s ^ s >>> 15) * 0x846ca68b;
    return s ^ s >>> 16;
  }

  private static float starCoord(int cell, int bits) {
    return (cell + .13f + (bits & 1023) * (.74f / 1024)) * 1.14f;
  }

  // One owner for every link, even when it crosses several independently drawn strips.
  private void constellation() {
    int x0 = (int)Math.floor(left / 1.14f) - 1, x1 = (int)Math.floor(right / 1.14f) + 1;
    int y0 = (int)Math.floor(bottom / 1.14f) - 1, y1 = (int)Math.floor(top / 1.14f) + 1;
    int silver = EnergyColors.highlight(color, .63f);
    for (int i = x0; i <= x1; i++) for (int j = y0; j <= y1; j++) {
      int s = hash(i, j);
      float x = starCoord(i, s), y = starCoord(j, s >>> 10);
      if ((s & 0x100000) == 0) link(x, y, i+1, j, silver);
      if ((s & 0x200000) == 0) link(x, y, i, j+1, silver);
      if ((s & 0x400000) == 0) link(x, y, i+1, j + (s < 0 ? 1 : -1), silver);
      if (x < left-.65f || x > right+.65f || y < bottom-.65f || y > top+.65f) continue;
      float hit = energy(x, y);
      float seed = (s >>> 23) / 512f;
      float blink = .5f + .5f * (float)Math.sin(phase * (9 + (s & 7)) + seed*47);
      float glow = Math.min(1, .56f + .28f*blink + .15f*seed + hit);
      float r = .024f + .032f*seed*seed + .060f*hit;
      int tint = EnergyColors.mix(silver, accent, seed);
      if (detail >= 1) diamond(x, y, 2.1f*r, 2.1f*r, tint, glow*.22f, hit);
      if (detail >= 2 && (seed > .63f || hit > .04f)) {
        float ray = (.7f + .35f*blink)*r + hit*.04f;
        diamond(x, y, 2.55f*ray, .36f*r, core, glow*.90f, hit);
        diamond(x, y, .33f*r, 3.75f*ray, core, glow*.90f, hit);
      }
      diamond(x, y, 1.18f*r, 1.25f*r, EnergyColors.highlight(tint, .41f+hit), glow, hit);
    }
    if (detail == 0) return;
    for (int i = x0; i <= x1; i++) for (int j = y0; j <= y1; j++) {
      for (int k = 0; k < detail; k++) {
        int s = hash(i + k*173, j - 67);
        float x = (i + (s & 1023) / 1024f) * 1.14f;
        float y = (j + ((s >>> 10) & 1023) / 1024f) * 1.14f;
        if (x < left-.08f || x > right+.08f || y < bottom-.08f || y > top+.08f) continue;
        float hit = energy(x, y);
        float r = .012f + .007f*(s >>> 31) + .036f*hit;
        float glow = .47f + .23f*(float)Math.cos(phase*18 + (s >>> 20)) + hit;
        diamond(x, y, r, r, s < 0 ? silver : core, glow, hit);
      }
    }
  }

  private void link(float x, float y, int i, int j, int silver) {
    int s = hash(i, j);
    float u = starCoord(i, s), v = starCoord(j, s >>> 10);
    float dx = u-x, dy = v-y;
    if (dx*dx + dy*dy > 2.73f) return;
    float hit = energy((x+u)*.5f, (y+v)*.5f);
    float light = .28f + .055f*(float)Math.cos(phase*6 + (s >>> 22));
    if (detail > 0 && hit > .04f)
      line(x, y, u, v, .060f, accent, hit*.37f, hit);
    line(x, y, u, v, .010f + .016f*hit, EnergyColors.mix(silver, core, hit), light + .86f*hit, hit);
  }

  // Coordinates in tenths of a block. A staggered repeat keeps bundles and terminal
  // clearances intact, including where adjacent tiles have opposite orientations.
  private static final int[][] TRACES = {
      {2,23, 9,23, 14,18, 23,18, 28,23, 37,23},
      {2,20, 8,20, 13,15, 24,15, 29,20, 34,20},
      {4,17, 7,17, 12,12, 25,12, 29,16, 33,16, 35,14, 35,11},
      {38,18, 38,9, 32,3, 28,3},
      {32,12, 32,8, 30,6, 23,6},
      {28,11, 26,9, 13,9, 7,3, 3,3},
      {20,3, 15,3, 12,6},
      {2,14, 2,9, 5,6},
      {6,13, 9,10},
      {15,22, 16,21, 21,21, 22,22}
  };

  private void circuitry() {
    int y0 = (int)Math.floor(bottom / 2.6f), y1 = (int)Math.floor(top / 2.6f);
    for (int j = y0; j <= y1; j++) {
      float offset = (j & 1) * 1.73f;
      int x0 = (int)Math.floor((left-offset) / 4), x1 = (int)Math.floor((right-offset) / 4);
      for (int i = x0; i <= x1; i++) {
        int s = hash(i, j);
        float dx = s < 0 ? -.1f : .1f, dy = (s & 1) == 0 ? .1f : -.1f;
        float x = i*4 + offset + (dx < 0 ? 4 : 0), y = j*2.6f + (dy < 0 ? 2.6f : 0);
        for (int k = 0; k < TRACES.length; k++) {
          int[] points = TRACES[k];
          float u = x+dx*points[0], v = y+dy*points[1];
          float t = phase*(6 + (k & 3)) + (hash(s, k) >>> 20);
          int hue = k % 3 == 0 ? accent : color;
          pad(u, v, t, hue);
          for (int n = 2; n < points.length; n += 2) {
            float a = x+dx*points[n], b = y+dy*points[n+1];
            float length = Math.max(Math.abs(a-u), Math.abs(b-v)) * (a != u && b != v ? 1.414214f : 1);
            float next = t-length*2.65f;
            trace(u, v, a, b, t, next, hue);
            u = a;
            v = b;
            t = next;
          }
          pad(u, v, t, hue);
        }
      }
    }
  }

  private void pad(float x, float y, float t, int hue) {
    if (x < left-.14f || x > right+.14f || y < bottom-.14f || y > top+.14f) return;
    float hit = energy(x, y);
    float power = Math.max(0, (float)Math.cos(t));
    power = power*power*power*power;
    float r = .060f + .024f*hit;
    if (detail > 0) box(x, y, r, r, hue, .63f + .31f*power + hit, hit);
    if (detail > 1 && power+hit > .02f)
      box(x, y, r*1.78f, r*1.78f, accent, .16f*power + .37f*hit, hit);
    box(x, y, .034f, .034f, core, .68f + .30f*power + hit, hit);
  }

  private void trace(float x, float y, float u, float v, float t, float end, int hue) {
    if (outside(x, y, u, v, .08f)) return;
    float hit = energy((x+u)*.5f, (y+v)*.5f);
    int lit = EnergyColors.mix(hue, core, .16f + hit);
    line(x, y, u, v, .017f + hit*.018f, lit, .47f + hit*.68f, hit);
    if (detail == 0) return;
    if (hit > .04f) line(x, y, u, v, .064f, accent, hit*.37f, hit);
    // Intersect a moving pulse with the path's arc length so it turns with the trace.
    float peak = (float)Math.floor((t+.47f) / 6.2831855f) * 6.2831855f;
    float from = Math.max(0, (t-peak-.47f)/(t-end)), to = Math.min(1, (t-peak+.47f)/(t-end));
    if (from >= to) return;
    float a = x+(u-x)*from, b = y+(v-y)*from, c = x+(u-x)*to, d = y+(v-y)*to;
    if (detail > 1) line(a,b,c,d,.045f,hue,.21f,hit);
    line(a,b,c,d,.018f,core,.93f,hit);
  }

  private boolean outside(float x, float y, float u, float v, float r) {
    return Math.max(x,u)+r <= left || Math.min(x,u)-r >= right
        || Math.max(y,v)+r <= bottom || Math.min(y,v)-r >= top;
  }

  private void box(float x, float y, float w, float h, int rgb, float alpha, float hit) {
    float a = Math.max(left, x-w), b = Math.max(bottom, y-h);
    float c = Math.min(right, x+w), d = Math.min(top, y+h);
    if (c <= a || d <= b) return;
    alpha = Math.min(1, alpha*opacity);
    out.emit(a,b,rgb,alpha,hit);
    out.emit(c,b,rgb,alpha,hit);
    out.emit(c,d,rgb,alpha,hit);
    out.emit(a,d,rgb,alpha,hit);
  }

  private void diamond(float x, float y, float w, float h, int rgb, float alpha, float hit) {
    quad(x-w,y, x,y-h, x+w,y, x,y+h, rgb,Math.min(1, alpha*opacity),hit);
  }

  private void line(float x, float y, float u, float v, float r, int rgb, float alpha, float hit) {
    if (outside(x,y,u,v,r)) return;
    float dx = u-x, dy = v-y;
    float length = (float)Math.sqrt(dx*dx + dy*dy);
    if (length < .0001f) return;
    int count = subdivide ? (int)Math.ceil(length*3) : 1;
    if (count == 1 && (dx == 0 || dy == 0)) {
      box((x+u)*.5f, (y+v)*.5f, dx == 0 ? r : length*.5f, dy == 0 ? r : length*.5f,
          rgb, alpha, hit);
      return;
    }
    float ox = -dy*r/length, oy = dx*r/length;
    float a = x, b = y;
    for (int k = 1; k <= count; k++) {
      float c = x+dx*k/count, d = y+dy*k/count;
      quad(a+ox,b+oy, a-ox,b-oy, c-ox,d-oy, c+ox,d+oy, rgb,Math.min(1, alpha*opacity), hit);
      a = c;
      b = d;
    }
  }

  // Clip the full footprint, including both sides of an oblique trace. Only the
  // boundary quads need scratch space. A convex clipped quad has at most eight corners.
  private void quad(float a,float b,float c,float d,float e,float f,float g,float h,
      int rgb,float alpha,float hit) {
    float lowX = Math.min(Math.min(a,c),Math.min(e,g)), highX = Math.max(Math.max(a,c),Math.max(e,g));
    float lowY = Math.min(Math.min(b,d),Math.min(f,h)), highY = Math.max(Math.max(b,d),Math.max(f,h));
    if (highX <= left || lowX >= right || highY <= bottom || lowY >= top) return;
    if (lowX >= left && highX <= right && lowY >= bottom && highY <= top) {
      out.emit(a,b,rgb,alpha,hit);
      out.emit(c,d,rgb,alpha,hit);
      out.emit(e,f,rgb,alpha,hit);
      out.emit(g,h,rgb,alpha,hit);
      return;
    }
    if (polygon == null) {
      polygon = new float[16];
      scratch = new float[16];
    }
    polygon[0]=a; polygon[1]=b; polygon[2]=c; polygon[3]=d;
    polygon[4]=e; polygon[5]=f; polygon[6]=g; polygon[7]=h;
    int n = 8;
    if (lowX < left) n = clip(n,0,left,true);
    if (highX > right) n = clip(n,0,right,false);
    if (lowY < bottom) n = clip(n,1,bottom,true);
    if (highY > top) n = clip(n,1,top,false);
    for (int k = 2; k+2 < n; k += 4) {
      int last = Math.min(k+4,n-2);
      out.emit(polygon[0],polygon[1],rgb,alpha,hit);
      out.emit(polygon[k],polygon[k+1],rgb,alpha,hit);
      out.emit(polygon[k+2],polygon[k+3],rgb,alpha,hit);
      out.emit(polygon[last],polygon[last+1],rgb,alpha,hit);
    }
  }

  private int clip(int size, int axis, float edge, boolean lower) {
    int n = 0, other = 1-axis;
    for (int p = size-2, q = 0; q < size; p = q, q += 2) {
      float a = polygon[p+axis], b = polygon[q+axis];
      boolean inside = lower ? b >= edge : b <= edge;
      if (inside != (lower ? a >= edge : a <= edge)) {
        scratch[n+axis] = edge;
        scratch[n+other] = polygon[p+other] + (polygon[q+other]-polygon[p+other]) * ((edge-a)/(b-a));
        n += 2;
      }
      if (inside) {
        scratch[n++] = polygon[q];
        scratch[n++] = polygon[q+1];
      }
    }
    float[] swap = polygon;
    polygon = scratch;
    scratch = swap;
    return n;
  }
}
