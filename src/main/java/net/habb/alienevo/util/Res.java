package net.habb.alienevo.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/** Reads the JSON the converter generated into the jar. */
public final class Res {
    private Res() {
    }

    public static JsonElement json(String path) {
        try (InputStream in = Res.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("Missing generated resource " + path + " (run tools/convert.py)");
            }
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
