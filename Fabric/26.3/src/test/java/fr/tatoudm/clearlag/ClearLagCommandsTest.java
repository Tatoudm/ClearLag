package fr.tatoudm.clearlag;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ClearLagCommandsTest {
    @BeforeAll
    static void loadRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void commandsCanBeRegistered() {
        CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        new ClearLagCommands(null).register(dispatcher);
        for (String name : new String[] {"clearlag", "clag"}) {
            assertNotNull(dispatcher.findNode(List.of(name, "action")), name);
        }
        assertTrue(dispatcher.getRoot().getChild("clearlagreload").getChildren().isEmpty());
    }

    @Test
    void suggestionsDependOnPermission() {
        assertEquals(List.of("time"), suggestions(false, ""));
        assertEquals(List.of(), suggestions(false, "clear "));
        assertEquals(List.of("clear", "reload", "time"), suggestions(true, ""));
        assertEquals(List.of("reload"), suggestions(true, "RE"));
        assertEquals(List.of("0", "5"), suggestions(true, "clear "));
        assertEquals(List.of(), suggestions(true, "reload "));
    }

    private static List<String> suggestions(boolean admin, String typed) {
        return ClearLagCommands.suggest(admin, new SuggestionsBuilder(typed, 0)).join().getList().stream().map(Suggestion::getText).sorted().toList();
    }
}
