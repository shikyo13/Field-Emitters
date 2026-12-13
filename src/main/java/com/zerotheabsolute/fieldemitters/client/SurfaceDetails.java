package com.zerotheabsolute.fieldemitters.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.zeromods.core.animation.EnergyColors;
import com.zerotheabsolute.fieldemitters.*;
import java.util.*;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Physical highlights shared with the pack renderer. Coordinates stay on the local shell. */
final class SurfaceDetails {
  private static final Vec3 CENTER = new Vec3(.5,0,.5);
  private static final Vec3 UP = new Vec3(0,1,0);
  private record Plate(Vec3 a, Vec3 b, Vec3 c, Vec3 n, double seed) {}
  private record Star(Vec3 normal, Vec3 position, Vec3 dx, Vec3 dy, float seed) {}
  private record Link(int a, int b) {}
  private final ArrayList<Plate> plates = new ArrayList<>();
  private final ArrayList<Star> stars = new ArrayList<>();
  private final ArrayList<Link> links = new ArrayList<>();
  private final HashMap<Long,Integer> indices = new HashMap<>();
  private final Set<Long> edges = new HashSet<>();
  private final DomeTerrain.Profile floor;
  private final int radius;
  private final double offset;
  private final boolean sky;
  private final int pattern;
  private float[] energy;

  static void draw(EmitterEntity e, ShellMesh mesh, VertexConsumer v, Matrix4f m,
      DomeTerrain.Profile floor, double minimum, float progress, float alpha, float time,
      List<SphereRenderer.Ripple> hits) {
    int pattern=e.controls.pattern;
    int detail=FieldVisuals.detail(e);
    if (detail==0 || (pattern!=4 && pattern!=6 && pattern!=10 && pattern!=16)) return;
    var surface=mesh.details;
    if (surface==null || surface.pattern!=pattern)
      surface=mesh.details=new SurfaceDetails(e, floor, pattern);
    float opacity=alpha*FieldVisuals.intensity(e.controls);
    if (surface.sky) surface.stars(e,v,m,minimum,progress,opacity,time,hits,detail);
    else surface.facets(e,v,m,minimum,progress,opacity,time,hits);
  }

  private SurfaceDetails(EmitterEntity e, DomeTerrain.Profile terrain, int pattern) {
    floor=terrain;
    radius=e.controls.sphereRadius;
    this.pattern=pattern;
    sky=pattern==6 || pattern==16;
    offset=sky ? Math.floorMod(e.getBlockPos().asLong()*65537L+e.getBlockPos().getX(),8191)*.00076 : 0;
    double g=(Math.sqrt(5)-1)*.5, h=1-g;
    for(int i=-1;i<=1;i+=2) for(int j=-1;j<=1;j+=2) for(int k=-1;k<=1;k+=2) {
      var a=new Vec3(0,j*g,k*h);
      var b=new Vec3(i*h,0,k*g);
      var c=new Vec3(i*g,j*h,0);
      face(a,b,c);
      if(i>0)face(a,b,new Vec3(-h,0,k*g));
      if(j>0)face(b,c,new Vec3(i*g,-h,0));
      if(k>0)face(c,a,new Vec3(0,j*g,-h));
    }
    energy=new float[stars.size()];
    indices.clear(); edges.clear();
  }

  private void face(Vec3 a, Vec3 b, Vec3 c) {
    for (int i=0;i<8;i++) for(int j=0;i+j<8;j++) {
      var start=at(a,b,c,i,j);
      var right=at(a,b,c,i+1,j);
      var left=at(a,b,c,i,j+1);
      triangle(start,right,left);
      if (i+j<7) triangle(left,right,at(a,b,c,i+1,j+1));
    }
  }

  private Vec3 at(Vec3 a, Vec3 b, Vec3 c, int i, int j) {
    var n=a.scale(8-i-j).add(b.scale(i)).add(c.scale(j)).normalize();
    return sky?n.yRot((float)offset):n;
  }

  private static double hash(double x) { return Mth.frac(Math.sin(x)*43758.5453); }
  private static double seed(Vec3 n) { return hash(n.x*127.1+n.y*311.7+n.z*83.2); }

