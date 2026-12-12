package com.zerotheabsolute.fieldemitters.client;

import com.zerotheabsolute.fieldemitters.*;

public final class FieldClient implements net.fabricmc.api.ClientModInitializer {
  private static void run(Runnable action) { action.run(); }
  @Override public void onInitializeClient() {
    // Core's JEI and EMI plugins serve these screens' drop targets.
    com.zeromods.core.client.browser.RecipeBrowsers.register(ControlScreen.class);
    com.zeromods.core.client.browser.RecipeBrowsers.register(TypeListScreen.class);
    FieldEffects.register();
    net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.CHUNK_LOAD.register(
        (level, chunk) -> FieldRenderTracking.loaded(chunk));
    net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.CHUNK_UNLOAD.register(
        (level, chunk) -> FieldRenderTracking.unloaded(chunk));
    net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback.EVENT.register(context ->
        context.register(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("fieldemitters", "membrane"), com.mojang.blaze3d.vertex.DefaultVertexFormat.NEW_ENTITY,
            FieldMaterial::register));
    com.zerotheabsolute.fieldemitters.network.NativeNetwork.initClient();
    renderers(); blockColors(); itemColors();
    hardwareModels();
    var mechanicalItems = new MechanicalItemRenderer();
    for (var item : java.util.List.of(FieldEmitters.RAIL_ITEM.get(), FieldEmitters.CORNER_RAIL_ITEM.get(),
        FieldEmitters.EMITTER_ITEM.get(), FieldEmitters.TOWER_ITEM.get()))
      net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry.INSTANCE.register(item, mechanicalItems::renderByItem);
    net.fabricmc.fabric.api.resource.ResourceManagerHelper.get(net.minecraft.server.packs.PackType.CLIENT_RESOURCES)
        .registerReloadListener(new net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener() {
          public net.minecraft.resources.ResourceLocation getFabricId() { return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(FieldEmitters.ID, "mechanisms"); }
          public void onResourceManagerReload(net.minecraft.server.packs.resources.ResourceManager manager) {
            MechanicalModel.clear(); RailHardwareRenderer.clear(); HardwareQuads.clear();
          }
        });

    run(() -> FizzleNotice.receive = FizzleDeaths::receive);
    run(() -> PlayerLookup.receive = result -> { PlayerListScreen.receive(result); ManagementScreen.lookup(result); });
    run(() -> ManagementPackets.receive = ManagementScreen::receive);
    run(() -> AccessPackets.receive = AccessScreen::receive);
    run(() -> FizzleNotice.receive = FizzleDeaths::receive);
    run(
        () ->
            PlayerLookup.receive =
                result -> {
                  PlayerListScreen.receive(result);
                  ManagementScreen.lookup(result);
                });
    run(() -> ManagementPackets.receive = ManagementScreen::receive);
    run(() -> AccessPackets.receive = AccessScreen::receive);
    run(() -> FieldControls.remoteData = RemoteScreen::receive);
    run(() -> {
      EmitterEntity.clientUpdated = RailHardwareRenderer::updated;
      MechanicalModel.registerFinishes();
    });
    run(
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
    net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(TunerKeys.OPEN);
    net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(TunerKeys::tick);
    net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(client -> FizzleDeaths.tick());
  }

  public static void renderers() {
    net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry.register(FieldEmitters.EMITTER_BE.get(), FieldRenderer::new);
  }

  /** Settled hardware is meshed with its chunk; see HardwareChunks. */
  private static void hardwareModels() {
    var blocks = java.util.List.of(FieldEmitters.EMITTER.get(), FieldEmitters.TOWER.get(),
        FieldEmitters.RAIL.get(), FieldEmitters.CORNER_RAIL.get());
    var locations = new java.util.HashSet<Object>();
    for (var block : blocks) {
      net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap.INSTANCE.putBlock(block, net.minecraft.client.renderer.RenderType.solid());
      for (var state : block.getStateDefinition().getPossibleStates())
        locations.add(net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(state));
    }
    net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin.register(plugin ->
        plugin.modifyModelAfterBake().register((model, context) ->
            model != null && locations.contains(context.topLevelId()) ? new HardwareBakedModel(model) : model));
    // Sodium without a Fabric renderer cannot place custom block models; the block entity draws them.
    HardwareChunks.supported = () -> net.fabricmc.fabric.api.renderer.v1.RendererAccess.INSTANCE.hasRenderer();
  }

  public static void blockColors() {
    net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry.BLOCK.register(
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

  public static void itemColors() {
    net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry.ITEM.register(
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
