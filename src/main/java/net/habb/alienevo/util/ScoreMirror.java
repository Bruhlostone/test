package net.habb.alienevo.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.Scoreboard;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Palladium 5 only reads scoreboard scores on the server, but textures and render layers need them on the
 * client. Each score they use is copied into a synced data attachment (the list comes from the converter).
 */
public final class ScoreMirror {
    private record Mirrored(String objective, String value, String present) {
    }

    private static final List<Mirrored> SCORES = load();

    private ScoreMirror() {
    }

    private static List<Mirrored> load() {
        List<Mirrored> scores = new ArrayList<>();
        JsonObject json = Res.json("/alienevo_generated/score_mirror.json").getAsJsonObject();
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            JsonObject names = entry.getValue().getAsJsonObject();
            scores.add(new Mirrored(entry.getKey(), names.get("value").getAsString(),
                    names.has("present") ? names.get("present").getAsString() : null));
        }
        return scores;
    }

    public static void update(Player player) {
        Scoreboard scoreboard = player.level().getScoreboard();
        for (Mirrored score : SCORES) {
            Objective objective = scoreboard.getObjective(score.objective());
            ReadOnlyScoreInfo info = objective == null ? null : scoreboard.getPlayerScoreInfo(player, objective);
            // setProp only writes, and so only syncs, when the value has changed.
            Data.setProp(player, score.value(), info == null ? 0 : info.value());
            if (score.present() != null) {
                Data.setProp(player, score.present(), info != null);
            }
        }
    }
}
