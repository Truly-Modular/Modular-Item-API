package smartin.miapi.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.redpxnda.nucleus.codec.behavior.CodecBehavior;
import com.redpxnda.nucleus.config.ConfigManager;
import com.redpxnda.nucleus.event.RenderEvents;
import com.redpxnda.nucleus.facet.network.clientbound.FacetSyncPacket;
import com.redpxnda.nucleus.pose.client.HumanoidPoseAnimation;
import com.redpxnda.nucleus.registry.effect.RenderingMobEffect;
import dev.architectury.event.EventResult;
import dev.architectury.event.events.client.ClientLifecycleEvent;
import dev.architectury.event.events.client.ClientPlayerEvent;
import dev.architectury.event.events.client.ClientReloadShadersEvent;
import dev.architectury.impl.NetworkAggregator;
import dev.architectury.networking.NetworkManager;
import dev.architectury.platform.Platform;
import dev.architectury.registry.ReloadListenerRegistry;
import dev.architectury.registry.client.level.entity.EntityRendererRegistry;
import dev.architectury.registry.client.rendering.BlockEntityRendererRegistry;
import dev.architectury.registry.menu.MenuRegistry;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceType;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.Item;
import smartin.miapi.Miapi;
import smartin.miapi.blocks.ModularWorkBenchRenderer;
import smartin.miapi.blueprint.BlueprintManager;
import smartin.miapi.client.atlas.BufferSpriteAdder;
import smartin.miapi.client.atlas.MaterialAtlasManager;
import smartin.miapi.client.atlas.MaterialSpriteManager;
import smartin.miapi.client.gui.crafting.CraftingScreen;
import smartin.miapi.client.gui.crafting.crafter.replace.CraftOption;
import smartin.miapi.client.gui.crafting.crafter.replace.ReplaceView;
import smartin.miapi.client.gui.crafting.statdisplay.StatListWidget;
import smartin.miapi.client.model.ModularModelPredicateProvider;
import smartin.miapi.client.model.module.dynamic.DynamicModel;
import smartin.miapi.client.renderer.SpriteLoader;
import smartin.miapi.compat.elytratrim.ElytraTrimsCompat;
import smartin.miapi.config.MiapiConfig;
import smartin.miapi.datapack.ReloadEvents;
import smartin.miapi.editor.EditorCommands;
import smartin.miapi.editor.live.LiveDataPackManager;
import smartin.miapi.effects.CryoStatusEffect;
import smartin.miapi.entity.ItemProjectileRenderer;
import smartin.miapi.events.ClientEvents;
import smartin.miapi.events.MiapiEvents;
import smartin.miapi.material.MaterialCommand;
import smartin.miapi.material.MaterialIcons;
import smartin.miapi.material.MaterialProperty;
import smartin.miapi.material.base.Material;
import smartin.miapi.material.palette.MaterialRenderControllers;
import smartin.miapi.mixin.client.SpriteSourcesAccessor;
import smartin.miapi.modules.MiapiPermissions;
import smartin.miapi.modules.abilities.key.ClientKeybinding;
import smartin.miapi.modules.abilities.key.handler.KeybindHandlerTypes;
import smartin.miapi.modules.abilities.key.handler.OpenBackPackHandler;
import smartin.miapi.modules.abilities.key.handler.UseItemAbilityHandler;
import smartin.miapi.modules.cache.CacheCommands;
import smartin.miapi.modules.properties.inventory.screen.InventoryScreen;
import smartin.miapi.modules.properties.inventory.screen.preview.InventoryPreviewRenderer;
import smartin.miapi.modules.properties.render.colorproviders.ColorProvider;
import smartin.miapi.modules.properties.slot.AllowedSlots;
import smartin.miapi.network.Networking;
import smartin.miapi.registries.MiapiRegistry;
import smartin.miapi.registries.RegistryInventory;
import smartin.miapi.stat.standardui.StandardUIImpl;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;

import static smartin.miapi.blueprint.BlueprintComponent.BLUEPRINT_COMPONENT;

