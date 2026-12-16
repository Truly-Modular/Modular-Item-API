package smartin.miapi.modules;

import net.minecraft.world.entity.player.Player;
import smartin.miapi.config.MiapiConfig;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class MiapiPermissions {
    static Map<UUID, List<String>> playerPerms = new ConcurrentHashMap<>();
    static Set<UUID> loadingPerms = Collections.newSetFromMap(new ConcurrentHashMap<>());

    public static boolean hasPerm(Player player, String perm) {
        if (MiapiConfig.getServerConfig().other.hasDeveloperMode(player)) {
            return true;
        }
        if (perm.equals(player.getUUID().toString())) {
            return true;
        }

        List<String> perms = getPerms(player);
        return perms.contains(perm) || perms.contains("broken");
    }

    public static boolean hasPerm(Player player, List<String> perms) {
        if(true){
            return true;
        }
        for (String perm : perms) {
            if (hasPerm(player, perm)) {
                return true;
            }
        }
        return false;
    }

    public static List<String> getPerms(Player player) {
        UUID uuid = player.getUUID();
        if (playerPerms.containsKey(uuid)) {
            return playerPerms.get(uuid);
        }

        // Temporary permission until fetched
        List<String> defaultPerms = new ArrayList<>(List.of("user"));
        playerPerms.put(uuid, defaultPerms);

        if (!loadingPerms.contains(uuid)) {
            loadingPerms.add(uuid);
            //fetchPermissionsAsync(uuid);
        }

        return defaultPerms;
    }

    private static class PermissionJson {
        public String uuid;
        public List<String> permissions;
    }
}
