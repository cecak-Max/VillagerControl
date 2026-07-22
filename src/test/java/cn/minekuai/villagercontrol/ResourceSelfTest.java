package cn.minekuai.villagercontrol;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.yaml.snakeyaml.Yaml;

public final class ResourceSelfTest {
    private ResourceSelfTest() {
    }

    public static void main(String[] args) throws IOException {
        Path resources = args.length == 0 ? Path.of("src", "main", "resources") : Path.of(args[0]);
        Map<String, Object> plugin = load(resources.resolve("plugin.yml"));
        Map<String, Object> config = load(resources.resolve("config.yml"));

        require("VillagerControl".equals(plugin.get("name")), "plugin name");
        require("1.3.0".equals(plugin.get("version")), "plugin version");
        require("cn.minekuai.villagercontrol.VillagerControlPlugin".equals(plugin.get("main")), "main class");
        require(plugin.containsKey("commands"), "commands section");

        Object worldsObject = config.get("enabled-worlds");
        require(worldsObject instanceof List<?>, "enabled-worlds list");
        List<?> worlds = (List<?>) worldsObject;
        require(worlds.containsAll(List.of("world", "bigworld", "plotworld", "redstone_world")), "world defaults");

        Map<?, ?> limits = requireMap(config.get("limits"), "limits section");
        require(number(limits.get("horizontal-radius")).doubleValue() == 48.0, "48 block radius");
        require(number(limits.get("max-total-villagers")).intValue() == 24, "24 total cap");
        require(number(limits.get("max-active-ai-villagers")).intValue() == 6, "6 active cap");
        require(Boolean.TRUE.equals(limits.get("block-teleports-into-full-area")), "teleport limit");
        require(!requireList(limits.get("blocked-spawn-reasons"), "blocked spawn reasons").contains("CURED"),
                "cured villagers remain vanilla");

        Map<?, ?> freeze = requireMap(config.get("freeze"), "freeze section");
        require(Boolean.TRUE.equals(freeze.get("preserve-physical-movement")), "water transport preservation");
        require(number(freeze.get("scan-interval-seconds")).intValue() == 0, "periodic scan disabled");

        Map<?, ?> priority = requireMap(config.get("priority"), "priority section");
        require(Boolean.TRUE.equals(priority.get("enabled")), "age priority enabled");
        require(number(priority.get("rebalance-delay-ticks")).intValue() == 10, "priority debounce");
        require(number(priority.get("max-rebalances-per-dispatch")).intValue() == 4, "priority work cap");

        Map<?, ?> professionQueue = requireMap(config.get("profession-queue"), "profession queue section");
        require(Boolean.TRUE.equals(professionQueue.get("enabled")), "profession queue enabled");
        require(Boolean.TRUE.equals(professionQueue.get("freeze-babies")), "profession queue freezes babies");
        require(number(professionQueue.get("max-simultaneously-seeking-per-area")).intValue() == 2,
                "two local job seekers");
        require(number(professionQueue.get("max-simultaneously-seeking-global")).intValue() == 8,
                "eight global job seekers");
        require(number(professionQueue.get("seek-timeout-seconds")).intValue() == 20,
                "twenty second job lease");
        require(number(professionQueue.get("retry-cooldown-seconds")).intValue() == 10,
                "ten second job retry");

        Map<?, ?> restock = requireMap(config.get("restock"), "restock section");
        require(number(restock.get("max-restocks-per-minecraft-day")).intValue() == 2, "two daily restocks");
        require(number(restock.get("work-time-start")).intValue() == 2000, "work time start");
        require(number(restock.get("work-time-end")).intValue() == 9000, "work time end");
        require(number(restock.get("wake-timeout-seconds")).intValue() == 60, "wake timeout");
        require(number(restock.get("retry-cooldown-seconds")).intValue() == 300, "retry cooldown");
        require(number(restock.get("max-simultaneously-awake")).intValue() == 4, "wake cap");

        Map<?, ?> notifications = requireMap(config.get("notifications"), "notifications section");
        require(Boolean.FALSE.equals(notifications.get("enabled")), "notifications disabled by default");
        System.out.println("ResourceSelfTest: PASS");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> load(Path path) throws IOException {
        try (InputStream input = Files.newInputStream(path)) {
            Object value = new Yaml().load(input);
            require(value instanceof Map<?, ?>, path + " root map");
            return (Map<String, Object>) value;
        }
    }

    private static Map<?, ?> requireMap(Object value, String name) {
        require(value instanceof Map<?, ?>, name);
        return (Map<?, ?>) value;
    }

    private static List<?> requireList(Object value, String name) {
        require(value instanceof List<?>, name);
        return (List<?>) value;
    }

    private static Number number(Object value) {
        require(value instanceof Number, "numeric value");
        return (Number) value;
    }

    private static void require(boolean condition, String name) {
        if (!condition) {
            throw new AssertionError("Missing or invalid " + name);
        }
    }
}