  private void triangle(Vec3 a, Vec3 b, Vec3 c) {
    if(sky){
      int i=star(a), j=star(b), k=star(c);
      connect(i,j); connect(j,k); connect(k,i);
    } else {
      var n=a.add(b).add(c).normalize();
      Vec3 x=CENTER.add(a.scale(radius)),y=CENTER.add(b.scale(radius)),z=CENTER.add(c.scale(radius));
      if(floor!=null && (!clear(x)||!clear(y)||!clear(z)||!clear(CENTER.add(n.scale(radius))))) return;
      plates.add(new Plate(x,y,z,n,seed(n)));
    }
  }

  private boolean clear(Vec3 p) {return floor==null || p.y>=floor.height(p.x,p.z)-.001;}

  private int star(Vec3 n) {
    long key=(Math.round(10000*n.x) & 65535L) | ((long)(Math.round(10000*n.y)+10000)<<16);
    key=(key&0xffffffffL) ^ ((Math.round(n.z*10000)+10000)<<32);
    Integer prior=indices.get(key);
    if(prior!=null)return prior;
    double f=seed(n);
    n=n.add((f-.5)*.087,(hash(f*689)-.5)*.079,(hash(f*91)-.5)*.094).normalize();
    Vec3 p=CENTER.add(n.scale(radius-.045+f*.098));
    if(!clear(p))return -1;
    var dx=n.cross(Math.abs(n.y)>.997?new Vec3(1,0,0):UP).normalize();
    int i=stars.size();
    stars.add(new Star(n,p,dx,n.cross(dx),(float)f));
    indices.put(key,i);
    return i;
  }

  private void connect(int i,int j) {
    if(i<0 || j<0 || i==j)return;
    long key=((long)Math.min(i,j)<<32)|Math.max(i,j);
    if(edges.add(key)&&clear(stars.get(i).position.lerp(stars.get(j).position,.5)))
      links.add(new Link(i,j));
  }

  private void facets(EmitterEntity e, VertexConsumer v, Matrix4f m, double min,
      float progress, float opacity, float time, List<SphereRenderer.Ripple> hits) {
    int bright=EnergyColors.mix(e.color,0xFFFFFF,.68f);
    boolean pack=!FieldMaterial.supported();
    if(!pack && hits.isEmpty() && progress>=1)return;
    for(var plate:plates){
      float reveal=ShellDetails.visibility(e,plate.n,min,progress);
      if(reveal<=.001f)continue;
      float press=hits.isEmpty()?0:SphereRenderer.ripple(plate.n,hits,radius);
      double hinge=1-reveal-press*.31;
      if(!pack && Math.abs(hinge)<.006) continue;
      Vec3 bottom=plate.b.lerp(plate.c,.5);
      Vec3 tip=bottom.lerp(plate.a,Math.cos(hinge*1.14))
          .add(plate.n.scale(Math.sin(hinge*1.14)*radius*.126));
      if(!clear(tip))continue;
      float fade=opacity*reveal;
      float lit=(float)(.07+.09*Math.cos(plate.seed*14+time*.73)+.48*press);
      int edge=EnergyColors.mix(e.color,bright,(float)plate.seed);
      SphereRenderer.quad(v,m,tip,plate.b,plate.c,plate.c,edge,Math.min(.86f,fade*(.06f+Math.max(0,lit))));
      float edgeAlpha=Math.min(.97f,fade*(.14f+.76f*press+.26f*(1-reveal)));
      if(pack || press>.025 || reveal<1){
        SphereRenderer.ray(v,m,plate.b,tip,bright,.014f,edgeAlpha);
        SphereRenderer.ray(v,m,tip,plate.c,bright,.012f,edgeAlpha);
      }
    }
  }

