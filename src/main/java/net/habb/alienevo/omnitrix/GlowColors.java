package net.habb.alienevo.omnitrix;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.habb.alienevo.util.Data;
import net.minecraft.world.entity.LivingEntity;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The glow colour properties that DNA transfer saves, resets and restores (decouple.js, core_removal.js). */
public final class GlowColors {
    private static final Pattern DEFINITION = Pattern.compile("^alienevo_(\\d+)_(.+?)_glowcolor_(\\d+)(.*)$");
    private static final Pattern HEX = Pattern.compile("^#?([0-9a-fA-F]{6})$");
    private static final Pattern RGB = Pattern.compile("^(\\d{1,3})\\s*,\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})$");
    private static final List<String> WATCH_DEFAULTS = List.of("b3ff40", "a7f72e", "8ed721", "77b81a", "639d11");
    private static final List<String> UNIFORM_DEFAULTS = List.of("ffffff", "eaeaea", "cfcfdd", "b9b7cd", "9f9cb6");

    private GlowColors() {
    }

    public static String hex(String text) {
        Matcher matcher = HEX.matcher(text == null ? "" : text.trim());
        return matcher.matches() ? matcher.group(1).toLowerCase() : null;
    }

    public static String rgb(String text) {
        Matcher matcher = RGB.matcher(text == null ? "" : text.trim());
        if (!matcher.matches()) {
            return null;
        }
        return Math.min(255, Integer.parseInt(matcher.group(1))) + ","
                + Math.min(255, Integer.parseInt(matcher.group(2))) + ","
                + Math.min(255, Integer.parseInt(matcher.group(3)));
    }

    public static void resetWatch(LivingEntity entity, String watch) {
        reset(entity, watch + "_glow_color_", WATCH_DEFAULTS);
    }

    public static void resetUniform(LivingEntity entity) {
        reset(entity, "uniform_glow_color_", UNIFORM_DEFAULTS);
    }

    private static void reset(LivingEntity entity, String prefix, List<String> colours) {
        Data.setProp(entity, prefix + "base", "0,0,0");
        for (int i = 0; i < colours.size(); i++) {
            Data.setProp(entity, prefix + (i + 1), colours.get(i));
        }
    }

    private record Definition(int alien, String variation, String glow, String suffix, JsonArray colours, String prefix) {
    }

    private static Definition parse(String key, JsonElement value) {
        Matcher m = DEFINITION.matcher(key);
        if (!m.matches() || !value.isJsonArray()) {
            return null;
        }
        int alien = Integer.parseInt(m.group(1));
        String power = Codex.power(alien);
        if (power == null) {
            return null;
        }
        String name = power.substring(power.indexOf(':') + 1);
        String prefix = name + "_" + m.group(2) + "_glowcolor_" + m.group(3) + m.group(4);
        return new Definition(alien, m.group(2), m.group(3), m.group(4), value.getAsJsonArray(), prefix);
    }

    /** Returns every alien's current glow colours and puts the properties back to their defaults. */
    public static JsonObject collectAndReset(LivingEntity entity) {
        JsonObject result = new JsonObject();
        for (Map.Entry<String, JsonElement> entry : Codex.tables().entrySet()) {
            Definition definition = parse(entry.getKey(), entry.getValue());
            if (definition == null) {
                continue;
            }
            String base = rgb(Data.propString(entity, definition.prefix() + "_base"));
            JsonArray stored = new JsonArray();
            boolean any = base != null;
            for (int i = 0; i < definition.colours().size(); i++) {
                String colour = hex(Data.propString(entity, definition.prefix() + "_color_" + (i + 1)));
                any |= colour != null;
                stored.add(colour);
            }
            if (any) {
                JsonObject bundle = new JsonObject();
                bundle.addProperty("base", base);
                bundle.add("colors", stored);
                result.add(definition.prefix(), bundle);
            }
            JsonArray defaults = Codex.table("alienevo_" + definition.alien() + "_default_glowcolor_" + definition.glow());
            write(entity, definition.prefix(), defaults != null ? defaults : definition.colours());
            Data.setProp(entity, definition.prefix() + "_base", "0,0,0");
        }
        return result;
    }

    public static void restore(LivingEntity entity, JsonObject stored) {
        for (Map.Entry<String, JsonElement> entry : stored.entrySet()) {
            JsonObject bundle = entry.getValue().getAsJsonObject();
            if (bundle.has("base") && !bundle.get("base").isJsonNull()) {
                String base = rgb(bundle.get("base").getAsString());
                if (base != null) {
                    Data.setProp(entity, entry.getKey() + "_base", base);
                }
            }
            if (bundle.has("colors")) {
                write(entity, entry.getKey(), bundle.getAsJsonArray("colors"));
            }
        }
    }

    /** Applies the codex colours for a watch, falling back to each alien's "default" set. */
    public static void applyDefaultsForWatch(LivingEntity entity, String watch) {
        Map<String, JsonElement> tables = Codex.tables();
        Set<String> explicit = new HashSet<>();
        tables.forEach((key, value) -> {
            Definition d = parse(key, value);
            if (d != null && d.variation().equals(watch)) {
                explicit.add(d.alien() + "|" + d.glow() + "|" + d.suffix());
            }
        });
        tables.forEach((key, value) -> {
            Definition d = parse(key, value);
            if (d == null) {
                return;
            }
            boolean use = d.variation().equals(watch)
                    || d.variation().equals("default") && !explicit.contains(d.alien() + "|" + d.glow() + "|" + d.suffix());
            if (use) {
                write(entity, d.prefix(), d.colours());
                Data.setProp(entity, d.prefix() + "_base", "0,0,0");
            }
        });
    }

    private static void write(LivingEntity entity, String prefix, JsonArray colours) {
        for (int i = 0; i < colours.size(); i++) {
            String colour = colours.get(i).isJsonNull() ? null : hex(colours.get(i).getAsString());
            if (colour != null) {
                Data.setProp(entity, prefix + "_color_" + (i + 1), colour);
            }
        }
    }
}
