package net.habb.alienevo.ability;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;

import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The script-declared settings of an ability or condition, kept as written in the JSON.
 * One codec serves every custom type, so each type does not need its own.
 */
public record Params(JsonObject json) {

    /** Keys that Palladium's own codecs read. */
    private static final Set<String> RESERVED = Set.of("type", "properties", "state", "energy_bar_usage");

    public static final MapCodec<Params> CODEC = new MapCodec<>() {
        @Override
        public <T> Stream<T> keys(DynamicOps<T> ops) {
            return Stream.empty();
        }

        @Override
        public <T> DataResult<Params> decode(DynamicOps<T> ops, MapLike<T> input) {
            JsonObject json = new JsonObject();
            input.entries().forEach(entry -> ops.getStringValue(entry.getFirst()).result().ifPresent(key -> {
                if (!RESERVED.contains(key)) {
                    json.add(key, ops.convertTo(JsonOps.INSTANCE, entry.getSecond()));
                }
            }));
            return DataResult.success(new Params(json));
        }

        @Override
        public <T> RecordBuilder<T> encode(Params params, DynamicOps<T> ops, RecordBuilder<T> prefix) {
            for (Map.Entry<String, JsonElement> entry : params.json().entrySet()) {
                prefix.add(entry.getKey(), JsonOps.INSTANCE.convertTo(ops, entry.getValue()));
            }
            return prefix;
        }
    };

    private JsonElement primitive(String key) {
        JsonElement element = this.json.get(key);
        return element != null && element.isJsonPrimitive() ? element : null;
    }

    public String getString(String key, String fallback) {
        JsonElement element = primitive(key);
        return element == null ? fallback : element.getAsString();
    }

    public double getDouble(String key, double fallback) {
        JsonElement element = primitive(key);
        if (element == null) {
            return fallback;
        }
        try {
            return Double.parseDouble(element.getAsString());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public int getInt(String key, int fallback) {
        return (int) getDouble(key, fallback);
    }

    public float getFloat(String key, float fallback) {
        return (float) getDouble(key, fallback);
    }

    /** NBT has no booleans, so a synced value may arrive as 0 or 1. */
    public boolean getBool(String key, boolean fallback) {
        JsonElement element = primitive(key);
        if (element == null) {
            return fallback;
        }
        String text = element.getAsString();
        return text.equals("true") || !(text.equals("false") || getDouble(key, 0) == 0);
    }
}
