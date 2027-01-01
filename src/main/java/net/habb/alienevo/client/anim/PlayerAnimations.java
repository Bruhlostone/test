package net.habb.alienevo.client.anim;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;
import net.habb.alienevo.util.Pal;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.threetag.palladium.power.ability.AbilityInstance;
import net.threetag.palladium.power.ability.AbilityUtil;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Connects {@link AnimationScripts} to the game: player models, the whole-body transform and first-person arms. */
public final class PlayerAnimations {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String ROOT = "/assets/alienevo/anim_scripts/";

    private static AnimationScripts scripts;
    private static boolean broken;
    private static AbstractClientPlayer current;
    private static AbstractClientPlayer ticked;

    /** The last result for a player, so armour layers don't run every script again within one frame. */
    private static final class Cache {
        int tick;
        float partialTick;
        float[][] input;
        List<AnimationScripts.Op> ops;
    }

    private static final Map<AbstractClientPlayer, Cache[]> CACHE = new WeakHashMap<>();

    private PlayerAnimations() {
    }

    public static AnimationScripts scripts() {
        if (scripts == null && !broken) {
            try {
                AnimationScripts loaded = new AnimationScripts(LOGGER::error);
                loaded.add("alienevo:roll", 220, new ChestSpin(() -> current), true);
                load(loaded);
                LOGGER.info("Loaded {} player animations", loaded.size());
                scripts = loaded;
            } catch (Throwable e) {
                broken = true;
                LOGGER.error("Player animations are unavailable", e);
            }
        }
        return scripts;
    }

    private static void load(AnimationScripts target) throws IOException {
        String index = read("index.json");
        if (index == null) {
            LOGGER.warn("No animation scripts are packaged in this build");
            return;
        }
        JsonArray names = JsonParser.parseString(index).getAsJsonArray();
        for (JsonElement name : names) {
            String source = read(name.getAsString());
            if (source != null) {
                target.load(name.getAsString(), source);
            }
        }
    }