public class MiapiClient {
    public static MaterialAtlasManager materialAtlasManager;
    public static boolean shaderModLoaded =
            Platform.isModLoaded("iris") ||
            Platform.isModLoaded("optifine") ||
            Platform.isModLoaded("optifabric") ||
            Platform.isModLoaded("oculus");
    public static boolean VEIL_LOADED = Platform.isModLoaded("veil");
    public static boolean VULKAN_MOD_LOADED = Platform.isModLoaded("vulkanmod");
    public static boolean SODIUM_LOADED = isSodiumLoaded();
    public static boolean EMI_LOADED = Platform.isModLoaded("emi");
    public static boolean JER_LOADED = Platform.isModLoaded("jeresources");
    public static final MiapiRegistry<KeyMapping> KEY_BINDINGS = MiapiRegistry.getInstance(KeyMapping.class);
    public static boolean CUSTOM_SHADER_LOADED = true;
    public static volatile AtomicInteger tick = new AtomicInteger(0);
    public static boolean isClientLoaded = false;
    public static final KeyMapping HOVER_DETAIL_BINDING = KEY_BINDINGS.register("miapi:hover_detail", new KeyMapping("miapi.gui.item_detail", InputConstants.KEY_I, "miapi.keybinds"));
    public static final KeyMapping HOVER_COMPARE_BINDING = KEY_BINDINGS.register("miapi:hover_compare", new KeyMapping("miapi.gui.item_compare", InputConstants.KEY_C, "miapi.keybinds"));
    public static SpriteSourceType TYPE = SpriteSourcesAccessor.callMiapiRegister("miapi_runtime", BufferSpriteAdder.CODEC);

    public static double currentTickFull() {
        double current = tick.get();
        current += Minecraft.getInstance().getTimer().getGameTimeDeltaTicks();
        return current;
    }

    private MiapiClient() {
    }

    public static void init() {
        ClientEvents.CLIENT_TICK.register((instance -> {
            if (instance.level != null) {
                tick.set((int) instance.level.getGameTime());
            } else {
                tick.addAndGet(1);
            }
            ClientKeybinding.clientTick(instance);
            MaterialSpriteManager.tick();
        }));
        ClientEvents.CLIENT_RENDER_TICK.register(client -> DynamicModel.worldGravity());
        var config = ConfigManager.getConfigObject(Miapi.id("server"));
        if (config.getInstance() == null) {
            config.load();
        }
        if (Platform.getMod("nucleus").getVersion().equals("1.1.4")) {
            RenderEvents.LIVING_ENTITY_RENDER.register((stage, model, entity, entityYaw, partialTick, matrixStack, multiBufferSource, packedLight) -> {
                if (stage != RenderEvents.EntityRenderStage.PRE) return EventResult.pass();
                for (Map.Entry<Holder<MobEffect>, MobEffectInstance> entry : entity.getActiveEffectsMap().entrySet()) {
                    MobEffectInstance instance = entry.getValue();
                    Holder<MobEffect> effect = entry.getKey();
                    if (effect.value() instanceof RenderingMobEffect rendering && (instance.getDuration() > 0 || instance.isInfiniteDuration())) {
                        boolean result = rendering.renderPre(instance, entity, entityYaw, partialTick, matrixStack, multiBufferSource, packedLight);
                        if (result)
                            return EventResult.interruptFalse();
                    }
                }
                return EventResult.pass();
            });
            RenderEvents.LIVING_ENTITY_RENDER.register((stage, model, entity, entityYaw, partialTick, matrixStack, multiBufferSource, packedLight) -> {
                if (stage != RenderEvents.EntityRenderStage.POST) return EventResult.pass();
                entity.getActiveEffectsMap().forEach((effect, instance) -> {
                    if (effect.value() instanceof RenderingMobEffect rendering && (instance.getDuration() > 0 || instance.isInfiniteDuration())) {
                        rendering.renderPost(instance, entity, entityYaw, partialTick, matrixStack, multiBufferSource, packedLight);
                    }
                });
                return EventResult.pass();
            });
        }
        RegistryInventory.MODULAR_ITEMS.addCallback((MiapiClient::registerAnimations));
        //BoomerangClientRendering.setup();
        ClientEvents.CLIENT_RENDER_TICK.register(client -> {
            if (MiapiConfig.getClientConfig().render.animatedMaterials) {
                Minecraft.getInstance().getProfiler().push("miapiMaterialAnimations");
                MaterialSpriteManager.tick();
                Minecraft.getInstance().getProfiler().pop();
            }
        });
        Networking.registerS2CPacket(MaterialCommand.SEND_MATERIAL_CLIENT, (buf -> {
            String materialId = buf.readUtf();
            Minecraft.getInstance().execute(() -> {
                Material material = MaterialProperty.MATERIAL_REGISTRY.get(Miapi.id(materialId));
                if (material != null) {
                    String raw = Miapi.gson.newBuilder()
                            .setPrettyPrinting()
                            .create()
                            .toJson(material.getDebugJson());
                    Component text = Component.literal(raw);
                    ClickEvent event = new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, raw);
                    text = text.toFlatList(Style.EMPTY.withClickEvent(event)).get(0);
                    Minecraft.getInstance().player.sendSystemMessage(text);
                }
            });
        }));
        Networking.registerS2CPacket(CacheCommands.SEND_MATERIAL_CLIENT, (buf -> {
            Minecraft.getInstance().execute(() -> MiapiEvents.CLEAR_CACHE.invoker().onReload());
        }));

