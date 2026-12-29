package net.habb.alienevo.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The two kinds of per-entity state the original scripts used:
 * KubeJS {@code persistentData} (server only) and Palladium 4 properties (synced), which are now data attachments.
 */
public final class Data {
    private static final String ROOT = "alienevo";
    private static final Map<String, JsonPrimitive> DEFAULTS = new HashMap<>();

    static {
        for (Map.Entry<String, JsonElement> entry : Res.json("/alienevo_generated/attachment_defaults.json").getAsJsonObject().entrySet()) {
            DEFAULTS.put(entry.getKey(), entry.getValue().getAsJsonPrimitive());
        }
    }

    private Data() {
    }

    // ---- persistent data -------------------------------------------------

    public static CompoundTag tag(Entity entity) {
        CompoundTag root = entity.getPersistentData();
        if (!root.contains(ROOT)) {
            root.put(ROOT, new CompoundTag());
        }
        return root.getCompoundOrEmpty(ROOT);
    }

    public static boolean has(Entity entity, String key) {
        return tag(entity).contains(key);
    }

    public static void remove(Entity entity, String key) {
        tag(entity).remove(key);
    }

    public static int getInt(Entity entity, String key) {
        return tag(entity).getIntOr(key, 0);
    }

    public static void putInt(Entity entity, String key, int value) {
        tag(entity).putInt(key, value);
    }

    public static float getFloat(Entity entity, String key) {
        return tag(entity).getFloatOr(key, 0.0F);
    }

    public static void putFloat(Entity entity, String key, float value) {
        tag(entity).putFloat(key, value);
    }

    public static boolean getBool(Entity entity, String key) {
        return tag(entity).getBooleanOr(key, false);
    }

    public static void putBool(Entity entity, String key, boolean value) {
        tag(entity).putBoolean(key, value);
    }

    public static String getString(Entity entity, String key, String fallback) {
        return tag(entity).getStringOr(key, fallback);
    }

    public static void putString(Entity entity, String key, String value) {
        tag(entity).putString(key, value);
    }

    /** Copies our persistent data to the respawned player, as KubeJS did. */
    public static void copy(Entity from, Entity to) {
        to.getPersistentData().put(ROOT, tag(from).copy());
    }

    // ---- attachments (former Palladium properties) -----------------------

    private static String path(String property) {
        return property.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_");
    }

    @SuppressWarnings("unchecked")
    private static AttachmentType<Object> type(String property) {
        return (AttachmentType<Object>) NeoForgeRegistries.ATTACHMENT_TYPES
                .getValue(Identifier.fromNamespaceAndPath("alienevo", path(property)));
    }

    private static Object fallback(String property) {
        JsonPrimitive value = DEFAULTS.get("alienevo:" + path(property));
        if (value == null) {
            return null;
        }
        if (value.isBoolean()) {
            return value.getAsBoolean();
        }
        return value.isNumber() ? (Object) value.getAsInt() : value.getAsString();
    }

    private static Object get(Entity entity, String property) {
        AttachmentType<Object> type = type(property);
        if (type == null || !entity.hasData(type)) {
            return fallback(property);
        }
        return entity.getData(type);
    }

    public static int propInt(Entity entity, String property) {
        return get(entity, property) instanceof Number number ? number.intValue() : 0;
    }

    public static String propString(Entity entity, String property) {
        Object value = get(entity, property);
        return value == null ? "" : String.valueOf(value);
    }

    public static boolean propBool(Entity entity, String property) {
        return get(entity, property) instanceof Boolean b && b;
    }

    /** Writes a property, converting to whatever type the attachment was declared with. */
    public static void setProp(Entity entity, String property, Object value) {
        AttachmentType<Object> type = type(property);
        Object example = fallback(property);
        if (type == null || example == null) {
            return;
        }
        Object converted;
        if (example instanceof Integer) {
            converted = value instanceof Number number ? number.intValue() : parseInt(String.valueOf(value));
        } else if (example instanceof Boolean) {
            converted = value instanceof Boolean b ? b : Boolean.parseBoolean(String.valueOf(value));
        } else {
            converted = String.valueOf(value);
        }
        if (!converted.equals(get(entity, property))) {
            entity.setData(type, converted);
        }
    }

    public static void initDefaults(Entity entity) {
        for (String id : DEFAULTS.keySet()) {
            String property = id.substring(id.indexOf(':') + 1);
            AttachmentType<Object> type = type(property);
            if (type != null && !entity.hasData(type)) {
                entity.setData(type, fallback(property));
            }
        }
    }

    private static int parseInt(String text) {
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
