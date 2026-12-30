package fr.tatoudm.clearlag;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TextTest {
    @Test
    void colorCodes() {
        Component text = Text.parse("&8[&bClearLag&8] &r&lHi &x&1&2&a&B&c&dhex");
        assertEquals("[ClearLag] Hi hex", text.getString());
        assertEquals(TextColor.fromLegacyFormat(ChatFormatting.AQUA), text.getSiblings().get(1).getStyle().getColor());
        assertNull(text.getSiblings().get(3).getStyle().getColor());
        assertTrue(text.getSiblings().get(3).getStyle().isBold());
        assertEquals(TextColor.fromRgb(0x12abcd), text.getSiblings().get(4).getStyle().getColor());
    }

    @Test
    void otherAmpersandsAreKept() {
        assertEquals("Tom & Jerry &z &", Text.parse("Tom & Jerry &z &").getString());
        assertEquals("", Text.parse("").getString());
    }

    @Test
    void durations() {
        assertEquals("0s", Text.formatDuration(-1));
        assertEquals("59s", Text.formatDuration(59));
        assertEquals("1m 0s", Text.formatDuration(60));
        assertEquals("1h 1m 1s", Text.formatDuration(3661));
    }
}