        if (Platform.isFabric() || Platform.isForgeLike()) {
            ReloadListenerRegistry.register(PackType.CLIENT_RESOURCES, new PreparableReloadListener() {
                @Override
                public CompletableFuture<Void> reload(
                        PreparationBarrier preparationBarrier,
                        ResourceManager resourceManager,
                        ProfilerFiller preparationsProfiler,
                        ProfilerFiller reloadProfiler,
                        Executor backgroundExecutor,
                        Executor gameExecutor) {

                    return CompletableFuture
                            .supplyAsync(() -> null, backgroundExecutor)
                            .thenCompose(preparationBarrier::wait)
                            .thenRunAsync(MiapiClient::clientReload, gameExecutor);
                }
            }, Miapi.id("client_resource"), List.of(
                    Miapi.id("minecraft:textures"),
                    Miapi.id("continuity:default"),
                    Miapi.id("continuity:glass_pane_culling_fix")));
        } else {
            ClientReloadShadersEvent.EVENT.register((resourceFactory, shadersSink) -> {
                clientReload();
            });
        }

        //GlintShader.registerShaders();
        MaterialRenderControllers.setup();
        MaterialIcons.setup();
        ColorProvider.setup();
        ClientLifecycleEvent.CLIENT_SETUP.register(MiapiClient::clientSetup);
        ClientLifecycleEvent.CLIENT_STARTED.register(MiapiClient::clientStart);
        ClientLifecycleEvent.CLIENT_LEVEL_LOAD.register(MiapiClient::clientLevelLoad);
        ReloadListenerRegistry.register(PackType.CLIENT_RESOURCES, (barrier, manager, prepareProfiler, applyProfiler, prepareExecutor, applyExecutor) -> CompletableFuture.runAsync(() -> {
                    MiapiEvents.CLEAR_CACHE.invoker().onReload();
                    MiapiClient.isClientLoaded = false;
                }, prepareExecutor)
                .thenCompose(barrier::wait)
                .thenRunAsync(() -> {
                    MiapiEvents.CLEAR_CACHE.invoker().onReload();
                    MiapiClient.isClientLoaded = true;
                }, applyExecutor));
        ClientPlayerEvent.CLIENT_PLAYER_JOIN.register(player -> new Thread(() -> MiapiPermissions.getPerms(player)).start());
        ClientPlayerEvent.CLIENT_PLAYER_JOIN.register(player -> {
            MiapiEvents.CLEAR_CACHE.invoker().onReload();
            Miapi.clientRegistryAccess = player.registryAccess();
            if (JER_LOADED && Miapi.server == null) {
                String version = Platform.getMod("jeresources").getVersion();
                if (version.equals("1.4.0.238") || version.equals("1.4.0.246") || version.equals("1.4.0.247")) {
                    player.sendSystemMessage(Component.literal("Just Enough Resources 1.20.1-1.4.0.247 Release is broken on servers. Please Remove it."));
                    ClickEvent event = new ClickEvent(ClickEvent.Action.OPEN_URL, "https://github.com/way2muchnoise/JustEnoughResources/issues/392");
                    Component link = Component.literal("For more information you can read this");
                    player.sendSystemMessage(link.toFlatList(Style.EMPTY.withClickEvent(event).withUnderlined(true)).get(0));
                    player.sendSystemMessage(Component.literal("This message was sent by Truly Modular."));
                }
            }
        });
        ClientReloadShadersEvent.EVENT.register((resourceFactory, asd) -> {
            MiapiEvents.CLEAR_CACHE.invoker().onReload();
        });
        /*
        ReloadListenerRegistry.tick(PackType.CLIENT_RESOURCES, new PreparableReloadListener() {
            @Override
            public @NotNull CompletableFuture<Void> reload(PreparationBarrier preparationBarrier, ResourceManager resourceManager, ProfilerFiller preparationsProfiler, ProfilerFiller reloadProfiler, Executor backgroundExecutor, Executor gameExecutor) {
                return CompletableFuture.runAsync(() -> {
                    resourceManager.listResourceStacks("model/item", a -> a.getNamespace().equals(Miapi.MOD_ID)).forEach((id, model) -> {
                        try {
                            ModelProperty.loadModelsByPath(id.toString());
                        } catch (RuntimeException e) {
                            Miapi.LOGGER.info("could not pre-load");
                        }
                    });

                });
            }
        }, Miapi.id("model_pre_loader"));
        */
        RegistryInventory.MODULAR_ITEMS.addCallback((item ->

        {
            ModularModelPredicateProvider.registerModelOverride(item, Miapi.id("damage"), (stack, world, entity, seed) -> stack.isDamageableItem() && stack.getDamageValue() > 0 ? ((float) stack.getDamageValue() / stack.getMaxDamage()) : 0.0f);
            ModularModelPredicateProvider.registerModelOverride(item, Miapi.id("damaged"), (stack, world, entity, seed) -> stack.isDamaged() ? 1.0F : 0.0F);
            ModularModelPredicateProvider.registerModelOverride(item, Miapi.id("use"), (stack, world, entity, seed) -> entity.isUsingItem() && stack.equals(entity.getUseItem()) ? 1.0F : 0.0F);
            ModularModelPredicateProvider.registerModelOverride(item, Miapi.id("use_ticks"), (stack, world, entity, seed) -> entity.isUsingItem() && stack.equals(entity.getUseItem()) ? entity.getTicksUsingItem() : 0.0f);
        }));
        ReloadEvents.START.subscribe((isClient, registryAccess, worker) ->

        {
            if (isClient) {
                StatListWidget.onReload();
            }
            if (
                    Minecraft.getInstance() != null &&
                    Minecraft.getInstance().player != null &&
                    Minecraft.getInstance().screen instanceof CraftingScreen craftingScreen) {
                Minecraft.getInstance().forceSetScreen(null);

            }
        });
        ReloadEvents.END.subscribe((isClient, registryAccess, worker) ->

        {
            if (isClient) {
                StatListWidget.reloadEnd();
            }
        });

