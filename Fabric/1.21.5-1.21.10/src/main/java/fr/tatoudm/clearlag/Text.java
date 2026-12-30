package fr.tatoudm.clearlag;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

final class Text {
    private static final String CODES = "0123456789abcdefklmnorx";

    private Text() {}

    /** Converts text using &amp; color codes (including &amp;x&amp;r&amp;r&amp;g&amp;g&amp;b&amp;b) to a component. */
    static Component parse(String input) {
        MutableComponent result = Component.empty();
        StringBuilder current = new StringBuilder();
        Style style = Style.EMPTY;
        int i = 0;
        while (i < input.length()) {
            char code = codeAt(input, i);
            if (code == 0) {
                current.append(input.charAt(i++));
                continue;
            }
            if (!current.isEmpty()) {
                result.append(Component.literal(current.toString()).setStyle(style));
                current.setLength(0);
            }
            i += 2;
            if (code == 'x') {
                int rgb = hexAt(input, i);
                if (rgb >= 0) {
                    style = Style.EMPTY.withColor(TextColor.fromRgb(rgb));
                    i += 12;
                }
            } else {
                style = style.applyLegacyFormat(ChatFormatting.getByCode(code));
            }
        }
        if (!current.isEmpty()) result.append(Component.literal(current.toString()).setStyle(style));
        return result;
    }

    private static char codeAt(String input, int index) {
        if (index + 1 >= input.length()) return 0;
        char marker = input.charAt(index);
        if (marker != '&' && marker != '\u00a7') return 0;
        char code = Character.toLowerCase(input.charAt(index + 1));
        return CODES.indexOf(code) >= 0 ? code : 0;
    }

    private static int hexAt(String input, int index) {
        int rgb = 0;
        for (int digit = 0; digit < 6; digit++) {
            char code = codeAt(input, index + digit * 2);
            int value = code == 0 ? -1 : Character.digit(code, 16);
            if (value < 0) return -1;
            rgb = rgb << 4 | value;
        }
        return rgb;
    }

    static String formatDuration(long totalSeconds) {
        long seconds = Math.max(0, totalSeconds);
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        long remainder = seconds % 60;
        if (hours > 0) return hours + "h " + minutes + "m " + remainder + "s";
        if (minutes > 0) return minutes + "m " + remainder + "s";
        return remainder + "s";
    }
}
