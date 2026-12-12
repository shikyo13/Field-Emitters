package com.zerotheabsolute.fieldemitters.client;

import com.zerotheabsolute.fieldemitters.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = FieldEmitters.ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class FieldClient {
  @SubscribeEvent
  public static void reload(net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent event) {
    event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) manager -> {
      MechanicalModel.clear(); RailHardwareRenderer.clear(); HardwareQuads.clear();
    });
  }

  @SubscribeEvent
  public static void items(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event) {
    event.registerItem(new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions() {
      private MechanicalItemRenderer renderer;
      @Override public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
        if (renderer == null) renderer = new MechanicalItemRenderer();
        return renderer;
      }
    }, FieldEmitters.RAIL_ITEM.get(), FieldEmitters.CORNER_RAIL_ITEM.get(), FieldEmitters.EMITTER_ITEM.get(), FieldEmitters.TOWER_ITEM.get());
  }

  @SubscribeEvent
  public static void setup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) {
    // Core's JEI and EMI plugins serve these screens' drop targets.
    com.zeromods.core.client.browser.RecipeBrowsers.register(ControlScreen.class);
    com.zeromods.core.client.browser.RecipeBrowsers.register(TypeListScreen.class);
    event.enqueueWork(() -> FizzleNotice.receive = FizzleDeaths::receive);
    event.enqueueWork(
        () ->
            PlayerLookup.receive =
                result -> {
                  PlayerListScreen.receive(result);
                  ManagementScreen.lookup(result);
                });
    event.enqueueWork(() -> ManagementPackets.receive = ManagementScreen::receive);
    event.enqueueWork(() -> AccessPackets.receive = AccessScreen::receive);
    event.enqueueWork(() -> FieldControls.remoteData = RemoteScreen::receive);
    event.enqueueWork(() -> {
      EmitterEntity.clientUpdated = RailHardwareRenderer::updated;
      MechanicalModel.registerFinishes();
    });
    event.enqueueWork(
        () ->
            FieldControls.open =
                e -> {
                  var mc = net.minecraft.client.Minecraft.getInstance();
                  if (mc.player == null) return;
                  if (FieldControls.editable(e, mc.player)) mc.setScreen(new ControlScreen(e));
                  else
                    mc.player.displayClientMessage(
                        net.minecraft.network.chat.Component.literal(
                            UiText.text(
                                "screen.fieldemitters.fieldclient.this_field_is_private_ask_its_owner_for")),
                        true);
                });
  }

  @SubscribeEvent
  public static void keys(net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent event) {
    event.register(TunerKeys.OPEN);
  }

  @SubscribeEvent
  public static void shaders(net.neoforged.neoforge.client.event.RegisterShadersEvent event)
      throws java.io.IOException {
    event.registerShader(
        new net.minecraft.client.renderer.ShaderInstance(
            event.getResourceProvider(),
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                "fieldemitters", "membrane"),
            com.mojang.blaze3d.vertex.DefaultVertexFormat.NEW_ENTITY),
        FieldMaterial::register);
  }

  @SubscribeEvent
  public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
    e.registerBlockEntityRenderer(FieldEmitters.EMITTER_BE.get(), FieldRenderer::new);
  }

  @SubscribeEvent
  public static void models(net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult event) {
    var models = event.getModels();
    for (var block : java.util.List.of(FieldEmitters.EMITTER.get(), FieldEmitters.TOWER.get(),
        FieldEmitters.RAIL.get(), FieldEmitters.CORNER_RAIL.get()))
      for (var state : block.getStateDefinition().getPossibleStates())
        models.computeIfPresent(net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(state),
            (location, model) -> new HardwareBakedModel(model));
  }

  @SubscribeEvent
  public static void blockColors(
      net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block event) {
    event.register(
        (state, level, pos, index) -> {
          // Higher indices carry the colours of the mechanical materials in the chunk mesh.
          if (index > 0) return HardwareQuads.tint(state, index - 1);
          if (level == null || pos == null) return -1;
          var base = EmitterBlock.base(pos, state);
          if (level.getBlockEntity(base) instanceof EmitterEntity emitter)
            return 0xFF000000 | emitter.color;
          return 0xFF52E5FF;
        },
        FieldEmitters.TOWER.get(),
        FieldEmitters.EMITTER.get(),
        FieldEmitters.RAIL.get(), FieldEmitters.CORNER_RAIL.get());
  }

  @SubscribeEvent
  public static void itemColors(
      net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item event) {
    event.register(
        (stack, index) -> {
          if (index != 0) return -1;
          var data = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
          var tag = data == null ? new net.minecraft.nbt.CompoundTag() : data.copyTag();
          return 0xFF000000 | (tag.contains("FieldColor") ? tag.getInt("FieldColor") : 0x52E5FF);
        },
        FieldEmitters.TOWER_ITEM.get(),
        FieldEmitters.TUNER.get(),
        FieldEmitters.EMITTER_ITEM.get(),
        FieldEmitters.RAIL_ITEM.get(), FieldEmitters.CORNER_RAIL_ITEM.get());
  }
}