        ReplaceView.optionSuppliers.add(option ->
                option.getScreenHandler().getActiveSlots()
                        .stream()
                                .

                        filter(a -> a.getItem().

                                has(BLUEPRINT_COMPONENT))
                                .

                        map(a -> a.getItem().

                                get(BLUEPRINT_COMPONENT))
                                .

                        filter(b ->

                        {
                            for (String id : AllowedSlots.getAllowedSlots(b.toMerge)) {
                                if (option.getSlot().allowed.contains(id)) {
                                    return true;
                                }
                            }
                            return false;
                        })
                                .

                        map(a -> a.asCraftOption(option.getScreenHandler())).

                        toList());
        ReplaceView.optionSuppliers.add(option ->
        {
            List<CraftOption> options = new ArrayList<>();
            BlueprintManager.RELOADED_BLUEPRINTS.getFlatMap().forEach((id, blueprint) -> {
                boolean isAllowed = false;
                for (String slotID : AllowedSlots.getAllowedSlots(blueprint.toMerge)) {
                    if (option.getSlot().allowed.contains(slotID)) {
                        isAllowed = true;
                    }
                }
                if (isAllowed) {
                    options.add(BlueprintManager.asCraftOption(option.getScreenHandler(), id, blueprint));
                }
            });
            return options;
        });
        if (VULKAN_MOD_LOADED) {
            CUSTOM_SHADER_LOADED = false;
        } else {
            try {
                GlintShader.registerShaders();
            } catch (RuntimeException e) {
                CUSTOM_SHADER_LOADED = false;
                Miapi.LOGGER.error("failed to load custom shaders", e);
            }
        }

