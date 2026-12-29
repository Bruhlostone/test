package net.habb.alienevo.ability.impl;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.habb.alienevo.ability.Behaviour;
import net.habb.alienevo.omnitrix.Codex;
import net.habb.alienevo.omnitrix.GlowColors;
import net.habb.alienevo.omnitrix.Omnitrix;
import net.habb.alienevo.util.Data;
import net.habb.alienevo.util.Game;
import net.habb.alienevo.util.Pal;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * Moving DNA between the player and an Omnitrix item (decouple.js) or a core item (core_removal.js).
 * The item keeps the original tag names, inside the custom data component.
 */
public final class DnaAbilities {
    private static final String STORED_NAME = "storedItemName";
    private static final List<String> SCORES = List.of("BasePrimary", "BaseSecondary", "BaseTertiary", "Buttons",
            "CoreSide", "CoreTop", "DialInner", "DialOuter", "Tubes");
    private static final String BLANK = "000000";

    private DnaAbilities() {
    }

    public static void register(BiConsumer<String, Behaviour> out) {
        out.accept("decouple", Behaviour.whileEnabled((entity, params) -> decouple(entity)));
        out.accept("couple", Behaviour.whileEnabled((entity, params) -> couple(entity)));
        out.accept("create_all_dna_prototype_core", Behaviour.whileEnabled((entity, params) -> createCore(entity)));
        out.accept("apply_dna_from_prototype_core", Behaviour.whileEnabled((entity, params) -> applyCore(entity)));
    }

    private static String watch(LivingEntity entity) {
        String watch = Data.propString(entity, "watch").trim().toLowerCase().replaceAll("[^a-z0-9_]", "");
        return watch.isEmpty() ? "prototype" : watch;
    }

    // ---- writing items ----------------------------------------------------

    /** Records every stored alien into the tag and removes it from the player. */
    private static void extractDna(LivingEntity entity, CompoundTag tag) {
        JsonObject all = new JsonObject();
        JsonObject namespaces = new JsonObject();
        int count = 0;
        for (int playlist = 1; playlist <= Omnitrix.PLAYLISTS; playlist++) {
            JsonObject slots = new JsonObject();
            for (int slot = 1; slot <= Omnitrix.SLOTS; slot++) {
                int alien = Omnitrix.alienIn(entity, playlist, slot);
                if (alien == 0) {
                    continue;
                }
                String power = Codex.power(alien);
                String name = power != null ? power.substring(power.indexOf(':') + 1)
                        : Data.getString(entity, "alienevo.alien_name_" + alien, "alien_" + alien);
                if (power != null) {
                    JsonObject info = new JsonObject();
                    info.addProperty("namespace", power.substring(0, power.indexOf(':')));
                    info.addProperty("name", name);
                    namespaces.add(Integer.toString(alien), info);
                }
                JsonObject dna = new JsonObject();
                dna.addProperty("alienId", alien);
                dna.addProperty("alienName", name);
                slots.add(Integer.toString(slot), dna);
                count++;
                Omnitrix.store(entity, playlist, slot, 0);
            }
            all.add(Integer.toString(playlist), slots);
        }
        tag.putString("storedAllDNA", all.toString());
        tag.putInt("storedAlienCount", count);
        tag.putString("storedAlienNamespaces", namespaces.toString());
    }

    private static void writeCodes(LivingEntity entity, CompoundTag tag) {
        tag.putString("storedCode", Data.getString(entity, "code", BLANK));
        tag.putString("storedPosition", Data.getString(entity, "position", "0"));
        tag.putString("storedMasterTargetCode", Data.getString(entity, "masterTargetCode", ""));
        tag.putString("storedSelfDestructTargetCode", Data.getString(entity, "selfDestructTargetCode", ""));
        tag.putBoolean("storedMastercontrol", Omnitrix.hasMasterControl(entity));
    }

    private static void clearCodesAndSelection(LivingEntity entity) {
        Data.remove(entity, "code");
        Data.remove(entity, "position");
        Data.remove(entity, "masterTargetCode");
        Data.remove(entity, "selfDestructTargetCode");
        Game.setScore(entity, "code_position", 0);
        Data.setProp(entity, "code", BLANK);
        Data.remove(entity, Omnitrix.CURRENT_PLAYLIST);
        Data.remove(entity, Omnitrix.CURRENT_SLOT);
        entity.removeTag(Omnitrix.MASTER_CONTROL);
    }

