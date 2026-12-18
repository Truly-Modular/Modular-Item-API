package smartin.miapi.fabric;

import com.google.gson.JsonObject;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import smartin.miapi.Miapi;
import smartin.miapi.config.MiapiConfig;
import smartin.miapi.datapack.ReloadEvents;
import smartin.miapi.events.MiapiEvents;
import smartin.miapi.modules.conditions.ConditionManager;

import java.io.BufferedReader;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import java.util.stream.Collectors;


public class MiapiReloadListener implements PreparableReloadListener {
    Supplier<RegistryAccess> registryAccess;
    static long timeStart;
    public static Map<ResourceLocation, String> reloadData = new HashMap<>();

    public MiapiReloadListener(Supplier<RegistryAccess> registryAccess) {
        this.registryAccess = registryAccess;
    }

    public CompletableFuture load(ResourceManager manager, ProfilerFiller profiler, Executor executor) {
        Map<ResourceLocation, String> data = new LinkedHashMap<>();

        ReloadEvents.SYNCED_PATHS.forEach((modID, dataPaths) -> {
            dataPaths.forEach(dataPath -> {
                Map<ResourceLocation, List<Resource>> map = manager.listResourceStacks(dataPath, (fileName) -> true);
                map.forEach((identifier, resources) -> {
                    resources.forEach(resource -> {
                        try {
                            BufferedReader reader = resource.openAsReader();
                            String dataString = reader.lines().collect(Collectors.joining());
                            data.put(identifier, dataString);
                        } catch (Exception e) {
                            Miapi.LOGGER.warn("Error Loading Resource" + identifier + " " + resources);
                        }
                    });
                });
            });
        });
        return CompletableFuture.completedFuture(data);
    }

    public void apply(Object data, ResourceManager manager, ProfilerFiller profiler) {
        //executor.execute(() -> {
        Miapi.registryAccess = registryAccess.get();
        Map<ResourceLocation, String> dataMap = new HashMap<>((Map) data);
        Map<ResourceLocation, String> filteredMap = new HashMap<>();
        dataMap.forEach((key, value) -> {
            if (!key.getPath().endsWith(".json")) {
                filteredMap.put(key, value);
                return;
            }
            try {
                JsonObject element = Miapi.gson.fromJson(value, JsonObject.class);
                if (!element.has("load_condition")) {
                    filteredMap.put(key, value);
                    return;
                }
                boolean allowed = ConditionManager.get(element.get("load_condition")).isAllowed(new ConditionManager.ConditionContext() {
                    @Override
                    public ConditionManager.ConditionContext copy() {
                        return this;
                    }
                });
                if (allowed) {
                    element.remove("load_condition");
                    filteredMap.put(key, Miapi.gson.toJson(element));
                    if (MiapiConfig.getServerConfig().other.verboseLogging) {
                        Miapi.LOGGER.info("load condition true" + key);
                    }
                } else {
                    if (MiapiConfig.getServerConfig().other.verboseLogging) {
                        Miapi.LOGGER.info("load condition false" + key);
                    }
                }
            } catch (Exception e) {
                filteredMap.put(key, value);
            }
        });
        reloadData = filteredMap;
    }

    public static void actualReload(RegistryAccess access) {
        ReloadEvents.reloadCounter++;
        timeStart = System.nanoTime();
        MiapiEvents.ReloadEventData data = new MiapiEvents.ReloadEventData();
        data.data = new LinkedHashMap<>();
        data.data.putAll(reloadData);
        ReloadEvents.RAW_DATA_PACKS.clear();
        ReloadEvents.RAW_DATA_PACKS.putAll(reloadData);
        MiapiEvents.ADJUST_RAW_DATA.invoker().onReload(data);
        ReloadEvents.START.fireEvent(false, access);
        ReloadEvents.DataPackLoader.trigger(data.data);
        ReloadEvents.MAIN.fireEvent(false, access);
        ReloadEvents.END.fireEvent(false, access);
        Miapi.LOGGER.info("Server load took " + (double) (System.nanoTime() - timeStart) / 1000 / 1000 + " ms");
        ReloadEvents.reloadCounter--;
        ReloadEvents.POST.fireEvent(false, access);
        if (Miapi.server != null) {
            Miapi.server.getPlayerList().getPlayers().forEach(ReloadEvents::triggerReloadOnClient);
        }
    }

    @Override
    public CompletableFuture<Void> reload(PreparableReloadListener.PreparationBarrier preparationBarrier, ResourceManager resourceManager, ProfilerFiller preparationsProfiler, ProfilerFiller reloadProfiler, Executor backgroundExecutor, Executor gameExecutor) {
        /*backgroundExecutor.execute(() -> {
            Miapi.LOGGER.warn("background executer " + Thread.currentThread());
            gameExecutor.execute(() -> {
                Miapi.LOGGER.warn("main thread executer background" + Thread.currentThread());
            });
        });
        gameExecutor.execute(() -> {
            Miapi.LOGGER.warn("main thread executer " + Thread.currentThread());
        });
        return CompletableFuture.runAsync(() -> {
            Miapi.LOGGER.warn("completable future" + Thread.currentThread());
            gameExecutor.execute(() -> {
                Miapi.LOGGER.warn("main thread executer completable" + Thread.currentThread());
            });
        });

         */
        return load(resourceManager, preparationsProfiler, backgroundExecutor)
                .thenCompose(preparationBarrier::wait)
                .thenAcceptAsync(values -> {
                    apply(values, resourceManager, reloadProfiler);
                }, gameExecutor);
        /*
                .thenAcceptAsync(a -> {
                    apply(a, resourceManager, reloadProfiler), gameExecutor);
                });

         */
    }
}