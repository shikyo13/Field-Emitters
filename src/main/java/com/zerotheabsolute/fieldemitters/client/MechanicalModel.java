package com.zerotheabsolute.fieldemitters.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.zerotheabsolute.fieldemitters.FieldEmitters;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.io.*;
import java.util.*;
import java.util.zip.GZIPInputStream;

/** Rigid mesh parts and sampled authoring poses; no scene interpreter is required at runtime. */
final class MechanicalModel {
  private static final Map<String, MechanicalModel> MODELS = new java.util.concurrent.ConcurrentHashMap<>();
  private final int frames, fps;
  private final Material[] materials;
  private final Part[] parts;
  private final Batch[] compact, extended;
  private final Vector3f compactCenter;
  private final Layer[] compactLayers, extendedLayers;
  private final Matrix4f transform = new Matrix4f();

  static void clear() { MODELS.clear(); }
  static MechanicalModel get(String name) { return MODELS.computeIfAbsent(name, MechanicalModel::load); }
  private static ResourceLocation id(String path) { return new ResourceLocation(FieldEmitters.ID, path); }

  private static MechanicalModel load(String name) {
    try (var raw = Minecraft.getInstance().getResourceManager().open(id("mechanisms/" + name + ".fem"));
         var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw)))) {
      return new MechanicalModel(in);
    } catch (IOException ex) { throw new UncheckedIOException("Cannot read mechanism " + name, ex); }
  }

  private MechanicalModel(DataInputStream in) throws IOException {
    int format = in.readInt();
    if (format != 0x46454D31 && format != 0x46454D32) throw new IOException("Unsupported mechanism format");
    boolean affine = format == 0x46454D32;
    fps = count(in, 240); frames = count(in, 10000);
    materials = new Material[count(in, 256)];
    for (int i = 0; i < materials.length; i++) {
      var texture = id(in.readUTF()); var offName = in.readUTF(); int ticks = in.readInt();
      if (ticks < 0 || ticks > 1200) throw new IOException("Invalid texture frame duration");
      materials[i] = new Material(texture, offName.isEmpty() ? texture : id(offName), ticks, floats(in, 4));
    }
    parts = new Part[count(in, 4096)];
    for (int i = 0; i < parts.length; i++) {
      var name = in.readUTF();
      var joint = name.contains("|") ? name.substring(0, name.indexOf('|')) : "fixed";
      int length = count(in, frames); var keys = new Key[length]; int previous = -1;
      for (int j = 0; j < length; j++) {
        int frame = in.readInt();
        if (frame <= previous || frame >= frames) throw new IOException("Unordered mechanism keyframes");
        keys[j] = new Key(frame, floats(in, affine ? 16 : 10)); previous = frame;
      }
      var batches = new Batch[count(in, materials.length)];
      for (int j = 0; j < batches.length; j++) {
        int material = in.readInt(); int vertices = count(in, 1000000);
        if (material < 0 || material >= materials.length || vertices % 4 != 0) throw new IOException("Invalid mesh batch");
        batches[j] = new Batch(material, floats(in, vertices * 8), false);
      }
      parts[i] = new Part(joint, affine, keys, orient(batches));
    }
    if (in.read() != -1) throw new IOException("Trailing mechanism data");
    compact = bake(0); extended = bake(frames - 1);
    compactCenter = center(compact);
    compactLayers = layers(0); extendedLayers = layers(frames - 1);
  }

  /**
   * Some exported solids are inside out; their normals point inward, so they light as if facing
   * away. A closed part is turned outward. An open part has no inside, so the chunk mesh, which
   * culls back faces, draws both of its sides as the block-entity renderer always has.
   */
  private static Batch[] orient(Batch[] batches) {
    record Point(long x, long y, long z) {}
    record Edge(Point a, Point b) {}
    var edges = new HashMap<Edge, Integer>();
    double volume = 0;
    for (var batch : batches) {
      var v = batch.vertices;
      for (int q = 0; q < v.length; q += 32) {
        var points = new Point[4];
        for (int i = 0; i < 4; i++) {
          int s = q + i * 8;
          points[i] = new Point(Math.round(v[s] * 1e4), Math.round(v[s+1] * 1e4), Math.round(v[s+2] * 1e4));
        }
        for (int i = 0; i < 4; i++) {
          var a = points[i]; var b = points[(i + 1) % 4];
          if (a.equals(b)) continue;
          boolean order = a.x != b.x ? a.x < b.x : a.y != b.y ? a.y < b.y : a.z < b.z;
          edges.merge(order ? new Edge(a, b) : new Edge(b, a), 1, Integer::sum);
        }
        volume += triple(v, q, q + 8, q + 16) + triple(v, q, q + 16, q + 24);
      }
    }
    boolean closed = edges.values().stream().allMatch(n -> n % 2 == 0);
    if (!closed) return Arrays.stream(batches).map(b -> new Batch(b.material, b.vertices, true)).toArray(Batch[]::new);
    if (volume < 0) for (var batch : batches) {
      var v = batch.vertices;
      for (int q = 0; q < v.length; q += 32) {
        // Reverse the winding (swap vertices 1 and 3) and the normals.
        for (int i = 0; i < 8; i++) { float t = v[q + 8 + i]; v[q + 8 + i] = v[q + 24 + i]; v[q + 24 + i] = t; }
        for (int s = q; s < q + 32; s += 8) { v[s+5] = -v[s+5]; v[s+6] = -v[s+6]; v[s+7] = -v[s+7]; }
      }
    }
    return batches;
  }

  private static double triple(float[] v, int a, int b, int c) {
    double bx = v[b], by = v[b+1], bz = v[b+2], cx = v[c], cy = v[c+1], cz = v[c+2];
    return v[a] * (by * cz - bz * cy) + v[a+1] * (bz * cx - bx * cz) + v[a+2] * (bx * cy - by * cx);
  }

  private static Vector3f center(Batch[] batches) {
    var min = new Vector3f(Float.POSITIVE_INFINITY);
    var max = new Vector3f(Float.NEGATIVE_INFINITY);
    for (var batch : batches) for (int i = 0; i < batch.vertices.length; i += 8) {
      float x = batch.vertices[i], y = batch.vertices[i + 1], z = batch.vertices[i + 2];
      min.x = Math.min(min.x, x); min.y = Math.min(min.y, y); min.z = Math.min(min.z, z);
      max.x = Math.max(max.x, x); max.y = Math.max(max.y, y); max.z = Math.max(max.z, z);
    }
    return min.add(max).mul(.5f);
  }

  void centerCompact(PoseStack pose) {
    pose.translate(-compactCenter.x, -compactCenter.y, -compactCenter.z);
  }

  private volatile float[] fitted;

  /**
   * Centres the folded layers that {@code joints} accepts and scales their longest side to one
   * block, so an item fills its slot the way a full block does.
   */
  void fitCompact(PoseStack pose, java.util.function.Predicate<String> joints) {
    var fit = fitted;
    if (fit == null) {
      var min = new Vector3f(Float.POSITIVE_INFINITY); var max = new Vector3f(Float.NEGATIVE_INFINITY);
      for (var layer : compactLayers) if (joints.test(layer.joint)) for (var batch : layer.batches)
        for (int i = 0; i < batch.vertices.length; i += 8) {
          min.min(new Vector3f(batch.vertices[i], batch.vertices[i+1], batch.vertices[i+2]));
          max.max(new Vector3f(batch.vertices[i], batch.vertices[i+1], batch.vertices[i+2]));
        }
      var size = new Vector3f(max).sub(min); var centre = min.add(max).mul(.5f);
      fitted = fit = new float[] {1 / Math.max(size.x, Math.max(size.y, size.z)), centre.x, centre.y, centre.z};
    }
    pose.scale(fit[0], fit[0], fit[0]);
    pose.translate(-fit[1], -fit[2], -fit[3]);
  }

  private static int count(DataInputStream in, int limit) throws IOException {
    int n = in.readInt(); if (n < 1 || n > limit) throw new IOException("Invalid mechanism count: " + n); return n;
  }
  private static float[] floats(DataInputStream in, int n) throws IOException {
    var values = new float[n];
    for (int i = 0; i < n; i++) { values[i] = in.readFloat(); if (!Float.isFinite(values[i])) throw new IOException("Non-finite mechanism value"); }
    return values;
  }

  private record Key(int frame, float[] values) {}
  /** {@code twoSided}: an open surface, seen from both sides. */
  private record Batch(int material, float[] vertices, boolean twoSided) {}
  private record Layer(String joint, Batch[] batches) {}
  interface JointPose { boolean apply(String joint, PoseStack pose); }
  private static final class Part {
    final String joint;
    final boolean affine;
    final Key[] keys; final Batch[] batches;
    final Quaternionf from = new Quaternionf(), to = new Quaternionf();
    final Matrix4f next = new Matrix4f();
    Part(String joint, boolean affine, Key[] keys, Batch[] batches) {
      this.joint = joint; this.affine = affine; this.keys = keys; this.batches = batches;
    }
    Matrix4f sample(float frame, Matrix4f out) {
      int low = 0, high = keys.length - 1;
      while (high - low > 1) { int mid = (low + high) >>> 1; if (keys[mid].frame <= frame) low = mid; else high = mid; }
      var a = keys[low]; var b = keys[high];
      float t = a.frame == b.frame ? 0 : net.minecraft.util.Mth.clamp((frame - a.frame) / (b.frame - a.frame), 0, 1);
      var x = a.values; var y = b.values;
      // Affine keys retain shear from nonuniform parent scales in the authored mechanism.
      if (affine) return out.set(x).lerp(next.set(y), t);
      from.set(x[4], x[5], x[6], x[3]); to.set(y[4], y[5], y[6], y[3]); from.slerp(to, t);
      return out.translationRotateScale(mix(x[0], y[0], t), mix(x[1], y[1], t), mix(x[2], y[2], t),
          from.x, from.y, from.z, from.w, mix(x[7], y[7], t), mix(x[8], y[8], t), mix(x[9], y[9], t));
    }
    private static float mix(float a, float b, float t) { return a + (b - a) * t; }
  }

  private Batch[] bake(float frame) {
    return bake(frame, null);
  }

  private Layer[] layers(float frame) {
    var result = new ArrayList<Layer>();
    for (var joint : Arrays.stream(parts).map(p -> p.joint).distinct().toList())
      result.add(new Layer(joint, bake(frame, joint)));
    return result.toArray(Layer[]::new);
  }

  private Batch[] bake(float frame, String joint) {
    // Batches are grouped by material and by whether their surfaces are two-sided.
    int groups = materials.length * 2;
    int[] sizes = new int[groups];
    for (var part : parts) if (joint == null || part.joint.equals(joint))
      for (var batch : part.batches) sizes[group(batch)] += batch.vertices.length;
    var data = new float[groups][]; int[] offsets = new int[groups];
    for (int i = 0; i < data.length; i++) data[i] = new float[sizes[i]];
    var position = new Vector3f(); var normal = new Vector3f(); var normalMatrix = new Matrix3f();
    for (var part : parts) {
      if (joint != null && !part.joint.equals(joint)) continue;
      part.sample(frame, transform); transform.normal(normalMatrix);
      for (var batch : part.batches) {
        var source = batch.vertices; var target = data[group(batch)]; int offset = offsets[group(batch)];
        for (int i = 0; i < source.length; i += 8) {
          transform.transformPosition(source[i], source[i+1], source[i+2], position);
          normal.set(source[i+5], source[i+6], source[i+7]).mul(normalMatrix).normalize();
          target[offset++] = position.x; target[offset++] = position.y; target[offset++] = position.z;
          target[offset++] = source[i+3]; target[offset++] = source[i+4];
          target[offset++] = normal.x; target[offset++] = normal.y; target[offset++] = normal.z;
        }
        offsets[group(batch)] = offset;
      }
    }
    var batches = new ArrayList<Batch>();
    for (int i = 0; i < data.length; i++) if (data[i].length != 0) batches.add(new Batch(i / 2, data[i], i % 2 == 1));
    return batches.toArray(Batch[]::new);
  }

  private static int group(Batch batch) { return batch.material * 2 + (batch.twoSided ? 1 : 0); }

  void render(float ageTicks, float worldTicks, boolean powered, int color,
      PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
    render(ageTicks, worldTicks, powered, color, pose, buffers, light, overlay, null);
  }

  void render(float ageTicks, float worldTicks, boolean powered, int color,
      PoseStack pose, MultiBufferSource buffers, int light, int overlay, JointPose joints) {
    render(ageTicks, worldTicks, powered, color, pose, buffers, light, overlay, joints, false);
  }

  /** With {@code litOnly}, a settled mechanism draws only its lit materials; its chunk mesh has the rest. */
  void render(float ageTicks, float worldTicks, boolean powered, int color,
      PoseStack pose, MultiBufferSource buffers, int light, int overlay, JointPose joints, boolean litOnly) {
    float frame = net.minecraft.util.Mth.clamp(ageTicks * fps / 20f, 0, frames - 1);
    if (frame == 0 || frame == frames - 1) {
      if (litOnly && frame == frames - 1) {
        for (var layer : extendedLayers) {
          if (Arrays.stream(layer.batches).noneMatch(batch -> lit(batch.material))) continue;
          pose.pushPose();
          if (joints == null || joints.apply(layer.joint, pose)) for (var batch : layer.batches)
            if (lit(batch.material)) draw(batch, pose, buffers, worldTicks, powered, color, light, overlay);
          pose.popPose();
        }
        return;
      }
      if (joints != null) {
        for (var layer : frame == 0 ? compactLayers : extendedLayers) {
          pose.pushPose();
          if (joints.apply(layer.joint, pose)) for (var batch : layer.batches)
            draw(batch, pose, buffers, worldTicks, powered, color, light, overlay);
          pose.popPose();
        }
        return;
      }
      for (var batch : frame == 0 ? compact : extended)
        draw(batch, pose, buffers, worldTicks, powered, color, light, overlay);
      return;
    }
    // Material-major drawing shares buffers across all rigid parts during deployment.
    for (int material = 0; material < materials.length; material++) {
      for (var part : parts) for (var batch : part.batches) if (batch.material == material) {
        pose.pushPose();
        if (joints == null || joints.apply(part.joint, pose)) {
          pose.mulPoseMatrix(part.sample(frame, transform));
          pose.last().normal().mul(new org.joml.Matrix3f(transform).invert().transpose());
          draw(batch, pose, buffers, worldTicks, powered, color, light, overlay);
        }
        pose.popPose();
      }
    }
  }

  /** Lit materials change with power and colour, so the block-entity renderer always draws them. */
  boolean lit(int material) { return materials[material].ticks > 0; }
  int materials() { return materials.length; }
  /** Block-atlas sprite name for a material's texture. */
  ResourceLocation sprite(int material) {
    var path = materials[material].texture.getPath();
    return new ResourceLocation(materials[material].texture.getNamespace(),
        path.substring("textures/".length(), path.length() - ".png".length()));
  }
  boolean tinted(int material) {
    var c = materials[material].color;
    return c[0] != 1 || c[1] != 1 || c[2] != 1;
  }
  int tint(int material) {
    var c = materials[material].color;
    return 0xFF000000 | Math.round(c[0] * 255) << 16 | Math.round(c[1] * 255) << 8 | Math.round(c[2] * 255);
  }

  interface QuadSink { void accept(int material, float[] quad, boolean twoSided); }

  /**
   * The final pose without lit materials, for the chunk mesh. Each joint's layer is moved by the
   * matrix {@code joints} gives it (none for a fixed joint), then by {@code base}. A quad is 32
   * floats: four vertices of position, texture coordinate and normal.
   */
  void rest(java.util.function.Function<String, Matrix4f> joints, Matrix4f base, QuadSink sink) {
    var position = new Vector3f(); var normal = new Vector3f();
    for (var layer : extendedLayers) {
      var joint = joints == null ? null : joints.apply(layer.joint);
      var matrix = joint == null ? new Matrix4f(base) : new Matrix4f(base).mul(joint);
      var normals = matrix.normal(new Matrix3f());
      for (var batch : layer.batches) {
        if (lit(batch.material)) continue;
        var v = batch.vertices;
        for (int q = 0; q < v.length; q += 32) {
          var out = new float[32];
          for (int s = q, d = 0; d < 32; s += 8, d += 8) {
            matrix.transformPosition(v[s], v[s+1], v[s+2], position);
            normal.set(v[s+5], v[s+6], v[s+7]).mul(normals).normalize();
            out[d] = position.x; out[d+1] = position.y; out[d+2] = position.z;
            out[d+3] = v[s+3]; out[d+4] = v[s+4];
            out[d+5] = normal.x; out[d+6] = normal.y; out[d+7] = normal.z;
          }
          sink.accept(batch.material, out, batch.twoSided);
        }
      }
    }
  }

  private record Material(ResourceLocation texture, ResourceLocation off, int ticks, float[] color) {}
  private void draw(Batch batch, PoseStack pose, MultiBufferSource buffers,
      float time, boolean powered, int color, int light, int overlay) {
    var mat = materials[batch.material]; boolean active = powered && mat.ticks > 0;
    var texture = mat.ticks > 0 && !active ? mat.off : mat.texture;
    var consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(texture));
    int r = Math.round(mat.color[0] * (active ? (color >> 16 & 255) : 255));
    int g = Math.round(mat.color[1] * (active ? (color >> 8 & 255) : 255));
    int b = Math.round(mat.color[2] * (active ? (color & 255) : 255));
    int a = Math.round(mat.color[3] * 255);
    int lighting = active ? LightTexture.FULL_BRIGHT : light;
    int imageFrame = active ? Math.floorMod((int)Math.floor(time / mat.ticks), 16) : 0;
    var v = batch.vertices; var p = pose.last();
    for (int i = 0; i < v.length; i += 8) {
      float u = v[i+3], y = v[i+4];
      if (active) { u = net.minecraft.util.Mth.clamp(u, .5f/64, 1-.5f/64); y = (imageFrame + net.minecraft.util.Mth.clamp(y, .5f/64, 1-.5f/64)) / 16; }
      consumer.vertex(p.pose(), v[i], v[i+1], v[i+2]).color(r, g, b, a)
          .uv(u, y).overlayCoords(overlay).uv2(lighting).normal(p.normal(), v[i+5], v[i+6], v[i+7]).endVertex();
    }
  }
}