  private void stars(EmitterEntity e, VertexConsumer v, Matrix4f m, double min,
      float progress,float opacity,float time,List<SphereRenderer.Ripple> hits,int quality) {
    int bright=FieldVisuals.accent(e.controls,e.color);
    boolean flies=pattern==16;
    Vec3 eye=FieldRenderClock.preview(e)?Vec3.ZERO:net.minecraft.client.Minecraft.getInstance()
        .gameRenderer.getMainCamera().getPosition().subtract(SphereField.center(e));
    for(int i=0;i<stars.size();i++){
      var s=stars.get(i);
      float reveal=ShellDetails.visibility(e,s.normal,min,progress);
      energy[i]=0;
      if(reveal<=0)continue;
      float wave=hits.isEmpty()?0:SphereRenderer.ripple(s.normal,hits,radius);
      double separation=eye.lengthSqr()+radius*radius-2*radius*s.normal.dot(eye);
      float proximity=separation>=16?0:(float)(1-Math.sqrt(Math.max(0,separation))*.25);
      energy[i]=Math.min(1,wave*(flies?2.6f:1.92f)+.68f*proximity);
      float blink=.5f+.5f*Mth.sin(time*(.95f+s.seed)+s.seed*47);
      float level=opacity*reveal;
      float r=radius*(.0022f+.0028f*s.seed*s.seed+.0066f*energy[i]);
      float power=Math.min(1,(.31f+.55f*blink+energy[i])*level);
      int hue=flies?EnergyColors.mix(e.color,0xFFEF70,.81f):EnergyColors.mix(0xFFFFFF,bright,s.seed);
      Vec3 p=flies ? s.position.add(s.dx.scale(.29*Math.cos(time*.77+s.seed*89)))
          .add(s.dy.scale(.34*Math.sin(time*.49+s.seed*32))) : s.position;
      if(!clear(p))continue;
      // A passing wave wakes even a light at the dark end of its blink cycle.
      float flash = flies ? blink + (1 - blink) * energy[i] : 1;
      square(v,m,p,s.dx,s.dy,r,hue,power*flash);
      if(quality>1){
        square(v,m,p,s.dx,s.dy,r*2.3,hue,power*.20f);
        if(energy[i]>.14f) {
          square(v,m,p,s.dx,s.dy,r*4.5,hue,power*(flies?.16f:.087f));
          square(v,m,p,s.dx,s.dy,r*.69,0xFFFFFB,power);
        }
        if(!flies && (s.seed>.84f || energy[i]>.17f)){
          SphereRenderer.ray(v,m,p.add(s.dy.scale(r*3)),p.subtract(s.dy.scale(r*3)),hue,r*.16f,power*.89f);
          SphereRenderer.ray(v,m,p.add(s.dx.scale(r*2)),p.subtract(s.dx.scale(r*2)),hue,r*.13f,power*.76f);
        }
      }
    }
    if(flies)return;
    for(var edge:links) {
      var a=stars.get(edge.a);var b=stars.get(edge.b);
      if(progress<1&&(ShellDetails.visibility(e,a.normal,min,progress)<.9||
          ShellDetails.visibility(e,b.normal,min,progress)<.9)) continue;
      double seed=hash(edge.a*173.1+edge.b*52.61);
      if(seed>.64) continue;
      float j=energy[edge.a],k=energy[edge.b],glow=Math.max(j,k);
      float shooting=e.controls.animation&&quality>1?(float)Mth.frac(time*.69+seed*57):0;
      boolean trail=seed<.014 && shooting>0 && shooting<.34;
      if(glow<.03f && seed>.056 && !trail) continue;
      Vec3 p=j>=k?a.position:b.position, q=j>=k?b.position:a.position;
      float span=trail?shooting/.34f:glow<.03f?1:Math.min(1,glow*1.8f);
      Vec3 tip=p.lerp(q,span);
      float alpha=Math.min(1,opacity*(trail?.85f:.105f+.88f*glow));
      SphereRenderer.ray(v,m,trail?p.lerp(q,Math.max(0,span-.48)):p,tip,bright,.013f+.018f*glow,alpha);
      if(glow>.25f)SphereRenderer.ray(v,m,p,tip,bright,.071f,alpha*.19f);
      if(trail||glow>.3f)square(v,m,tip,a.dx,a.dy,.052,0xFFFBEB,alpha);
    }
  }

  static void square(VertexConsumer v, Matrix4f m, Vec3 p, Vec3 a, Vec3 b, double r, int color, float power){
    a=a.scale(r); b=b.scale(r);
    SphereRenderer.quad(v,m,p.subtract(a).subtract(b),p.add(a).subtract(b),
        p.add(a).add(b),p.subtract(a).add(b),color,Math.min(1,power));
  }
}
