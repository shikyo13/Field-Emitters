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
  private record Draw(Part part, Batch batch) {}
  private final Draw[] deployment;
  private final Layer[] compactLayers, extendedLayers, litLayers;
  private final Vector3f compactCenter = new Vector3f();
  private final Vector3f faceNormal = new Vector3f();
  private final Matrix3f normalMatrix = new Matrix3f();
  private final Matrix4f transform = new Matrix4f();

  private static final ResourceLocation[] FINISHES = java.util.stream.Stream.of(
      "mechanism", "finish/steel", "finish/copper", "finish/ceramic", "finish/graphite",
      "finish/obsidian", "finish/weathered")
      .map(path -> id("textures/block/"+path+".png")).toArray(ResourceLocation[]::new);

  private static ResourceLocation skin(ResourceLocation texture, int finish) {
    return finish>0 && finish<FINISHES.length && texture.equals(FINISHES[0]) ? FINISHES[finish] : texture;
  }

  static void registerFinishes() {
    net.minecraft.client.renderer.item.ItemProperties.register(FieldEmitters.TUNER.get(), id("finish"),
        (stack, level, entity, seed) -> FieldVisuals.finish()/8f);
  }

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
    // FEM3 stores rigid parts with translation, rotation and scale keys.
    int format = in.readInt();
    if (format != 0x46454D33) throw new IOException("Unsupported mechanism format");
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
      int length = count(in, frames);
      int stride = 10;
      var times = new int[length];
      var keys = new float[length * stride];
      for (int j = 0; j < length; j++) {
        int frame = in.readInt();
        if (frame < 0 || frame >= frames || (j > 0 && frame <= times[j - 1])) throw new IOException("Unordered mechanism keyframes");
        times[j] = frame;
        readFloats(in, keys, j * stride, stride);
      }
      var batches = new Batch[count(in, materials.length)];
      for (int j = 0; j < batches.length; j++) {
        int material = in.readInt();
        int vertices = count(in, 1000000);
        if (material < 0 || material >= materials.length || vertices % 4 != 0) throw new IOException("Invalid mesh batch");
        batches[j] = new Batch(material, floats(in, vertices * 8));
      }
      parts[i] = new Part(joint, times, keys, batches);
    }
    if (in.read() != -1) throw new IOException("Trailing mechanism data");
    var order = new ArrayList<Draw>();
    if (frames > 1) {
      for (var part : parts) for (var batch : part.batches) order.add(new Draw(part, batch));
      order.sort(Comparator.comparingInt(draw -> draw.batch.material));
    }
    deployment = order.toArray(Draw[]::new);
    compactLayers = layers(0);
    var min = new Vector3f(Float.POSITIVE_INFINITY);
    var max = new Vector3f(Float.NEGATIVE_INFINITY);
    for (var layer : compactLayers) for (var batch : layer.batches) {
      var v = batch.vertices;
      for (int i = 0; i < v.length; i += 8) {
        compactCenter.set(v[i], v[i + 1], v[i + 2]);
        min.min(compactCenter);
        max.max(compactCenter);
      }
    }
    compactCenter.set(min).add(max).mul(.5f);
    extendedLayers = frames == 1 ? compactLayers : layers(frames - 1);
    litLayers = Arrays.stream(extendedLayers)
        .map(layer -> new Layer(layer.joint, Arrays.stream(layer.batches)
            .filter(batch -> lit(batch.material)).toArray(Batch[]::new)))
        .filter(layer -> layer.batches.length > 0).toArray(Layer[]::new);
  }

  private static int count(DataInputStream in, int limit) throws IOException {
    int n = in.readInt(); if (n < 1 || n > limit) throw new IOException("Invalid mechanism count: " + n); return n;
  }
  private static float[] floats(DataInputStream in, int n) throws IOException {
    var values = new float[n];
    readFloats(in, values, 0, n);
    return values;
  }

  private static void readFloats(DataInputStream in, float[] values, int start, int length) throws IOException {
    for (int i = start; i < start + length; i++) {
      values[i] = in.readFloat();
      if (!Float.isFinite(values[i])) throw new IOException("Non-finite mechanism value");
    }
  }

  private record Batch(int material, float[] vertices) {}
  private record Layer(String joint, Batch[] batches) {}
  interface JointPose { boolean apply(String joint, PoseStack pose); }
  private static final class Part {
    final String joint;
    final int[] times;
    final float[] keys;
    final Batch[] batches;
    final Quaternionf from = new Quaternionf(), to = new Quaternionf();
    Part(String joint, int[] times, float[] keys, Batch[] batches) {
      this.joint = joint; this.times = times; this.keys = keys; this.batches = batches;
    }
    Matrix4f sample(float frame, Matrix4f out) {
      int low = 0, high = times.length - 1;
      while (high - low > 1) {
        int mid = (low + high) >>> 1;
        if (times[mid] <= frame) low = mid;
        else high = mid;
      }
      float t = low == high ? 0 : net.minecraft.util.Mth.clamp(
          (frame - times[low]) / (times[high] - times[low]), 0, 1);
      int a = low * 10, b = high * 10;
      from.set(keys[a+4], keys[a+5], keys[a+6], keys[a+3]);
      to.set(keys[b+4], keys[b+5], keys[b+6], keys[b+3]);
      from.slerp(to, t);
      return out.translationRotateScale(mix(keys[a], keys[b], t), mix(keys[a+1], keys[b+1], t),
          mix(keys[a+2], keys[b+2], t), from.x, from.y, from.z, from.w,
          mix(keys[a+7], keys[b+7], t), mix(keys[a+8], keys[b+8], t), mix(keys[a+9], keys[b+9], t));
    }
    private static float mix(float a, float b, float t) { return a + (b - a) * t; }
  }

  /** Inventory, dropped and held items all share the first pose of the placed mechanism. */
  void centerCompact(PoseStack pose) {
    pose.translate(-compactCenter.x, -compactCenter.y, -compactCenter.z);
  }

  private Layer[] layers(float frame) {
    var result = new ArrayList<Layer>();
    for (var joint : Arrays.stream(parts).map(p -> p.joint).distinct().toList()) {
      // The sealed housing hides the nested pistons until deployment begins.
      if (frame == 0 && joint.equals("nested")) continue;
      result.add(new Layer(joint, bake(frame, joint)));
    }
    return result.toArray(Layer[]::new);
  }

  private Batch[] bake(float frame, String joint) {
    int groups = materials.length;
    int[] sizes = new int[groups];
    for (var part : parts) if (part.joint.equals(joint))
      for (var batch : part.batches) sizes[batch.material] += batch.vertices.length;
    var data = new float[groups][]; int[] offsets = new int[groups];
    for (int i = 0; i < data.length; i++) data[i] = new float[sizes[i]];
    var position = new Vector3f(); var normal = new Vector3f(); var normalMatrix = new Matrix3f();
    for (var part : parts) {
      if (!part.joint.equals(joint)) continue;
      part.sample(frame, transform); transform.normal(normalMatrix);
      for (var batch : part.batches) {
        var source = batch.vertices; var target = data[batch.material]; int offset = offsets[batch.material];
        for (int i = 0; i < source.length; i += 8) {
          transform.transformPosition(source[i], source[i+1], source[i+2], position);
          normal.set(source[i+5], source[i+6], source[i+7]).mul(normalMatrix).normalize();
          target[offset++] = position.x; target[offset++] = position.y; target[offset++] = position.z;
          target[offset++] = source[i+3]; target[offset++] = source[i+4];
          target[offset++] = normal.x; target[offset++] = normal.y; target[offset++] = normal.z;
        }
        offsets[batch.material] = offset;
      }
    }
    var batches = new ArrayList<Batch>();
    for (int i = 0; i < data.length; i++) if (data[i].length != 0) batches.add(new Batch(i, data[i]));
    return batches.toArray(Batch[]::new);
  }

  /** With {@code litOnly}, a settled mechanism draws only its lit materials; its chunk mesh has the rest. */
  void render(float ageTicks, double worldTicks, boolean powered, int color,
      PoseStack pose, MultiBufferSource buffers, int light, int overlay, JointPose joints, boolean litOnly, int finish) {
    float frame = net.minecraft.util.Mth.clamp(ageTicks * fps / 20f, 0, frames - 1);
    if (frame == 0 || frame == frames - 1) {
      var layers = litOnly ? litLayers : frame == 0 ? compactLayers : extendedLayers;
      for (var layer : layers) {
        if (joints != null) pose.pushPose();
        if (joints == null || joints.apply(layer.joint, pose)) for (var batch : layer.batches)
          draw(batch, pose, buffers, worldTicks, powered, color, light, overlay, finish);
        if (joints != null) pose.popPose();
      }
      return;
    }
    for (var draw : deployment) {
      pose.pushPose();
      if (joints == null || joints.apply(draw.part.joint, pose)) {
        pose.mulPoseMatrix(draw.part.sample(frame, transform));
        pose.last().normal().mul(transform.normal(normalMatrix));
        draw(draw.batch, pose, buffers, worldTicks, powered, color, light, overlay, finish);
      }
      pose.popPose();
    }
  }

  /** Lit materials change with power and colour, so the block-entity renderer always draws them. */
  boolean lit(int material) { return materials[material].ticks > 0; }
  int materials() { return materials.length; }
  /** Block-atlas sprite name for a material's texture. */
  ResourceLocation sprite(int material, int finish) {
    var path = skin(materials[material].texture,finish).getPath();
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

  interface QuadSink { void accept(int material, float[] quad); }

  /**
   * The final pose without lit materials, for the chunk mesh. Each joint's layer is moved by the
   * matrix {@code joints} gives it (none for a fixed joint), then by {@code base}. A quad is 32
   * floats: four vertices of position, texture coordinate and normal.
   */
  void rest(java.util.function.Function<String, Matrix4f> joints, Matrix4f base, QuadSink sink) {
    var position = new Vector3f(); var normal = new Vector3f();
    // The sink consumes each quad synchronously.
    var out = new float[32];
    for (var layer : extendedLayers) {
      var joint = joints == null ? null : joints.apply(layer.joint);
      var matrix = joint == null ? new Matrix4f(base) : new Matrix4f(base).mul(joint);
      var normals = matrix.normal(new Matrix3f());
      for (var batch : layer.batches) {
        if (lit(batch.material)) continue;
        var v = batch.vertices;
        for (int q = 0; q < v.length; q += 32) {
          for (int s = q, d = 0; d < 32; s += 8, d += 8) {
            matrix.transformPosition(v[s], v[s+1], v[s+2], position);
            normal.set(v[s+5], v[s+6], v[s+7]).mul(normals).normalize();
            out[d] = position.x; out[d+1] = position.y; out[d+2] = position.z;
            out[d+3] = v[s+3]; out[d+4] = v[s+4];
            out[d+5] = normal.x; out[d+6] = normal.y; out[d+7] = normal.z;
          }
          sink.accept(batch.material, out);
        }
      }
    }
  }

  // An extended post can own a visible field while all its metal is outside
  // the view. Transform the eye once, then reject flat back faces before upload.
  private final Matrix4f postView = new Matrix4f();
  private final Matrix4f postClip = new Matrix4f();
  private final Vector3f postEye = new Vector3f();

  void renderPost(double time, boolean powered, int color, PoseStack pose, MultiBufferSource buffers,
      int light, int overlay, int finish) {
    postView.set(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix()).mul(pose.last().pose());
    postClip.set(com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix()).mul(postView);
    if (!postClip.testAab(-.7f, -.7f, -.2f, .7f, .7f, 5.3f)) return;
    postView.invertAffine().getTranslation(postEye);
    for (var layer : extendedLayers) for (var batch : layer.batches)
      draw(batch, pose, buffers, time, powered, color, light, overlay, finish, lit(batch.material) ? null : postEye);
  }

  private record Material(ResourceLocation texture, ResourceLocation off, int ticks, float[] color) {}
  private void draw(Batch batch, PoseStack pose, MultiBufferSource buffers,
      double time, boolean powered, int color, int light, int overlay, int finish) {
    draw(batch, pose, buffers, time, powered, color, light, overlay, finish, null);
  }

  private void draw(Batch batch, PoseStack pose, MultiBufferSource buffers,
      double time, boolean powered, int color, int light, int overlay, int finish, Vector3f eye) {
    var mat = materials[batch.material]; boolean active = powered && mat.ticks > 0;
    var texture = mat.ticks > 0 && !active ? mat.off : skin(mat.texture,finish);
    var consumer = buffers.getBuffer(RenderType.entityCutout(texture));
    int r = Math.round(mat.color[0] * (active ? (color >> 16 & 255) : 255));
    int g = Math.round(mat.color[1] * (active ? (color >> 8 & 255) : 255));
    int b = Math.round(mat.color[2] * (active ? (color & 255) : 255));
    int a = Math.round(mat.color[3] * 255);
    int lighting = active ? LightTexture.FULL_BRIGHT : light;
    int imageFrame = active ? Math.floorMod((long)Math.floor(time / mat.ticks), 16) : 0;
    var v = batch.vertices; var p = pose.last();
    for (int first = 0; first < v.length; first += 32) {
      if (eye != null && (eye.x - v[first]) * v[first+5] + (eye.y - v[first+1]) * v[first+6]
          + (eye.z - v[first+2]) * v[first+7] < -.0001f) continue;
      for (int i = first; i < first + 32; i += 8) {
        float u = net.minecraft.util.Mth.clamp(v[i+3], .5f/64, 1-.5f/64), y = net.minecraft.util.Mth.clamp(v[i+4], .5f/64, 1-.5f/64);
        if (active) y = (imageFrame + y) / 16;
        if (i % 32 == 0) faceNormal.set(v[i+5], v[i+6], v[i+7]).mul(p.normal()).normalize();
        consumer.vertex(p.pose(), v[i], v[i+1], v[i+2]).color(r, g, b, a)
            .uv(u, y).overlayCoords(overlay).uv2(lighting).normal(faceNormal.x, faceNormal.y, faceNormal.z).endVertex();
      }
    }
  }
}
