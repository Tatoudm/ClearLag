package fr.tatoudm.clearlag;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Vehicle;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ItemMergeEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.loot.Lootable;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Level;

public final class ClearLagPlugin extends JavaPlugin implements CommandExecutor, TabCompleter, Listener {
    private static final long MAX_INTERVAL_SECONDS = 365L * 24 * 3600;
    private static final long PAUSE_THRESHOLD_MILLIS = 2000;
    private static final NamespacedKey SPAWNED_AT = NamespacedKey.fromString("clearlag:spawned_at");

    private long nextClearAt;
    private long manualClearAt;
    private long lastTickAt;
    private boolean emptyAtLastTick;
    private BukkitTask ticker;
    private BukkitTask manualClear;
    private boolean manualPending;
    private long lastRemaining;

    @Override
    public void onEnable() {
        if (isConfigFileValid()) validateConfig();
        else getLogger().severe("No entity will be removed until config.yml is fixed and reloaded with /clearlagreload.");
        getCommand("clearlag").setExecutor(this);
        getCommand("clearlag").setTabCompleter(this);
        getCommand("clearlagreload").setExecutor(this);
        Bukkit.getPluginManager().registerEvents(this, this);
        scheduleNextClear();
        ticker = Bukkit.getScheduler().runTaskTimer(this, this::tick, 20L, 20L);
    }

    @Override
    public void onDisable() {
        if (ticker != null) ticker.cancel();
        if (manualClear != null) manualClear.cancel();
    }

    private void tick() {
        recordTick();
        if (manualPending) return;
        long remaining = secondsUntil(nextClearAt);
        if (getConfig().getBoolean("warnings.enabled", true)) {
            if (remaining > 0 && warningReached(remaining)) {
                Bukkit.broadcastMessage(prefix() + format(getConfig().getString("warnings.message", "&eClearLag in &c{time}&e.")
                        .replace("{time}", formatDuration(remaining))));
            }
        }
        lastRemaining = remaining;
        if (now() >= nextClearAt) performClear();
    }

    // Monotonic clock, so changing the system time cannot trigger or delay a cleanup.
    private static long now() {
        return System.nanoTime() / 1_000_000L;
    }

    private static long secondsUntil(long time) {
        return Math.max(0, (time - now() + 999) / 1000);
    }

