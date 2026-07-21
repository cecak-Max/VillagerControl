package cn.minekuai.villagercontrol;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Locale;
import org.bukkit.entity.Entity;
import org.bukkit.metadata.MetadataValue;
import org.bukkit.plugin.Plugin;

final class CitizensHook {
    private final VillagerControlPlugin plugin;
    private Object registry;
    private Method isNpcMethod;
    private boolean reflectionFailureLogged;

    CitizensHook(VillagerControlPlugin plugin) {
        this.plugin = plugin;
        refresh();
    }

    void refresh() {
        registry = null;
        isNpcMethod = null;

        Plugin citizens = plugin.getServer().getPluginManager().getPlugin("Citizens");
        if (citizens == null || !citizens.isEnabled()) {
            return;
        }

        try {
            Class<?> citizensApi = Class.forName("net.citizensnpcs.api.CitizensAPI");
            Method hasImplementation = citizensApi.getMethod("hasImplementation");
            if (!Boolean.TRUE.equals(hasImplementation.invoke(null))) {
                return;
            }
            registry = citizensApi.getMethod("getNPCRegistry").invoke(null);
            Class<?> registryApi = Class.forName("net.citizensnpcs.api.npc.NPCRegistry");
            isNpcMethod = registryApi.getMethod("isNPC", Entity.class);
            reflectionFailureLogged = false;
            plugin.getLogger().info("Citizens hook enabled; Citizens NPCs are exempt.");
        } catch (ReflectiveOperationException | LinkageError exception) {
            logReflectionFailure(exception);
        }
    }

    boolean isNpc(Entity entity) {
        if (registry != null && isNpcMethod != null) {
            try {
                if (Boolean.TRUE.equals(isNpcMethod.invoke(registry, entity))) {
                    return true;
                }
            } catch (IllegalAccessException | InvocationTargetException exception) {
                logReflectionFailure(exception);
                registry = null;
                isNpcMethod = null;
            }
        }

        for (MetadataValue value : entity.getMetadata("NPC")) {
            Plugin owner = value.getOwningPlugin();
            if (owner != null && owner.getName().equalsIgnoreCase("Citizens")) {
                return true;
            }
        }
        if (entity.hasMetadata("NPC") || entity.hasMetadata("CITIZENS_NPC")) {
            return true;
        }
        return entity.getScoreboardTags().stream()
                .map(tag -> tag.toUpperCase(Locale.ROOT))
                .anyMatch(tag -> tag.equals("NPC") || tag.equals("CITIZENS_NPC"));
    }

    private void logReflectionFailure(Throwable throwable) {
        if (reflectionFailureLogged) {
            return;
        }
        reflectionFailureLogged = true;
        plugin.getLogger().warning(
                "Citizens API hook failed; falling back to Citizens metadata: "
                        + throwable.getClass().getSimpleName()
                        + ": "
                        + throwable.getMessage()
        );
    }
}
