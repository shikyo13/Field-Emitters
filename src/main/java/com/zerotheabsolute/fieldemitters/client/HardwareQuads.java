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
  private record Key(String model, Object shape, Object pose, boolean shaders, int finish) {}
  private static final net.minecraft.resources.ResourceLocation WHITE =
      new net.minecraft.resources.ResourceLocation(FieldEmitters.ID, "block/mechanism_white");
  private static final Map<Key, List<BakedQuad>> CACHE = new ConcurrentHashMap<>();
  private static final Map<Key, List<List<BakedQuad>>> POSTS = new ConcurrentHashMap<>();
  /** Rails keep one entry per orientation and pose in use. */
  private static final int LIMIT = 48;
  private HardwareQuads() {}

  static void clear() { CACHE.clear(); POSTS.clear(); }

  static List<BakedQuad> quads(BlockState state, Object settled, int finish) {
    var model = HardwareAssembly.model(state.getBlock());
    // Shader packs light by normal and drop block shading, so they get unshaded vertex colours.
    boolean shaders = com.zeromods.core.client.ShaderPackCompat.active();
    if (settled instanceof RailMotion.Pose pose) {
      var key = new Key(model, RailGeometry.ports(state), pose, shaders, finish);
      var quads = CACHE.get(key);
      if (quads != null) return quads;
      if (CACHE.size() >= LIMIT) CACHE.keySet().stream().findAny().ifPresent(CACHE::remove);
      return CACHE.computeIfAbsent(key, k -> rail(model, state, pose, shaders, finish));
    }
    return POSTS.computeIfAbsent(new Key(model, null, null, shaders, finish), k -> post(model,
        state.getBlock() instanceof TowerBlock ? TowerBlock.HEIGHT : 5, shaders, finish)).get(section(state));
  }

  static int section(BlockState state) {
    if (state.getBlock() instanceof RailBlock) return 0;
    return state.getBlock() instanceof TowerBlock ? state.getValue(TowerBlock.SECTION)
        : state.getValue(EmitterBlock.SECTION);
  }

  static int tint(BlockState state, int material) {
    var model = MechanicalModel.get(HardwareAssembly.model(state.getBlock()));
    return material < model.materials() ? model.tint(material) : -1;
  }

  private static List<List<BakedQuad>> post(String name, int height, boolean shaders, int finish) {
    var model = MechanicalModel.get(name);
    var base = new Matrix4f().translation(.5f, 0, .5f).rotateX((float)Math.toRadians(-90));
    var result = new ArrayList<List<BakedQuad>>(height);
    for (int i = 0; i < height; i++) result.add(new ArrayList<>());
    var sprites = sprites(model, finish);
    model.rest(null, base, (material, v) -> {
      float centre = (v[1] + v[9] + v[17] + v[25]) / 4;
      int section = net.minecraft.util.Mth.clamp((int)Math.floor(centre), 0, height - 1);
      for (int i = 1; i < 32; i += 8) v[i] -= section;
      result.get(section).add(quad(model, material, sprites[material], v, shaders));
    });
    return result.stream().map(List::copyOf).toList();
  }

  private static TextureAtlasSprite[] sprites(MechanicalModel model, int finish) {
    var atlas = Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
    var sprites = new TextureAtlasSprite[model.materials()];
    for (int i = 0; i < sprites.length; i++) {
      if (model.lit(i)) continue;
      var id = model.sprite(i, finish);
      sprites[i] = atlas.getSprite(id.getPath().equals("misc/white") ? WHITE : id);
    }
    return sprites;
  }

  private static List<BakedQuad> rail(String name, BlockState state, RailMotion.Pose pose, boolean shaders, int finish) {
    var model = MechanicalModel.get(name);
    var result = new ArrayList<BakedQuad>();
    var sprites = sprites(model, finish);
    model.rest(RailHardwareRenderer.jointMatrices(state, pose), RailHardwareRenderer.mountMatrix(state),
        (material, v) -> result.add(quad(model, material, sprites[material], v, shaders)));
    return List.copyOf(result);
  }

  private static BakedQuad quad(MechanicalModel model, int material, TextureAtlasSprite sprite, float[] v, boolean shaders) {
    float nx = v[5] + v[13] + v[21] + v[29], ny = v[6] + v[14] + v[22] + v[30], nz = v[7] + v[15] + v[23] + v[31];
    float length = (float)Math.sqrt(nx * nx + ny * ny + nz * nz);
    nx /= length; ny /= length; nz /= length;
    int[] data = new int[32];
    for (int k = 0; k < 4; k++) {
      int s = k * 8;
      data[s] = Float.floatToRawIntBits(v[s]);
      data[s + 1] = Float.floatToRawIntBits(v[s + 1]);
      data[s + 2] = Float.floatToRawIntBits(v[s + 2]);
      // The animated hardware is lit like an entity; the settled mesh keeps the same look.
      int shade = shaders ? 255 : Math.round(255 * entityShade(v[s + 5], v[s + 6], v[s + 7]));
      data[s + 3] = 0xFF000000 | shade << 16 | shade << 8 | shade;
      data[s + 4] = Float.floatToRawIntBits(sprite.getU(uv(v[s + 3]) * 16));
      data[s + 5] = Float.floatToRawIntBits(sprite.getV(uv(v[s + 4]) * 16));
      data[s + 6] = 0;
      data[s + 7] = normal(v[s + 5]) | normal(v[s + 6]) << 8 | normal(v[s + 7]) << 16;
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

  private static float uv(float value) {
    return net.minecraft.util.Mth.clamp(value, .5f / 64, 1 - .5f / 64);
  }

  private static int normal(float value) { return (byte)Math.round(value * 127) & 255; }
}
