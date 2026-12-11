package com.zerotheabsolute.fieldemitters.client;

import com.zerotheabsolute.fieldemitters.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Chunk-mesh quads of settled hardware. A post's mesh is divided among its block sections so each
 * part is lit and culled with the block it stands in. Tint index n + 1 carries material n's colour.
 */
final class HardwareQuads {
  private record Key(String model, Object shape, Object pose, boolean shaders) {}
  private static final net.minecraft.resources.ResourceLocation WHITE =
      new net.minecraft.resources.ResourceLocation(FieldEmitters.ID, "block/mechanism_white");
  private static final Map<Key, List<BakedQuad>> CACHE = new ConcurrentHashMap<>();
  /** Rails keep one entry per orientation and pose in use; posts keep one per section. */
  private static final int LIMIT = 48;
  private HardwareQuads() {}

  static void clear() { CACHE.clear(); }

  static List<BakedQuad> quads(BlockState state, Object settled) {
    var model = HardwareAssembly.model(state.getBlock());
    // Shader packs light by normal and drop block shading, so they get unshaded vertex colours.
    boolean shaders = com.zeromods.core.client.ShaderPackCompat.active();
    if (settled instanceof RailMotion.Pose pose) {
      var key = new Key(model, RailGeometry.ports(state), pose, shaders);
      var quads = CACHE.get(key);
      if (quads != null) return quads;
      if (CACHE.size() > LIMIT) CACHE.clear();
      return CACHE.computeIfAbsent(key, k -> rail(model, state, pose, shaders));
    }
    int section = state.getBlock() instanceof TowerBlock ? state.getValue(TowerBlock.SECTION)
        : state.getValue(EmitterBlock.SECTION);
    return CACHE.computeIfAbsent(new Key(model, section, null, shaders), k -> post(model, section,
        state.getBlock() instanceof TowerBlock ? TowerBlock.HEIGHT : 5, shaders));
  }

  static int tint(BlockState state, int material) {
    var model = MechanicalModel.get(HardwareAssembly.model(state.getBlock()));
    return material < model.materials() ? model.tint(material) : -1;
  }

  private static List<BakedQuad> post(String name, int section, int height, boolean shaders) {
    var model = MechanicalModel.get(name);
    var base = new Matrix4f().translation(.5f, 0, .5f).rotateX((float)Math.toRadians(-90));
    var result = new ArrayList<BakedQuad>();
    model.rest(null, base, (material, v, twoSided) -> {
      float centre = (v[1] + v[9] + v[17] + v[25]) / 4;
      if (net.minecraft.util.Mth.clamp((int)Math.floor(centre), 0, height - 1) != section) return;
      for (int i = 1; i < 32; i += 8) v[i] -= section;
      add(result, model, material, v, twoSided, shaders);
    });
    return List.copyOf(result);
  }

  private static List<BakedQuad> rail(String name, BlockState state, RailMotion.Pose pose, boolean shaders) {
    var model = MechanicalModel.get(name);
    var result = new ArrayList<BakedQuad>();
    model.rest(RailHardwareRenderer.jointMatrices(state, pose), RailHardwareRenderer.mountMatrix(state),
        (material, v, twoSided) -> add(result, model, material, v, twoSided, shaders));
    return List.copyOf(result);
  }

  private static void add(List<BakedQuad> result, MechanicalModel model, int material, float[] v,
      boolean twoSided, boolean shaders) {
    result.add(quad(model, material, v, shaders, false));
    if (twoSided) result.add(quad(model, material, v, shaders, true));
  }

  /** {@code back}: the reverse side of an open surface, lit like its front as the animated mesh is. */
  private static BakedQuad quad(MechanicalModel model, int material, float[] v, boolean shaders, boolean back) {
    var atlas = Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
    boolean plain = model.sprite(material).getPath().equals("misc/white");
    var sprite = atlas.getSprite(plain ? WHITE : model.sprite(material));
    float nx = v[5] + v[13] + v[21] + v[29], ny = v[6] + v[14] + v[22] + v[30], nz = v[7] + v[15] + v[23] + v[31];
    float length = (float)Math.sqrt(nx * nx + ny * ny + nz * nz);
    nx /= length; ny /= length; nz /= length;
    // Chunk meshes cull back faces; keep each quad's winding facing along its normal.
    float ax = v[16] - v[0], ay = v[17] - v[1], az = v[18] - v[2];
    float bx = v[24] - v[8], by = v[25] - v[9], bz = v[26] - v[10];
    boolean flip = (ay * bz - az * by) * nx + (az * bx - ax * bz) * ny + (ax * by - ay * bx) * nz < 0 != back;
    int[] data = new int[32];
    for (int k = 0; k < 4; k++) {
      int s = (flip ? (4 - k) % 4 : k) * 8, d = k * 8;
      data[d] = Float.floatToRawIntBits(v[s]);
      data[d + 1] = Float.floatToRawIntBits(v[s + 1]);
      data[d + 2] = Float.floatToRawIntBits(v[s + 2]);
      // The animated hardware is lit like an entity; the settled mesh keeps the same look.
      int shade = shaders ? 255 : Math.round(255 * entityShade(v[s + 5], v[s + 6], v[s + 7]));
      data[d + 3] = 0xFF000000 | shade << 16 | shade << 8 | shade;
      data[d + 4] = Float.floatToRawIntBits(sprite.getU((plain ? .5f : v[s + 3]) * 16));
      data[d + 5] = Float.floatToRawIntBits(sprite.getV((plain ? .5f : v[s + 4]) * 16));
      data[d + 6] = 0;
      data[d + 7] = normal(v[s + 5]) | normal(v[s + 6]) << 8 | normal(v[s + 7]) << 16;
    }
    // Under a shader pack the pack shades by normal; otherwise the vertex colour carries the shading.
    return new BakedQuad(data, model.tinted(material) ? material + 1 : -1,
        Direction.getNearest(nx, ny, nz), sprite, shaders);
  }

  /** Minecraft's entity lighting: two fixed lights from above, 0.4 ambient and 0.6 diffuse. */
  private static float entityShade(float x, float y, float z) {
    float a = Math.max(0, (.2f * x + y - .7f * z) / LIGHT), b = Math.max(0, (-.2f * x + y + .7f * z) / LIGHT);
    return Math.min(1, .4f + .6f * (a + b));
  }
  private static final float LIGHT = (float)Math.sqrt(.2 * .2 + 1 + .7 * .7);

  private static int normal(float value) { return (byte)Math.round(value * 127) & 255; }
}
