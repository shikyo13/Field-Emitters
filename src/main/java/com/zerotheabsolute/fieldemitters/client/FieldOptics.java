package com.zerotheabsolute.fieldemitters.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.platform.TextureUtil;
import com.zerotheabsolute.fieldemitters.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import java.util.Set;

/** One color and depth snapshot shared by visible refractive surfaces. */
final class FieldOptics {
  private static int scene, depth, width, height;

  static void prepare(ShaderInstance shader, Set<EmitterEntity> fields) {
    if (shader == null || !FieldMaterial.supported()) return;
    int q = FieldVisuals.quality();
    if (q != 3 && (q != 4 || !FieldConfig.REFRACTION.get())) return;
    var mc = Minecraft.getInstance();
    boolean visible = false;
    for (var e : fields) {
      if (e.isRemoved() || !e.controls.visible || !e.powered) continue;
      switch (e.controls.pattern) {
        case 4,7,10,11,15 -> {
          if (e.renderBounds().distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()) < 2304)
            visible = true;
        }
      }
      if (visible) break;
    }
    if (!visible) return;
    var target = mc.getMainRenderTarget();
    if (target.width<1 || target.height<1 || !target.useDepth ||
        GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING)!=target.frameBufferId ||
        GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING)!=target.frameBufferId) return;
    int bound = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
    try {
      if (scene==0 || width!=target.width || height!=target.height) {
        clear();
        width=target.width;
        height=target.height;
        scene=allocate(GL11.GL_RGBA8,GL11.GL_RGBA,GL11.GL_UNSIGNED_BYTE,GL11.GL_LINEAR);
        depth=allocate(GL30.GL_DEPTH_COMPONENT32F,GL11.GL_DEPTH_COMPONENT,GL11.GL_FLOAT,GL11.GL_NEAREST);
      }
      snapshot(scene);
      snapshot(depth);
      shader.setSampler("SceneColor",scene);
      shader.setSampler("SceneDepth",depth);
      var enabled=shader.getUniform("UseScene");
      if (enabled!=null) enabled.set(1);
    } finally { RenderSystem.bindTexture(bound); }
  }

  static void reset(ShaderInstance shader) {
    if (shader!=null && shader.getUniform("UseScene")!=null) shader.getUniform("UseScene").set(0);
  }

  private static int allocate(int internal, int format, int type, int filter) {
    int id=TextureUtil.generateTextureId();
    RenderSystem.bindTexture(id);
    int target=GL11.GL_TEXTURE_2D;
    GL11.glTexImage2D(target,0,internal,width,height,0,format,type,0L);
    GL11.glTexParameteri(target,GL11.GL_TEXTURE_MIN_FILTER,filter);
    GL11.glTexParameteri(target,GL11.GL_TEXTURE_MAG_FILTER,filter);
    GL11.glTexParameteri(target,GL11.GL_TEXTURE_WRAP_S,GL12.GL_CLAMP_TO_EDGE);
    GL11.glTexParameteri(target,GL11.GL_TEXTURE_WRAP_T,GL12.GL_CLAMP_TO_EDGE);
    return id;
  }

  private static void snapshot(int id) {
    RenderSystem.bindTexture(id);
    GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D,0,0,0,0,0,width,height);
  }

  static void clear() {
    if (scene!=0) TextureUtil.releaseTextureId(scene);
    if (depth!=0) TextureUtil.releaseTextureId(depth);
    scene=depth=width=height=0;
  }

  private FieldOptics() {}
}
