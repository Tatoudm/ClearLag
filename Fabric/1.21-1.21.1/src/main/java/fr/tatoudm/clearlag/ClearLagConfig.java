package fr.tatoudm.clearlag;

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Read-only view of config.yml. The format is the same as the Paper plugin's. */
final class ClearLagConfig {
    /** Used when no valid file could be read: default messages, and no entity type is ever removed. */
    static final ClearLagConfig EMPTY = new ClearLagConfig(Map.of());
    static final long DEFAULT_INTERVAL_SECONDS = 600;
    static final long MAX_INTERVAL_SECONDS = 365L * 24 * 60 * 60;
    private static final List<Integer> DEFAULT_WARNINGS = List.of(60, 30, 10, 5);

    private final Map<String, Object> root;

    private ClearLagConfig(Map<String, Object> root) {
        this.root = root;
    }

    /** Creates the file from the bundled default if needed, then reads it. */
    static ClearLagConfig load(Path file) throws IOException {
        if (Files.notExists(file)) {
            Files.createDirectories(file.getParent());
            try (InputStream defaults = ClearLagConfig.class.getResourceAsStream("config.yml")) {
                if (defaults == null) throw new IOException("The default config.yml is missing from the mod JAR");
                Files.copy(defaults, file);
            }
        }
        // Files.readString would reject a file saved with another encoding, even for a single accent.
        return parse(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
    }

    static ClearLagConfig parse(String yaml) throws IOException {
        try {
            Object loaded = new Yaml(new SafeConstructor(new LoaderOptions())).load(yaml);
            if (loaded == null) return EMPTY;
            if (loaded instanceof Map<?, ?> map) return new ClearLagConfig(copy(map));
        } catch (RuntimeException | StackOverflowError exception) {
            // Not only YAMLException: explicit tags and self-referencing aliases fail in other ways.
            throw new IOException(exception.toString(), exception);
        }
        throw new IOException("The file must contain \"key: value\" settings");
    }

    private static Map<String, Object> copy(Map<?, ?> source) {
        Map<String, Object> result = new LinkedHashMap<>();
        source.forEach((key, value) -> result.put(String.valueOf(key), value instanceof Map<?, ?> map ? copy(map) : value));
        return result;
    }

    private Object get(String... path) {
        Object value = root;
        for (String key : path) {
            if (!(value instanceof Map<?, ?> map)) return null;
            value = map.get(key);
        }
        return value;
    }

    private boolean getBoolean(boolean fallback, String... path) {
        return get(path) instanceof Boolean value ? value : fallback;
    }

    private long getLong(long fallback, String... path) {
        return get(path) instanceof Number value ? (long) value.doubleValue() : fallback;
    }

    private String getString(String fallback, String... path) {
        Object value = get(path);
        return value == null ? fallback : value.toString();
    }

    /** Returns 0 when automatic cleanups are disabled. */
    long clearIntervalSeconds() {
        if (!(get("clear-interval-seconds") instanceof Number number)) return DEFAULT_INTERVAL_SECONDS;
        double seconds = number.doubleValue();
        if (seconds == 0) return 0;
        if (!(seconds > 0)) return DEFAULT_INTERVAL_SECONDS;
        return Math.clamp((long) seconds, 1, MAX_INTERVAL_SECONDS);
    }

    boolean warningsEnabled() {
        return getBoolean(true, "warnings", "enabled");
    }

    List<Integer> warningSeconds() {
        Object value = get("warnings", "seconds-before");
        if (value == null) return DEFAULT_WARNINGS;
        List<Integer> result = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object element : list) {
                if (element instanceof Number number) result.add(number.intValue());
            }
        }
        return result;
    }

    String warningText(String key, String fallback) {
        return getString(fallback, "warnings", key);
    }

    String message(String key, String fallback) {
        return getString(fallback, "messages", key);
    }

    String prefix() {
        return message("prefix", "&8[&bClearLag&8] &r");
    }

    boolean protection(String key) {
        return getBoolean(true, "protections", key);
    }

    long minimumAgeTicks() {
        return Math.clamp(getLong(30, "protections", "minimum-age-seconds"), 0, Integer.MAX_VALUE) * 20L;
    }

    boolean isEntityTypeEnabled(String type) {
        return getBoolean(false, "entity-types", type, "enabled");
    }

    boolean isVehicleEnabled(VehicleRule rule) {
        return rule.minecartType() == null
                ? getBoolean(false, "vehicle-types", rule.group(), rule.state(), "enabled")
                : getBoolean(false, "vehicle-types", rule.group(), rule.minecartType(), rule.state(), "enabled");
    }

    /** Lists settings that are silently ignored, which are usually typos. */
    List<String> findProblems(Predicate<String> knownType) {
        List<String> problems = new ArrayList<>();
        checkType(problems, Number.class, "a number", "clear-interval-seconds");
        if (get("clear-interval-seconds") instanceof Number number) {
            double seconds = number.doubleValue();
            if (!(seconds >= 0)) {
                problems.add("clear-interval-seconds: \"" + number + "\" is invalid, " + DEFAULT_INTERVAL_SECONDS + " is used (0 disables automatic cleanups)");
            } else if (seconds > MAX_INTERVAL_SECONDS) {
                problems.add("clear-interval-seconds: \"" + number + "\" is limited to one year (" + MAX_INTERVAL_SECONDS + ")");
            }
        }
        checkType(problems, Boolean.class, "true or false", "warnings", "enabled");
        checkType(problems, List.class, "a list of numbers", "warnings", "seconds-before");
        if (get("warnings", "seconds-before") instanceof List<?> list) {
            for (Object element : list) {
                if (!(element instanceof Number)) problems.add("warnings.seconds-before: \"" + element + "\" is not a number");
            }
        }
        checkType(problems, Number.class, "a number", "protections", "minimum-age-seconds");
        if (get("protections") instanceof Map<?, ?> protections) {
            for (Object key : protections.keySet()) {
                if (key.toString().startsWith("ignore-")) checkType(problems, Boolean.class, "true or false", "protections", key.toString());
            }
        }
        checkRules(problems, knownType, "entity-types");
        checkRules(problems, knownType, "vehicle-types", "minecarts");
        for (String group : List.of("boats", "chest-boats")) checkEnabled(problems, "vehicle-types", group);
        return problems;
    }

    private void checkRules(List<String> problems, Predicate<String> knownType, String... path) {
        if (!(get(path) instanceof Map<?, ?> rules)) return;
        for (Object key : rules.keySet()) {
            String type = key.toString();
            if (!knownType.test(type)) {
                problems.add(String.join(".", path) + "." + type + ": this entity type does not exist in this Minecraft version");
            }
            if (path[0].equals("entity-types") && VehicleRule.of(type, false) != null) {
                problems.add("entity-types." + type + ": boats and minecarts are configured in vehicle-types");
            }
            checkEnabled(problems, append(path, type));
        }
    }

    private void checkEnabled(List<String> problems, String... path) {
        checkType(problems, Map.class, "written as { enabled: true } or { enabled: false }", path);
        checkType(problems, Boolean.class, "true or false", append(path, "enabled"));
        for (String state : List.of("empty", "occupied")) {
            checkType(problems, Map.class, "written as { enabled: true } or { enabled: false }", append(path, state));
            checkType(problems, Boolean.class, "true or false", append(append(path, state), "enabled"));
        }
    }

    private void checkType(List<String> problems, Class<?> expected, String description, String... path) {
        Object value = get(path);
        if (value != null && !expected.isInstance(value)) {
            problems.add(String.join(".", path) + ": \"" + value + "\" must be " + description);
        }
    }

    private static String[] append(String[] path, String key) {
        String[] result = Arrays.copyOf(path, path.length + 1);
        result[path.length] = key;
        return result;
    }
}
