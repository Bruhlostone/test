package net.habb.alienevo.omnitrix;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.habb.alienevo.util.Res;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/** The alien codex: the original {@code global.alienevo_*} tables. */
public final class Codex {
    private static final JsonObject TABLES = Res.json("/alienevo_generated/codex.json").getAsJsonObject();
    private static final Map<Integer, String> ALIENS = new ConcurrentHashMap<>();

    static {
        for (Map.Entry<String, JsonElement> entry : TABLES.entrySet()) {
            String name = entry.getKey();
            if (name.startsWith("alienevo_alien_")) {
                try {
                    int id = Integer.parseInt(name.substring("alienevo_alien_".length()));
                    ALIENS.put(id, entry.getValue().getAsJsonArray().get(0).getAsString());
                } catch (NumberFormatException ignored) {
                    // not an alien slot
                }
            }
        }
    }

    private Codex() {
    }

    /** Full power id of an alien, or {@code null} if the number is unknown. */
    public static String power(int alien) {
        String name = ALIENS.get(alien);
        if (name == null) {
            return null;
        }
        return name.contains(":") ? name : "alienevo_aliens:" + name;
    }

    /** DNA items may carry aliens that another addon registered; remember them, as the original did. */
    public static void register(int alien, String power) {
        ALIENS.put(alien, power);
    }

    public static int idOf(String power) {
        return new TreeMap<>(ALIENS).keySet().stream()
                .filter(id -> power.equals(power(id)))
                .findFirst()
                .orElse(-1);
    }

    public static List<Integer> ids() {
        List<Integer> ids = new ArrayList<>(ALIENS.keySet());
        ids.removeIf(id -> id == 0);
        ids.sort(null);
        return ids;
    }

    public static boolean isRandomlyUnlockable(int alien) {
        JsonElement table = TABLES.get("alienevo_randomization_" + alien);
        return table != null && table.getAsJsonArray().get(0).getAsBoolean();
    }

    public static Map<String, JsonElement> tables() {
        Map<String, JsonElement> map = new TreeMap<>();
        TABLES.entrySet().forEach(entry -> map.put(entry.getKey(), entry.getValue()));
        return map;
    }

    public static JsonArray table(String name) {
        JsonElement element = TABLES.get(name);
        return element != null && element.isJsonArray() ? element.getAsJsonArray() : null;
    }
}