    // Since 1.21.2, an empty server can pause (pause-when-empty-seconds) and stop running tasks.
    // Shift the timer by the paused time, otherwise the cleanup runs without warning when a player joins.
    // Not done on every tick: a very slow empty server looks paused too, and its timer would barely advance.
    private void skipPausedTime() {
        long gap = now() - lastTickAt;
        if (emptyAtLastTick && gap > PAUSE_THRESHOLD_MILLIS) nextClearAt += gap - 1000;
        recordTick();
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerJoin(PlayerJoinEvent event) {
        skipPausedTime();
    }

    private void recordTick() {
        lastTickAt = now();
        emptyAtLastTick = Bukkit.getOnlinePlayers().isEmpty();
    }

    // A lagging server can skip whole seconds, so check every threshold crossed since the last tick.
    private boolean warningReached(long remaining) {
        for (int warning : getConfig().getIntegerList("warnings.seconds-before")) {
            if (warning >= remaining && warning < lastRemaining) return true;
        }
        return false;
    }

    private void performClear() {
        try {
            int removed = removeEntities();
            String message = getConfig().getString("warnings.cleared-message", "&aClearLag complete: &e{count} entities removed.");
            Bukkit.broadcastMessage(prefix() + format(message.replace("{count}", Integer.toString(removed))));
        } finally {
            // Always reset the state, otherwise one error would stop every future cleanup.
            manualPending = false;
            manualClear = null;
            scheduleNextClear();
        }
    }

    private int removeEntities() {
        ConfigurationSection rules = getConfig().getConfigurationSection("entity-types");
        if (rules == null) return 0;
        int removed = 0;
        int failed = 0;
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (entity instanceof Player) continue;
                try {
                    if (!shouldRemove(entity, rules)) continue;
                    entity.remove();
                    removed++;
                } catch (RuntimeException exception) {
                    if (failed++ == 0) getLogger().log(Level.WARNING, "Could not clear entity of type " + entity.getType(), exception);
                }
            }
        }
        if (failed > 1) getLogger().warning(failed + " entities could not be cleared.");
        return removed;
    }

    private boolean shouldRemove(Entity entity, ConfigurationSection rules) {
        String type = entity.getType().name();
        VehicleRule vehicleRule = vehicleRule(entity, type);
        boolean enabled = vehicleRule == null
                ? rules.getBoolean(type + ".enabled", false)
                : getConfig().getBoolean("vehicle-types." + vehicleRule.path() + "." + vehicleRule.state() + ".enabled", false);
        return enabled && !isProtected(entity, vehicleRule != null);
    }

    private boolean isProtected(Entity entity, boolean hasVehicleRule) {
        if (getConfig().getBoolean("protections.ignore-named", true) && entity.getCustomName() != null) return true;
        if (!hasVehicleRule && getConfig().getBoolean("protections.ignore-entities-with-passengers", true) && !entity.getPassengers().isEmpty()) return true;
        if (!hasVehicleRule && getConfig().getBoolean("protections.ignore-vehicles-with-passengers", true)
                && entity instanceof Vehicle && !entity.getPassengers().isEmpty()) return true;
        if (getConfig().getBoolean("protections.ignore-vehicles-with-inventory", true)
                && entity instanceof InventoryHolder holder && (hasPendingLoot(entity) || !holder.getInventory().isEmpty())) return true;
        String type = entity.getType().name();
        if (getConfig().getBoolean("protections.ignore-storage-minecarts", true)
                && Set.of("CHEST_MINECART", "HOPPER_MINECART", "FURNACE_MINECART", "SPAWNER_MINECART", "COMMAND_BLOCK_MINECART").contains(type)) return true;
        long minimumAge = Math.max(0, Math.min(Integer.MAX_VALUE, getConfig().getLong("protections.minimum-age-seconds", 30)));
        long age = entity instanceof Item item ? itemAge(item) : entity.getTicksLived();
        return age < minimumAge * 20L;
    }

    // Older servers reset the ticks lived of items when their chunk is reloaded, so store the spawn time on the item.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemSpawn(ItemSpawnEvent event) {
        Item item = event.getEntity();
        if (!item.getPersistentDataContainer().has(SPAWNED_AT, PersistentDataType.LONG)) setItemAge(item, 0);
    }

    // A merged stack is as young as its newest item.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemMerge(ItemMergeEvent event) {
        setItemAge(event.getTarget(), Math.min(itemAge(event.getTarget()), itemAge(event.getEntity())));
    }

    private void setItemAge(Item item, long age) {
        item.getPersistentDataContainer().set(SPAWNED_AT, PersistentDataType.LONG, gameTime() - age);
    }

    private long itemAge(Item item) {
        Long spawnedAt = item.getPersistentDataContainer().get(SPAWNED_AT, PersistentDataType.LONG);
        long now = gameTime();
        return spawnedAt == null || spawnedAt > now ? item.getTicksLived() : now - spawnedAt;
    }

    // Always read the main world, because custom worlds can have their own clock.
    private static long gameTime() {
        return Bukkit.getWorlds().get(0).getGameTime();
    }

    // Loot is only generated when a container is first opened, until then its inventory looks empty.
    // Mobs also have a loot table, but it describes their death drops.
    private boolean hasPendingLoot(Entity entity) {
        return entity instanceof Lootable lootable && !(entity instanceof Mob) && lootable.getLootTable() != null;
    }

    private VehicleRule vehicleRule(Entity entity, String type) {
        String group = null;
        if (isChestBoat(type)) group = "chest-boats";
        else if (isBoat(type)) group = "boats";
        else if (isMinecart(type)) {
            boolean occupied = !entity.getPassengers().isEmpty();
            if (occupied && !type.equals("MINECART")) return null;
            group = "minecarts." + type;
        }
        if (group == null) return null;
        return new VehicleRule(group, entity.getPassengers().isEmpty() ? "empty" : "occupied");
    }

    private boolean isChestBoat(String type) {
        return type.endsWith("_CHEST_BOAT") || type.endsWith("_CHEST_RAFT");
    }

    private boolean isBoat(String type) {
        return !type.equals("CHEST_BOAT") && !type.equals("BOAT")
                && !isChestBoat(type) && (type.endsWith("_BOAT") || type.endsWith("_RAFT"));
    }

    private boolean isMinecart(String type) {
        return type.equals("MINECART") || type.endsWith("_MINECART");
    }

    private record VehicleRule(String path, String state) {}

    private void scheduleNextClear() {
        long seconds = Math.max(1, Math.min(MAX_INTERVAL_SECONDS, getConfig().getLong("clear-interval-seconds", 600)));
        lastTickAt = now();
        nextClearAt = lastTickAt + seconds * 1000L;
        lastRemaining = seconds;
    }

    private void startManualClear(CommandSender sender, int cooldown) {
        if (manualPending) {
            sender.sendMessage(prefix() + message("already-scheduled", "&eA clear lag is already scheduled."));
            return;
        }
        manualPending = true;
        if (cooldown == 0) {
            performClear();
        } else {
            String started = getConfig().getString("messages.forced-started", "&eA forced ClearLag cleanup will run in &c{time}&e.");
            Bukkit.broadcastMessage(prefix() + format(started.replace("{time}", formatDuration(cooldown))));
            manualClearAt = now() + cooldown * 1000L;
            manualClear = Bukkit.getScheduler().runTaskLater(this, this::performClear, cooldown * 20L);
        }
    }

    private void reload(CommandSender sender) {
        // reloadConfig() silently replaces an unreadable file with an empty config, so check it first.
        if (!isConfigFileValid()) {
            sender.sendMessage(prefix() + message("reload-failed", "&cconfig.yml is invalid, the previous configuration was kept. See the console for details."));
            return;
        }
        reloadConfig();
        int problems = validateConfig();
        if (!manualPending) scheduleNextClear();
        sender.sendMessage(prefix() + message("reloaded", "&aConfiguration reloaded."));
        if (problems > 0) {
            sender.sendMessage(prefix() + message("reload-warnings", "&e{count} configuration problem(s) found. See the console for details.")
                    .replace("{count}", Integer.toString(problems)));
        }
    }

    private boolean isConfigFileValid() {
        saveDefaultConfig();
        try {
            new YamlConfiguration().load(new File(getDataFolder(), "config.yml"));
            return true;
        } catch (IOException | InvalidConfigurationException exception) {
            getLogger().severe("Could not read config.yml: " + exception.getMessage());
            return false;
        }
    }

    private int validateConfig() {
        List<String> problems = new ArrayList<>();
        checkSettingNames(problems);
        checkNumber(problems, "clear-interval-seconds", 1, MAX_INTERVAL_SECONDS);
        checkNumber(problems, "protections.minimum-age-seconds", 0, Integer.MAX_VALUE);
        checkBoolean(problems, "warnings.enabled");
        for (String name : List.of("ignore-named", "ignore-entities-with-passengers", "ignore-vehicles-with-passengers",
                "ignore-storage-minecarts", "ignore-vehicles-with-inventory")) {
            checkBoolean(problems, "protections." + name);
        }
        // getList() silently falls back to the default list, so look at the raw value.
        Object times = getConfig().get("warnings.seconds-before");
        List<Integer> validTimes = getConfig().getIntegerList("warnings.seconds-before");
        if (!(times instanceof List<?> list) || validTimes.size() != list.size() || validTimes.stream().anyMatch(time -> time <= 0)) {
            problems.add("warnings.seconds-before must be a list of positive whole numbers.");
        }
        checkEntityTypes(problems);
        checkVehicleTypes(problems);
        for (String problem : problems) getLogger().warning("config.yml: " + problem);
        return problems.size();
    }

    private void checkSettingNames(List<String> problems) {
        Configuration defaults = getConfig().getDefaults();
        if (defaults == null) return;
        for (String key : getConfig().getKeys(false)) {
            if (!defaults.contains(key)) problems.add("unknown setting '" + key + "'.");
        }
        for (String name : List.of("warnings", "protections", "entity-types", "vehicle-types", "messages")) {
            ConfigurationSection section = getConfig().getConfigurationSection(name);
            if (section == null) {
                problems.add(name + " must be a section.");
            } else if (!name.endsWith("-types")) {
                for (String key : section.getKeys(false)) {
                    if (!defaults.contains(name + "." + key)) problems.add("unknown setting '" + name + "." + key + "'.");
                }
            }
        }
    }

    private void checkNumber(List<String> problems, String path, long minimum, long maximum) {
        Object value = getConfig().get(path);
        if (!(value instanceof Number number) || number.doubleValue() < minimum || number.doubleValue() > maximum) {
            problems.add(path + " must be a number between " + minimum + " and " + maximum + ", found '" + value + "'.");
        }
    }

    private void checkBoolean(List<String> problems, String path) {
        Object value = getConfig().get(path);
        if (!(value instanceof Boolean)) problems.add(path + " must be true or false, found '" + value + "'.");
    }

    private void checkEntityTypes(List<String> problems) {
        ConfigurationSection rules = getConfig().getConfigurationSection("entity-types");
        if (rules == null) return;
        for (String type : rules.getKeys(false)) {
            String path = "entity-types." + type;
            if (!isKnownType(type)) problems.add("unknown entity type '" + type + "' in entity-types.");
            else if (isBoat(type) || isChestBoat(type) || isMinecart(type)) problems.add(path + " is ignored, use vehicle-types instead.");
            else checkRule(problems, rules, type, path);
        }
    }

    private void checkVehicleTypes(List<String> problems) {
        ConfigurationSection groups = getConfig().getConfigurationSection("vehicle-types");
        if (groups == null) return;
        for (String group : groups.getKeys(false)) {
            String path = "vehicle-types." + group;
            if (!Set.of("boats", "chest-boats", "minecarts").contains(group)) {
                problems.add("unknown vehicle group '" + group + "' in vehicle-types.");
                continue;
            }
            ConfigurationSection section = groups.getConfigurationSection(group);
            if (section == null) {
                problems.add(path + " must be a section.");
            } else if (!group.equals("minecarts")) {
                checkStates(problems, section, path, true);
            } else {
                for (String type : section.getKeys(false)) {
                    ConfigurationSection states = section.getConfigurationSection(type);
                    if (!isMinecart(type) || !isKnownType(type)) problems.add("unknown minecart type '" + type + "' in " + path + ".");
                    else if (states == null) problems.add(path + "." + type + " must be a section.");
                    else checkStates(problems, states, path + "." + type, type.equals("MINECART"));
                }
            }
        }
    }

    private void checkStates(List<String> problems, ConfigurationSection states, String path, boolean canBeOccupied) {
        for (String state : states.getKeys(false)) {
            if (state.equals("empty") || (canBeOccupied && state.equals("occupied"))) checkRule(problems, states, state, path + "." + state);
            else problems.add("unknown state '" + state + "' in " + path + ".");
        }
    }

    private void checkRule(List<String> problems, ConfigurationSection parent, String key, String path) {
        Object value = parent.get(key + ".enabled", null);
        if (!(value instanceof Boolean)) problems.add(path + ".enabled must be true or false, found '" + value + "'. The rule is disabled.");
    }

    private boolean isKnownType(String type) {
        try {
            EntityType.valueOf(type);
            return true;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("clearlagreload")) {
            if (!sender.hasPermission("clearlag.admin")) {
                sender.sendMessage(prefix() + message("no-permission", "&cYou do not have permission."));
                return true;
            }
            reload(sender);
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("time")) {
            skipPausedTime();
            // A forced cleanup replaces the automatic one.
            long seconds = secondsUntil(manualPending ? manualClearAt : nextClearAt);
            sender.sendMessage(prefix() + format(message("time", "&eNext clear lag in &b{time}&e.")
                    .replace("{time}", formatDuration(seconds))));
            return true;
        }
        if (args[0].equalsIgnoreCase("clear") && (args.length == 2 || args.length == 1)) {
            if (!sender.hasPermission("clearlag.admin")) {
                sender.sendMessage(prefix() + message("no-permission", "&cYou do not have permission."));
                return true;
            }
            int cooldown = 5;
            if (args.length == 2) {
                try {
                    cooldown = Integer.parseInt(args[1]);
                    if (cooldown < 0 || cooldown > 3600) throw new NumberFormatException();
                } catch (NumberFormatException exception) {
                    sender.sendMessage(prefix() + message("invalid-cooldown", "&cCooldown must be a number of seconds between 0 and 3600."));
                    return true;
                }
            }
            startManualClear(sender, cooldown);
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("clearlag.admin")) {
                sender.sendMessage(prefix() + message("no-permission", "&cYou do not have permission."));
                return true;
            }
            reload(sender);
            return true;
        }
        sender.sendMessage(prefix() + message("invalid-usage", "&cUsage: /clearlag <time|clear [cooldown]|reload>"));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!command.getName().equalsIgnoreCase("clearlag")) return List.of();
        if (args.length == 1) {
            List<String> choices = new ArrayList<>(List.of("time"));
            if (sender.hasPermission("clearlag.admin")) choices.addAll(List.of("clear", "reload"));
            return choices.stream().filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("clear") && sender.hasPermission("clearlag.admin")) {
            return List.of("5", "0").stream().filter(s -> s.startsWith(args[1])).toList();
        }
        return List.of();
    }

    private String prefix() { return format(getConfig().getString("messages.prefix", "&8[&bClearLag&8] &r")); }
    private String message(String path, String fallback) { return format(getConfig().getString("messages." + path, fallback)); }
    private String format(String input) { return ChatColor.translateAlternateColorCodes('&', input == null ? "" : input); }

    private String formatDuration(long totalSeconds) {
        long seconds = Math.max(0, totalSeconds);
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        long remainder = seconds % 60;
        if (hours > 0) return hours + "h " + minutes + "m " + remainder + "s";
        if (minutes > 0) return minutes + "m " + remainder + "s";
        return remainder + "s";
    }
}