    private static void give(LivingEntity entity, String itemId, CompoundTag tag, Component name) {
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(itemId)));
        if (stack.isEmpty()) {
            return;
        }
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        if (name != null) {
            stack.set(DataComponents.CUSTOM_NAME, name);
        }
        boolean core = itemId.endsWith("prototype_core");
        List<Integer> colours = new ArrayList<>();
        colours.add(colour(tag, "storedGlowColor1", 0xb3ff40));
        if (core) {
            colours.add(colour(tag, "storedGlowColor2", 0xa7f72e));
        }
        colours.add(colour(tag, "storedGlowColor3", 0x8ed721));
        stack.set(DataComponents.CUSTOM_MODEL_DATA,
                new CustomModelData(List.of(), List.of(), List.of(), colours));
        if (entity instanceof Player player) {
            if (!player.getInventory().add(stack)) {
                player.drop(stack, false);
            }
        }
    }

    private static int colour(CompoundTag tag, String key, int fallback) {
        String hex = GlowColors.hex(tag.getStringOr(key, ""));
        return 0xFF000000 | (hex == null ? fallback : Integer.parseInt(hex, 16));
    }

    private static void decouple(LivingEntity entity) {
        String watch = watch(entity);
        CompoundTag tag = new CompoundTag();
        int playlist = Omnitrix.playlist(entity);
        int slot = Omnitrix.slot(entity);
        extractDna(entity, tag);
        tag.putInt("storedCurrentPlaylist", playlist);
        tag.putInt("storedCurrentAlienSlot", slot);
        tag.putInt("storedOmnitrixCycle", slot);
        for (String score : SCORES) {
            tag.putInt("stored" + score + "Score", Game.score(entity, "AlienEvo." + score));
        }
        int phase = Game.score(entity, "AlienEvo.10kPhase");
        int stage = Game.score(entity, "AlienEvo.10kStage");
        tag.putInt("stored10kPhaseScore", phase);
        tag.putInt("stored10kStageScore", stage);
        writeCodes(entity, tag);
        tag.putString("storedWatch", watch);

        saveColours(entity, tag, watch + "_glow_color_", "storedGlowColor");
        saveColours(entity, tag, "uniform_glow_color_", "storedUniformGlowColor");
        JsonObject alienGlow = GlowColors.collectAndReset(entity);
        if (!alienGlow.isEmpty()) {
            tag.putString("storedAlienGlowProps", alienGlow.toString());
        }

        Component name = storedName(entity);
        Data.remove(entity, STORED_NAME);

        Omnitrix.publishSlots(entity, playlist);
        give(entity, "alienevo:" + watch + (phase == 1 && stage == 2 ? "_omnitrix_10k" : "_omnitrix"), tag, name);
        Game.sound(entity, "alienevo:" + watch + "_decouple", 1.0F, 1.0F);
        GlowColors.resetWatch(entity, watch);
        GlowColors.resetUniform(entity);

        Game.setScore(entity, "AlienEvo.10kPhase", 0);
        Game.setScore(entity, "AlienEvo.10kStage", 0);
        for (String score : SCORES) {
            Game.setScore(entity, "AlienEvo." + score, -1);
        }
        clearCodesAndSelection(entity);
        Pal.removePower(entity, "alienevo:quick_change");
        Pal.removePower(entity, "alienevo:" + watch + "_omnitrix");
    }

    private static void saveColours(LivingEntity entity, CompoundTag tag, String property, String key) {
        for (int i = 1; i <= 5; i++) {
            String colour = GlowColors.hex(Data.propString(entity, property + i));
            if (colour != null) {
                tag.putString(key + i, colour);
            }
        }
        String base = GlowColors.rgb(Data.propString(entity, property + "base"));
        if (base != null) {
            tag.putString(key + "Base", base);
        }
    }

    private static void restoreColours(LivingEntity entity, CompoundTag tag, String property, String key) {
        for (int i = 1; i <= 5; i++) {
            String colour = GlowColors.hex(tag.getStringOr(key + i, ""));
            if (colour != null) {
                Data.setProp(entity, property + i, colour);
            }
        }
        String base = GlowColors.rgb(tag.getStringOr(key + "Base", ""));
        if (base != null) {
            Data.setProp(entity, property + "base", base);
        }
    }

    private static void rememberName(LivingEntity entity, ItemStack stack) {
        Component name = stack.get(DataComponents.CUSTOM_NAME);
        if (name != null) {
            var ops = entity.registryAccess().createSerializationContext(NbtOps.INSTANCE);
            ComponentSerialization.CODEC.encodeStart(ops, name).result()
                    .ifPresent(tag -> Data.tag(entity).put(STORED_NAME, tag));
        }
    }

    private static Component storedName(LivingEntity entity) {
        var tag = Data.tag(entity).get(STORED_NAME);
        if (tag == null) {
            return null;
        }
        var ops = entity.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        return ComponentSerialization.CODEC.parse(ops, tag).result().orElse(null);
    }

    private static void createCore(LivingEntity entity) {
        String watch = watch(entity);
        CompoundTag tag = new CompoundTag();
        int playlist = Omnitrix.playlist(entity);
        int slot = Omnitrix.slot(entity);
        extractDna(entity, tag);
        tag.putInt("storedCurrentPlaylist", playlist);
        tag.putInt("storedCurrentAlienSlot", slot);
        tag.putInt("storedOmnitrixCycle", Data.propInt(entity, "omnitrix_cycle"));
        writeCodes(entity, tag);
        tag.putString("storedWatch", watch);
        // the original saved only the per-alien colours into the core
        JsonObject alienGlow = GlowColors.collectAndReset(entity);
        if (!alienGlow.isEmpty()) {
            tag.putString("storedAlienGlowProps", alienGlow.toString());
        }
        give(entity, "alienevo:prototype_core", tag, null);
        GlowColors.resetWatch(entity, watch);
        GlowColors.resetUniform(entity);
        Data.setProp(entity, "omnitrix_cycle", 0);
        clearCodesAndSelection(entity);
    }

    // ---- reading items ----------------------------------------------------

    private static JsonObject parse(String text) {
        try {
            JsonElement element = JsonParser.parseString(text);
            return element.isJsonObject() ? element.getAsJsonObject() : null;
        } catch (JsonParseException e) {
            return null;
        }
    }

    /** Puts an item's DNA back on the player. Returns false if the item carries none. */
    private static boolean loadDna(LivingEntity entity, CompoundTag tag) {
        JsonObject all = parse(tag.getStringOr("storedAllDNA", ""));
        if (all == null) {
            return false;
        }
        JsonObject namespaces = parse(tag.getStringOr("storedAlienNamespaces", "{}"));
        for (var playlist : all.entrySet()) {
            for (var slot : playlist.getValue().getAsJsonObject().entrySet()) {
                JsonObject dna = slot.getValue().getAsJsonObject();
                int alien = dna.has("alienId") ? dna.get("alienId").getAsInt() : 0;
                if (alien == 0) {
                    continue;
                }
                Data.putInt(entity, "alienevo.alien_" + playlist.getKey() + "_" + slot.getKey(), alien);
                String name = dna.has("alienName") ? dna.get("alienName").getAsString() : "alien_" + alien;
                Data.putString(entity, "alienevo.alien_name_" + alien, name);
                if (namespaces != null && namespaces.has(Integer.toString(alien))) {
                    JsonObject info = namespaces.getAsJsonObject(Integer.toString(alien));
                    Codex.register(alien, info.get("namespace").getAsString() + ":" + info.get("name").getAsString());
                }
            }
        }
        return true;
    }

    private static void restoreState(LivingEntity entity, CompoundTag tag) {
        String code = tag.getStringOr("storedCode", BLANK);
        String position = tag.getStringOr("storedPosition", "0");
        Data.putString(entity, "code", code);
        Data.putString(entity, "position", position);
        Data.putString(entity, "masterTargetCode", tag.getStringOr("storedMasterTargetCode", ""));
        Data.putString(entity, "selfDestructTargetCode", tag.getStringOr("storedSelfDestructTargetCode", ""));
        try {
            Game.setScore(entity, "code_position", Integer.parseInt(position));
        } catch (NumberFormatException ignored) {
            Game.setScore(entity, "code_position", 0);
        }
        Data.setProp(entity, "code", code);
        Omnitrix.select(entity, tag.getIntOr("storedCurrentPlaylist", 1), tag.getIntOr("storedCurrentAlienSlot", 1));
        if (tag.getBooleanOr("storedMastercontrol", false)) {
            entity.addTag(Omnitrix.MASTER_CONTROL);
        }
        JsonObject alienGlow = parse(tag.getStringOr("storedAlienGlowProps", ""));
        if (alienGlow != null) {
            GlowColors.restore(entity, alienGlow);
        }
    }

    /** The ten starting aliens, shuffled into the first playlist. */
    private static void giveStarterAliens(LivingEntity entity) {
        List<Integer> aliens = new ArrayList<>();
        for (int alien = 1; alien <= 10; alien++) {
            aliens.add(alien);
        }
        Collections.shuffle(aliens);
        for (int slot = 1; slot <= Omnitrix.SLOTS; slot++) {
            Omnitrix.store(entity, 1, slot, aliens.get(slot - 1));
        }
    }

    private static void couple(LivingEntity entity) {
        ItemStack held = entity.getMainHandItem();
        Identifier id = BuiltInRegistries.ITEM.getKey(held.getItem());
        if (!id.getNamespace().equals("alienevo") || !id.getPath().contains("_omnitrix")) {
            return;
        }
        String inferred = id.getPath().split("_omnitrix")[0].split("_")[0];
        Data.setProp(entity, "watch", inferred);
        String watch = watch(entity);
        if (id.getPath().contains("_omnitrix_10k")) {
            Game.setScore(entity, "AlienEvo.10kPhase", 1);
            Game.setScore(entity, "AlienEvo.10kStage", 2);
        }
        CustomData data = held.get(DataComponents.CUSTOM_DATA);
        GlowColors.applyDefaultsForWatch(entity, watch);
        CompoundTag tag = data == null ? null : data.copyTag();
        if (tag != null) {
            rememberName(entity, held);
        }
        entity.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        if (tag == null || !loadDna(entity, tag)) {
            // a fresh watch: the original filled the first playlist and cleared the others
            for (int playlist = 2; playlist <= Omnitrix.PLAYLISTS; playlist++) {
                for (int slot = 1; slot <= Omnitrix.SLOTS; slot++) {
                    Omnitrix.store(entity, playlist, slot, 0);
                }
            }
            giveStarterAliens(entity);
            Omnitrix.select(entity, 1, 1);
            Omnitrix.publishSlots(entity, 1);
            if (tag == null) {
                GlowColors.resetWatch(entity, watch);
                GlowColors.resetUniform(entity);
            }
            return;
        }
        int cycle = tag.getIntOr("storedOmnitrixCycle", 1);
        Data.setProp(entity, "omnitrix_cycle", cycle == 0 ? 1 : cycle);
        restoreState(entity, tag);
        Game.setScore(entity, "AlienEvo.10kPhase", tag.getIntOr("stored10kPhaseScore", 0));
        Game.setScore(entity, "AlienEvo.10kStage", tag.getIntOr("stored10kStageScore", 0));
        for (String score : SCORES) {
            Game.setScore(entity, "AlienEvo." + score, tag.getIntOr("stored" + score + "Score", -1));
        }
        restoreColours(entity, tag, watch + "_glow_color_", "storedGlowColor");
        restoreColours(entity, tag, "uniform_glow_color_", "storedUniformGlowColor");
        Omnitrix.publishSlots(entity, Omnitrix.playlist(entity));
    }

    private static void applyCore(LivingEntity entity) {
        ItemStack held = entity.getMainHandItem();
        Identifier id = BuiltInRegistries.ITEM.getKey(held.getItem());
        if (!id.getNamespace().equals("alienevo") || !id.getPath().startsWith("prototype_core")) {
            return;
        }
        CustomData data = held.get(DataComponents.CUSTOM_DATA);
        rememberName(entity, held);
        entity.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        if (data == null) {
            GlowColors.applyDefaultsForWatch(entity, watch(entity));
            Data.putString(entity, "masterTargetCode", digits());
            Data.putString(entity, "selfDestructTargetCode", digits());
            Data.setProp(entity, "omnitrix_cycle", 1);
            giveStarterAliens(entity);
            return;
        }
        CompoundTag tag = data.copyTag();
        String stored = tag.getStringOr("storedWatch", "");
        if (!stored.isEmpty()) {
            Data.setProp(entity, "watch", stored);
        }
        GlowColors.applyDefaultsForWatch(entity, stored.isEmpty() ? watch(entity) : stored);
        if (!loadDna(entity, tag)) {
            giveStarterAliens(entity);
        }
        restoreState(entity, tag);
        Data.setProp(entity, "omnitrix_cycle", tag.getIntOr("storedOmnitrixCycle", 1));
    }

    private static String digits() {
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            code.append(Game.randomInt(10));
        }
        return code.toString();
    }
}