        if (Platform.getEnv() == EnvType.CLIENT) {
            EditorCommands.registerClient();
        }
        LiveDataPackManager.setup();
        InventoryPreviewRenderer.setup();
        if (Platform.isModLoaded("elytratrims")) {
            ElytraTrimsCompat.init();
        }
        //Minecraft client = Minecraft.getInstance();
        //materialAtlasManager = new MaterialAtlasManager(client.getTextureManager());
        //ReloadListenerRegistry.tick(PackType.CLIENT_RESOURCES, materialAtlasManager);
        CodecBehavior.registerClass(HumanoidPoseAnimation.PartState.class, NucleusHelper.codec);
        StandardUIImpl.setup();
    }

    private static void clientReload() {
        if (Platform.isForgeLike() && !NetworkAggregator.S2C_RECEIVER.containsKey(FacetSyncPacket.TYPE.id())) {
            NetworkManager.registerReceiver(
                    NetworkManager.Side.S2C,
                    FacetSyncPacket.TYPE,
                    FacetSyncPacket.STREAM_CODEC,
                    (packet, context) -> context.queue(() -> packet.handle(context)));
        }
        MiapiEvents.CLEAR_CACHE.invoker().onReload();
        if (Minecraft.getInstance().level != null) {
            ReloadEvents.reloadCounter++;
            Map<ResourceLocation, String> cacheDatapack = new LinkedHashMap<>(ReloadEvents.DATA_PACKS);
            ReloadEvents.START.fireEvent(true, Minecraft.getInstance().level.registryAccess());
            ReloadEvents.DataPackLoader.trigger(cacheDatapack);
            ReloadEvents.MAIN.fireEvent(true, Minecraft.getInstance().level.registryAccess());
            ReloadEvents.END.fireEvent(true, Minecraft.getInstance().level.registryAccess());
            ReloadEvents.reloadCounter--;
            ReloadEvents.POST.fireEvent(true, Minecraft.getInstance().level.registryAccess());
            MiapiEvents.CLEAR_CACHE.invoker().onReload();
            KeybindHandlerTypes.register(UseItemAbilityHandler.TYPE);
            KeybindHandlerTypes.register(OpenBackPackHandler.TYPE);
        }
    }

    @Environment(EnvType.CLIENT)
    public static void registerAnimations(Item item) {
        ModularModelPredicateProvider.registerModelOverride(item, Miapi.id("damage"), (stack, world, entity, seed) -> {
            return stack.isDamageableItem() && stack.isDamaged() ? 0.0f : (float) stack.getMaxDamage() / (stack.getMaxDamage() - stack.getDamageValue());
        });
        ModularModelPredicateProvider.registerModelOverride(item, Miapi.id("damaged"), (stack, world, entity, seed) -> {
            return stack.isDamaged() ? 0.0f : 1.0f;
        });
    }

    public static boolean isSodiumLikeLoaded() {
        return Platform.isModLoaded("sodium") ||
               Platform.isModLoaded("embeddium") ||
               Platform.isModLoaded("magnesium") ||
               Platform.isModLoaded("rubidium");
    }

    public static boolean isSodiumLoaded() {
        return Platform.isModLoaded("sodium");
    }

    public static boolean isHigherVersion(String version, String compareToVersion) {
        String[] versionParts = version.split("\\.");
        String[] compareToVersionParts = compareToVersion.split("\\.");

        for (int i = 0; i < versionParts.length && i < compareToVersionParts.length; i++) {
            int part1 = Integer.parseInt(versionParts[i]);
            int part2 = Integer.parseInt(compareToVersionParts[i]);

            if (part1 > part2) {
                return true;
            } else if (part1 < part2) {
                return false;
            }
        }

        // If all common parts are equal, the longer version is considered higher
        return versionParts.length > compareToVersionParts.length;
    }

    protected static void clientSetup(Minecraft client) {
        SpriteLoader.setup();
    }

    public static void runOnClientEnsured(Runnable runnable) {
        if (RenderSystem.isOnRenderThreadOrInit()) {
            runnable.run();
        } else {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(runnable);
        }
    }

    protected static void clientStart(Minecraft client) {
        CryoStatusEffect.setupOnClient();
    }

    protected static void clientLevelLoad(ClientLevel clientWorld) {
        SpriteLoader.clientStart();
        MiapiEvents.CLEAR_CACHE.invoker().onReload();
        tick.set(0);
    }

    public static void registerScreenHandler() {
        MenuRegistry.registerScreenFactory(RegistryInventory.craftingScreenHandler, CraftingScreen::new);
    }

    public static void registerBackPackHandler() {
        MenuRegistry.registerScreenFactory(RegistryInventory.backpackScreenHandler, InventoryScreen::new);
    }

    public static void registerEntityRenderer() {
        EntityRendererRegistry.register(RegistryInventory.itemProjectileType, ItemProjectileRenderer::new);
    }

    public static void registerBlockEntityRenderer() {
        BlockEntityRendererRegistry.register(RegistryInventory.modularWorkBenchEntityType, ModularWorkBenchRenderer::new);
    }

}
