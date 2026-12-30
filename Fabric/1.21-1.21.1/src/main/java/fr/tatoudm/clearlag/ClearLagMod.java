package fr.tatoudm.clearlag;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;

public final class ClearLagMod implements ModInitializer {
    static final Logger LOGGER = LoggerFactory.getLogger("ClearLag");
    private static final int TICKS_PER_SECOND = 20;

    private final Path configFile = FabricLoader.getInstance().getConfigDir().resolve("clearlag").resolve("config.yml");
    private final CleanupTimer timer = new CleanupTimer();
    private ClearLagConfig config = ClearLagConfig.EMPTY;
    private MinecraftServer server;
    private int ticksUntilCheck;
    private boolean manualPending;
    private int manualTicksLeft;

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> new ClearLagCommands(this).register(dispatcher));
        ServerLifecycleEvents.SERVER_STARTED.register(this::onServerStarted);
        ServerLifecycleEvents.SERVER_STOPPING.register(stopping -> server = null);
        ServerTickEvents.END_SERVER_TICK.register(this::onTick);
    }

    // In single-player this runs once per opened world, so nothing may leak from the previous one.
    private void onServerStarted(MinecraftServer started) {
        config = ClearLagConfig.EMPTY;
        if (!loadConfig()) LOGGER.error("No entity will be removed until config.yml is fixed and reloaded.");
        manualPending = false;
        ticksUntilCheck = TICKS_PER_SECOND;
        timer.start(now(), config.clearIntervalSeconds());
        server = started;
    }

    private void onTick(MinecraftServer ticking) {
        if (server != ticking) return;
        long now = now();
        timer.tick(now);
        if (manualPending) {
            if (--manualTicksLeft <= 0) performClear();
            return;
        }
        if (--ticksUntilCheck > 0) return;
        ticksUntilCheck = TICKS_PER_SECOND;

        long remaining = timer.remainingSeconds(now);
        if (timer.warningReached(remaining, config.warningSeconds()) && config.warningsEnabled()) {
            broadcast(config.warningText("message", "&eClearLag in &c{time}&e.").replace("{time}", Text.formatDuration(remaining)));
        }
        if (timer.isDue(now)) performClear();
    }

    private void performClear() {
        try {
            int removed = new EntityCleaner(config).removeEntities(server);
            broadcast(config.warningText("cleared-message", "&aClearLag complete: &e{count} entities removed.")
                    .replace("{count}", Integer.toString(removed)));
        } catch (RuntimeException exception) {
            // An exception thrown from a tick event would crash the server.
            LOGGER.error("The cleanup failed", exception);
        } finally {
            manualPending = false;
            timer.schedule(now(), config.clearIntervalSeconds());
        }
    }

    /** Returns false if a forced cleanup is already scheduled, or if the server is stopping. */
    boolean startManualClear(int cooldown) {
        if (manualPending || server == null) return false;
        manualPending = true;
        if (cooldown == 0) {
            performClear();
        } else {
            manualTicksLeft = cooldown * TICKS_PER_SECOND;
            broadcast(config.message("forced-started", "&eA forced ClearLag cleanup will run in &c{time}&e.")
                    .replace("{time}", Text.formatDuration(cooldown)));
        }
        return true;
    }

    /** Returns false, and keeps the current configuration, if the file is invalid. */
    boolean reload() {
        if (!loadConfig()) return false;
        if (!manualPending) timer.schedule(now(), config.clearIntervalSeconds());
        return true;
    }

    private boolean loadConfig() {
        try {
            config = ClearLagConfig.load(configFile);
        } catch (IOException exception) {
            LOGGER.error("Could not read {}: {}", configFile, exception.toString());
            return false;
        }
        for (String problem : config.findProblems(EntityCleaner::isKnownType)) LOGGER.warn("config.yml: {}", problem);
        return true;
    }

    ClearLagConfig config() {
        return config;
    }

    /** False when automatic cleanups are disabled and no forced cleanup is scheduled. */
    boolean isCleanupScheduled() {
        return manualPending || timer.isEnabled();
    }

    long remainingSeconds() {
        // A forced cleanup restarts the automatic countdown, so it is always the next one.
        if (manualPending) return (manualTicksLeft + TICKS_PER_SECOND - 1) / TICKS_PER_SECOND;
        return timer.remainingSeconds(now());
    }

    void send(CommandSourceStack source, String text) {
        source.sendSystemMessage(Text.parse(config.prefix() + text));
    }

    private void broadcast(String text) {
        server.getPlayerList().broadcastSystemMessage(Text.parse(config.prefix() + text), false);
    }

    private static long now() {
        return System.nanoTime() / 1_000_000;
    }
}
