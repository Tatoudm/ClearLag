package fr.tatoudm.clearlag;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import me.lucko.fabric.api.permissions.v0.Permissions;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

final class ClearLagCommands {
    private static final String ADMIN_PERMISSION = "clearlag.admin";
    /** Operator level required when no permission mod decides. */
    private static final int ADMIN_LEVEL = 2;
    private static final int DEFAULT_COOLDOWN = 5;
    private static final int MAX_COOLDOWN = 3600;

    private final ClearLagMod mod;

    ClearLagCommands(ClearLagMod mod) {
        this.mod = mod;
    }

    void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        for (String name : new String[] {"clearlag", "clag"}) {
            // A single argument instead of one node per action: Minecraft would answer with its own generic error,
            // rather than the configured messages, for a missing permission or an invalid usage.
            dispatcher.register(Commands.literal(name)
                    .executes(context -> time(context.getSource()))
                    .then(Commands.argument("action", StringArgumentType.greedyString())
                            .suggests((context, builder) -> suggest(isAdmin(context.getSource()), builder))
                            .executes(this::execute)));
        }
        dispatcher.register(Commands.literal("clearlagreload").executes(context -> reload(context.getSource())));
    }

    private static boolean isAdmin(CommandSourceStack source) {
        // Permissions.check(source, permission, level) would crash since 1.21.6, where the method it calls was moved.
        return Permissions.getPermissionValue(source, ADMIN_PERMISSION).orElseGet(() -> source.hasPermission(ADMIN_LEVEL));
    }

    static CompletableFuture<Suggestions> suggest(boolean admin, SuggestionsBuilder builder) {
        String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
        String clear = "clear ";
        if (admin && typed.startsWith(clear)) {
            SuggestionsBuilder cooldown = builder.createOffset(builder.getStart() + clear.length());
            return suggestMatching(cooldown, typed.substring(clear.length()), List.of("5", "0"));
        }
        return suggestMatching(builder, typed, admin ? List.of("time", "clear", "reload") : List.of("time"));
    }

    private static CompletableFuture<Suggestions> suggestMatching(SuggestionsBuilder builder, String typed, List<String> choices) {
        for (String choice : choices) {
            if (choice.startsWith(typed)) builder.suggest(choice);
        }
        return builder.buildFuture();
    }

    private int execute(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        String[] args = StringArgumentType.getString(context, "action").trim().split(" +");
        if (args[0].equalsIgnoreCase("time")) return time(source);
        if (args[0].equalsIgnoreCase("clear") && args.length == 1) return clear(source, DEFAULT_COOLDOWN);
        if (args[0].equalsIgnoreCase("clear") && args.length == 2) return clear(source, args[1]);
        if (args[0].equalsIgnoreCase("reload") && args.length == 1) return reload(source);
        return reply(source, "invalid-usage", "&cUsage: /clearlag <time|clear [cooldown]|reload>", 0);
    }

    private int time(CommandSourceStack source) {
        if (!mod.isCleanupScheduled()) {
            return reply(source, "disabled", "&eAutomatic cleanups are disabled.", Command.SINGLE_SUCCESS);
        }
        String text = mod.config().message("time", "&eNext clear lag in &b{time}&e.");
        mod.send(source, text.replace("{time}", Text.formatDuration(mod.remainingSeconds())));
        return Command.SINGLE_SUCCESS;
    }

    private int clear(CommandSourceStack source, String cooldownText) {
        if (!isAdmin(source)) return noPermission(source);
        int cooldown;
        try {
            cooldown = Integer.parseInt(cooldownText.trim());
        } catch (NumberFormatException exception) {
            cooldown = -1;
        }
        if (cooldown < 0 || cooldown > MAX_COOLDOWN) {
            return reply(source, "invalid-cooldown", "&cCooldown must be a number of seconds between 0 and 3600.", 0);
        }
        return clear(source, cooldown);
    }

    private int clear(CommandSourceStack source, int cooldown) {
        if (!isAdmin(source)) return noPermission(source);
        if (!mod.startManualClear(cooldown)) {
            return reply(source, "already-scheduled", "&eA clear lag is already scheduled.", 0);
        }
        return Command.SINGLE_SUCCESS;
    }

    private int reload(CommandSourceStack source) {
        if (!isAdmin(source)) return noPermission(source);
        if (!mod.reload()) {
            return reply(source, "reload-failed", "&cconfig.yml is invalid, the previous configuration is kept. See the console.", 0);
        }
        return reply(source, "reloaded", "&aConfiguration reloaded.", Command.SINGLE_SUCCESS);
    }

    private int noPermission(CommandSourceStack source) {
        return reply(source, "no-permission", "&cYou do not have permission.", 0);
    }

    private int reply(CommandSourceStack source, String key, String fallback, int result) {
        mod.send(source, mod.config().message(key, fallback));
        return result;
    }
}
