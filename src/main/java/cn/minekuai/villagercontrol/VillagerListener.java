package cn.minekuai.villagercontrol;

import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import io.papermc.paper.event.player.PlayerTradeEvent;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.entity.VillagerReplenishTradeEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;

final class VillagerListener implements Listener {
    private final VillagerControlPlugin plugin;
    private final VillagerManager manager;

    VillagerListener(VillagerControlPlugin plugin, VillagerManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreed(EntityBreedEvent event) {
        if (manager.isPaused()
                || !(event.getEntity() instanceof Villager child)
                || !manager.isManagedWorld(child.getWorld())
                || !manager.settings().blocks(CreatureSpawnEvent.SpawnReason.BREEDING)
                || manager.isNpc(child)
                || manager.isNpc(event.getMother())
                || manager.isNpc(event.getFather())) {
            return;
        }

        VillagerPolicy.Denial denial = manager.checkIncoming(child);
        if (denial != VillagerPolicy.Denial.NONE) {
            event.setCancelled(true);
            manager.notifyDenied(child.getLocation(), denial, false, child.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        if (manager.isPaused()
                || !(event.getEntity() instanceof Villager villager)
                || !manager.isManagedWorld(villager.getWorld())
                || manager.isNpc(villager)) {
            return;
        }

        if (manager.settings().blocks(event.getSpawnReason())) {
            VillagerPolicy.Denial denial = manager.checkIncoming(villager);
            if (denial != VillagerPolicy.Denial.NONE) {
                event.setCancelled(true);
                manager.notifyDenied(villager.getLocation(), denial, false, villager.getUniqueId());
                return;
            }
        }

        runNextEntityTick(villager, () -> {
            manager.recordVillagerArrival(villager);
            manager.processVillager(villager);
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTransform(EntityTransformEvent event) {
        if (manager.isPaused()
                || event.getTransformReason() != EntityTransformEvent.TransformReason.CURED
                || !manager.settings().blocks(CreatureSpawnEvent.SpawnReason.CURED)
                || manager.isNpc(event.getEntity())) {
            return;
        }

        List<Entity> transformedEntities = event.getTransformedEntities();
        for (Entity transformed : transformedEntities) {
            if (!(transformed instanceof Villager villager)
                    || !manager.isManagedWorld(villager.getWorld())
                    || manager.isNpc(villager)) {
                continue;
            }
            VillagerPolicy.Denial denial = manager.checkIncoming(villager);
            if (denial != VillagerPolicy.Denial.NONE) {
                event.setCancelled(true);
                manager.notifyDenied(villager.getLocation(), denial, false, villager.getUniqueId());
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeleport(EntityTeleportEvent event) {
        handleTeleport(event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPortal(EntityPortalEvent event) {
        handleTeleport(event);
    }

    private void handleTeleport(EntityTeleportEvent event) {
        if (!(event.getEntity() instanceof Villager villager)
                || event.getTo() == null
                || manager.isPaused()
                || manager.isNpc(villager)) {
            return;
        }

        if (!manager.isManagedWorld(event.getTo().getWorld())) {
            return;
        }
        if (!manager.settings().blockTeleportsIntoFullArea()) {
            return;
        }

        VillagerPolicy.Denial denial = manager.checkIncomingAt(villager, event.getTo());
        if (denial != VillagerPolicy.Denial.NONE) {
            Location destination = event.getTo().clone();
            event.setCancelled(true);
            manager.notifyDenied(destination, denial, true, villager.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleportCompleted(EntityTeleportEvent event) {
        schedulePostTeleportProcessing(event);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPortalCompleted(EntityPortalEvent event) {
        schedulePostTeleportProcessing(event);
    }

    private void schedulePostTeleportProcessing(EntityTeleportEvent event) {
        if (event.getEntity() instanceof Villager villager) {
            Location previousLocation = event.getFrom().clone();
            runNextEntityTick(villager, () -> manager.handlePostTeleport(villager, previousLocation));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTrade(PlayerTradeEvent event) {
        AbstractVillager merchant = event.getVillager();
        if (!manager.isPaused()
                && merchant instanceof Villager villager
                && manager.isManagedWorld(villager.getWorld())
                && !manager.isNpc(villager)) {
            runNextEntityTick(villager, () -> manager.recordSuccessfulTrade(villager));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onReplenish(VillagerReplenishTradeEvent event) {
        if (event.getEntity() instanceof Villager villager
                && manager.observeReplenish(villager, !event.isCancelled())) {
            runNextEntityTick(villager, () -> manager.finishSuccessfulRestock(villager));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) {
            if (entity instanceof Villager villager) {
                runNextEntityTick(villager, () -> {
                    manager.recordVillagerArrival(villager);
                    manager.processVillager(villager);
                });
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntitiesUnload(EntitiesUnloadEvent event) {
        for (Entity entity : event.getEntities()) {
            if (entity instanceof Villager villager) {
                manager.handleEntityUnload(villager);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVillagerDeath(EntityDeathEvent event) {
        if (event.getEntity() instanceof Villager villager) {
            manager.handleEntityRemoved(villager);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVillagerTransform(EntityTransformEvent event) {
        if (event.getEntity() instanceof Villager villager) {
            manager.handleEntityRemoved(villager);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntityRemoved(EntityRemoveFromWorldEvent event) {
        if (event.getEntity() instanceof Villager villager) {
            manager.handleEntityRemoved(villager);
        }
    }

    private void runNextEntityTick(Villager villager, Runnable task) {
        villager.getScheduler().execute(plugin, task, null, 1L);
    }
}