    private static String read(String name) throws IOException {
        try (InputStream stream = PlayerAnimations.class.getResourceAsStream(ROOT + name)) {
            if (stream == null) {
                return null;
            }
            StringBuilder text = new StringBuilder();
            char[] buffer = new char[4096];
            InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8);
            for (int n = reader.read(buffer); n >= 0; n = reader.read(buffer)) {
                text.append(buffer, 0, n);
            }
            return text.toString();
        }
    }

    static float[] timer(LivingEntity entity, String power, String ability, float partialTick) {
        AbilityInstance<?> instance = AbilityUtil.getInstance(entity, Identifier.parse(power), ability);
        if (instance == null || instance.getAnimationTimer() == null) {
            return null;
        }
        return new float[]{instance.getAnimationTimer().interpolated(partialTick), instance.getAnimationTimer().max()};
    }

    private static AnimationScripts.Host host(AbstractClientPlayer player) {
        Minecraft minecraft = Minecraft.getInstance();
        return new AnimationScripts.Host() {
            @Override
            public boolean isEnabled(String power, String ability) {
                return Pal.isAbilityEnabled(player, power, ability);
            }

            @Override
            public boolean hasPower(String power) {
                return Pal.hasPower(player, power);
            }

            @Override
            public float[] timer(String power, String ability, float partialTick) {
                return PlayerAnimations.timer(player, power, ability, partialTick);
            }

            @Override
            public boolean crouching() {
                return player.isCrouching();
            }

            @Override
            public String camera() {
                return minecraft.options.getCameraType().name().toLowerCase(java.util.Locale.ROOT);
            }

            @Override
            public void camera(String mode) {
                minecraft.options.setCameraType(CameraType.valueOf(mode.toUpperCase(java.util.Locale.ROOT)));
            }

            @Override
            public boolean viewBobbing() {
                return minecraft.options.bobView().get();
            }

            @Override
            public void viewBobbing(boolean on) {
                minecraft.options.bobView().set(on);
            }
        };
    }

    private static List<AnimationScripts.Op> run(AbstractClientPlayer player, float[][] pose, boolean firstPerson,
                                                 float partialTick, int slot, boolean bodyOnly) {
        AnimationScripts engine = scripts();
        if (engine == null) {
            return List.of();
        }
        Cache[] slots = CACHE.computeIfAbsent(player, key -> new Cache[]{new Cache(), new Cache(), new Cache()});
        Cache cache = slots[slot];
        if (cache.ops != null && cache.tick == player.tickCount && cache.partialTick == partialTick
                && Arrays.deepEquals(cache.input, pose)) {
            cache.ops.forEach(op -> op.apply(pose));
            return cache.ops;
        }
        cache.input = copy(pose);
        cache.tick = player.tickCount;
        cache.partialTick = partialTick;
        current = player;
        try {
            cache.ops = engine.run(host(player), pose, firstPerson, partialTick, bodyOnly);
        } finally {
            current = null;
        }
        return cache.ops;
    }

    private static float[][] copy(float[][] pose) {
        float[][] result = new float[pose.length][];
        for (int i = 0; i < pose.length; i++) {
            result[i] = pose[i].clone();
        }
        return result;
    }

    private static ModelPart[] parts(HumanoidModel<?> model) {
        return new ModelPart[]{model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg};
    }

    /** A pose with no rotation, offset or scaling: what the whole body and first-person arms start from. */
    private static float[] neutral() {
        return new float[]{0, 0, 0, 0, 0, 0, 1, 1, 1};
    }

    private static float[][] emptyPose() {
        float[][] pose = new float[AnimationScripts.PARTS][];
        for (int i = 0; i < pose.length; i++) {
            pose[i] = neutral();
        }
        return pose;
    }

    private static float[][] initialPose(HumanoidModel<?> model) {
        float[][] pose = emptyPose();
        ModelPart[] parts = parts(model);
        for (int i = 0; i < parts.length; i++) {
            PartPose p = parts[i].getInitialPose();
            pose[i] = new float[]{p.x(), p.y(), p.z(), p.xRot(), p.yRot(), p.zRot(), p.xScale(), p.yScale(), p.zScale()};
        }
        return pose;
    }

    private static AbstractClientPlayer player(HumanoidRenderState state) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!(state instanceof AvatarRenderState avatar) || minecraft.level == null) {
            return null;
        }
        Entity entity = minecraft.level.getEntity(avatar.id);
        return entity instanceof AbstractClientPlayer player ? player : null;
    }

    /** Third person: poses the parts of a player or armour model. */
    public static void pose(HumanoidModel<?> model, HumanoidRenderState state) {
        AbstractClientPlayer player = player(state);
        if (player == null) {
            return;
        }
        ModelPart[] parts = parts(model);
        float[][] pose = emptyPose();
        for (int i = 0; i < parts.length; i++) {
            ModelPart p = parts[i];
            pose[i] = new float[]{p.x, p.y, p.z, p.xRot, p.yRot, p.zRot, p.xScale, p.yScale, p.zScale};
        }
        run(player, pose, false, state.partialTick, 0, false);
        for (int i = 0; i < parts.length; i++) {
            ModelPart p = parts[i];
            float[] v = pose[i];
            p.x = v[0];
            p.y = v[1];
            p.z = v[2];
            p.xRot = v[3];
            p.yRot = v[4];
            p.zRot = v[5];
            p.xScale = v[6];
            p.yScale = v[7];
            p.zScale = v[8];
        }
    }

    /** Third person: the "body" part moves, turns and scales the whole player. */
    public static void body(PoseStack poseStack, HumanoidModel<?> model, HumanoidRenderState state) {
        AbstractClientPlayer player = player(state);
        if (player == null) {
            return;
        }
        float[][] pose = initialPose(model);
        run(player, pose, false, state.partialTick, 1, true);
        transform(poseStack, pose[AnimationScripts.BODY]);
    }

    /** First person: an animated arm is moved as a whole, before the game draws it at its usual pose. */
    public static void firstPersonArm(PoseStack poseStack, HumanoidModel<?> model, boolean right) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        List<AnimationScripts.Op> ops = run(minecraft.player, initialPose(model), true, partialTick, 2, false);
        int arm = right ? AnimationScripts.RIGHT_ARM : AnimationScripts.LEFT_ARM;
        float[][] result = emptyPose();
        for (AnimationScripts.Op op : ops) {
            if (op.part() == arm) {
                op.apply(result);
            }
        }
        transform(poseStack, result[arm]);
    }

    private static void transform(PoseStack poseStack, float[] v) {
        poseStack.translate(v[0] / 16F, v[1] / 16F, v[2] / 16F);
        if (v[5] != 0) {
            poseStack.mulPose(Axis.ZP.rotation(v[5]));
        }
        if (v[4] != 0) {
            poseStack.mulPose(Axis.YP.rotation(v[4]));
        }
        if (v[3] != 0) {
            poseStack.mulPose(Axis.XP.rotation(v[3]));
        }
        if (v[6] != 1 || v[7] != 1 || v[8] != 1) {
            poseStack.scale(v[6], v[7], v[8]);
        }
    }

    /** Camera and view-bobbing changes the scripts make while some abilities run. */
    public static void tick() {
        AbstractClientPlayer player = Minecraft.getInstance().player;
        AnimationScripts engine = scripts();
        if (engine == null) {
            return;
        }
        if (player != ticked) {
            engine.reset();
            CACHE.clear();
            ticked = player;
        }
        if (player != null) {
            engine.tick(host(player));
        }
    }
}
