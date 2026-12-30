package fr.tatoudm.clearlag;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ItemSteerable;
import net.minecraft.world.entity.PlayerRideable;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.InventoryCarrier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.entity.vehicle.VehicleEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

final class EntityCleaner {
    private static final Set<String> STORAGE_MINECARTS = Set.of(
            "CHEST_MINECART", "HOPPER_MINECART", "FURNACE_MINECART", "SPAWNER_MINECART", "COMMAND_BLOCK_MINECART");
    private static final int FIRST_HORSE_INVENTORY_SLOT = 500;
    private static final int HORSE_INVENTORY_SIZE = 15;

    private final ClearLagConfig config;

    EntityCleaner(ClearLagConfig config) {
        this.config = config;
    }

    /** Name used in config.yml: CHEST_MINECART for minecraft:chest_minecart, MODID:NAME for modded entities. */
    static String typeName(EntityType<?> type) {
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
        return (id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id).toUpperCase(Locale.ROOT);
    }

    static boolean isKnownType(String name) {
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            if (typeName(type).equals(name)) return true;
        }
        return false;
    }

    int removeEntities(MinecraftServer server) {
        int removed = 0;
        int failed = 0;
        for (ServerLevel level : server.getAllLevels()) {
            // Copy first: removing an entity changes the collection being read.
            List<Entity> entities = new ArrayList<>();
            level.getAllEntities().forEach(entities::add);
            for (Entity entity : entities) {
                if (entity instanceof Player || entity.isRemoved()) continue;
                try {
                    if (!shouldRemove(entity)) continue;
                    entity.discard();
                    removed++;
                } catch (RuntimeException exception) {
                    if (failed++ == 0) ClearLagMod.LOGGER.warn("Could not clear entity of type {}", typeName(entity.getType()), exception);
                }
            }
        }
        if (failed > 1) ClearLagMod.LOGGER.warn("{} entities could not be cleared.", failed);
        return removed;
    }

    private boolean shouldRemove(Entity entity) {
        String type = typeName(entity.getType());
        VehicleRule vehicleRule = VehicleRule.of(type, entity.isVehicle());
        boolean enabled = vehicleRule == null ? config.isEntityTypeEnabled(type) : config.isVehicleEnabled(vehicleRule);
        return enabled && !isProtected(entity, type, vehicleRule != null);
    }

    private boolean isProtected(Entity entity, String type, boolean hasVehicleRule) {
        if (config.protection("ignore-named") && entity.hasCustomName()) return true;
        // Vehicle rules already have separate settings for occupied vehicles.
        if (!hasVehicleRule && entity.isVehicle()) {
            if (config.protection("ignore-entities-with-passengers")) return true;
            if (config.protection("ignore-vehicles-with-passengers") && isRideable(entity)) return true;
        }
        if (config.protection("ignore-vehicles-with-inventory") && hasItems(entity)) return true;
        if (config.protection("ignore-storage-minecarts") && STORAGE_MINECARTS.contains(type)) return true;
        return age(entity) < config.minimumAgeTicks();
    }

    private static boolean isRideable(Entity entity) {
        return entity instanceof VehicleEntity || entity instanceof PlayerRideable || entity instanceof ItemSteerable;
    }

    private static boolean hasItems(Entity entity) {
        // Loot that has not been generated yet would otherwise look like an empty chest.
        if (entity instanceof ContainerEntity container && container.getContainerLootTable() != null) return true;
        if (entity instanceof Container container) return !container.isEmpty();
        if (entity instanceof InventoryCarrier carrier) return !carrier.getInventory().isEmpty();
        return entity instanceof AbstractHorse horse && horseHasItems(horse);
    }

    private static boolean horseHasItems(AbstractHorse horse) {
        if (horse.isSaddled() || !horse.getItemBySlot(EquipmentSlot.BODY).isEmpty()) return true;
        for (int i = 0; i < HORSE_INVENTORY_SIZE; i++) {
            SlotAccess slot = horse.getSlot(FIRST_HORSE_INVENTORY_SLOT + i);
            if (slot != null && !slot.get().isEmpty()) return true;
        }
        return false;
    }

    // Unlike the tick counter, the age of a dropped item is saved with its chunk, and merged stacks keep the
    // age of the most recent one. It is negative for items with an extended or unlimited lifetime.
    private static int age(Entity entity) {
        return entity instanceof ItemEntity item && item.getAge() >= 0 ? item.getAge() : entity.tickCount;
    }
}
