package net.habb.alienevo.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.selector.EntitySelectorParser;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

/**
 * Pehkui has no 26.1 build, so this provides the parts of its {@code /scale} command that the addon's
 * data uses, on top of vanilla attributes. Visual-only scale types (model size, held item, third person,
 * visibility, drops, projectiles) are accepted and ignored.
 */
public final class ScaleCompat {
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, "alienevo");

    /** Hitbox width, hitbox height and eye height factors. */
    private static final Supplier<AttachmentType<Vec3>> HITBOX = ATTACHMENTS.register("scale_hitbox",
            () -> AttachmentType.builder(() -> new Vec3(1, 1, 1))
                    .serialize(Vec3.CODEC.fieldOf("value"))
                    .sync(Vec3.STREAM_CODEC)
                    .build());
    /** What the entity's dimensions were last computed with, to notice changes on either side. */
    private static final Supplier<AttachmentType<Vec3>> APPLIED = ATTACHMENTS.register("scale_applied",
            () -> AttachmentType.builder(() -> new Vec3(1, 1, 1)).build());

    private ScaleCompat() {
    }

    public static void register(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
        NeoForge.EVENT_BUS.addListener(ScaleCompat::onSize);
        NeoForge.EVENT_BUS.addListener(ScaleCompat::onTick);
    }

    public static void registerCommand(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("scale")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.argument("arguments", StringArgumentType.greedyString())
                        .executes(ScaleCompat::run)));
    }

    private static int run(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        List<String> words = new ArrayList<>(
                Arrays.asList(StringArgumentType.getString(context, "arguments").trim().split("\\s+")));
        String operation = words.remove(0);
        if (operation.equals("easing") || operation.equals("delay") || operation.equals("persist")) {
            return 1; // Changes are applied immediately.
        }
        String type = "base";
        if (!words.isEmpty() && words.get(0).contains(":")&& !words.get(0).startsWith("@")) {
            type = words.remove(0).substring("pehkui:".length());
        }
        double value = 1;
        if (!operation.equals("reset")) {
            if (words.isEmpty()) {
                return fail(context, "Missing scale value");
            }
            try {
                value = Double.parseDouble(words.remove(0));
            } catch (NumberFormatException e) {
                return fail(context, "Not a number");
            }
        }

        List<? extends Entity> targets;
        if (words.isEmpty()) {
            Entity self = context.getSource().getEntity();
            targets = self == null ? List.of() : List.of(self);
        } else {
            // Palladium's custom projectile no longer exists; ours is alienevo:shard.
            String selector = String.join(" ", words)
                    .replace("palladium:custom_projectile", "alienevo:shard");
            targets = new EntitySelectorParser(new StringReader(selector), true).parse()
                    .findEntities(context.getSource());
        }

        for (Entity target : targets) {
            apply(target, operation, type, value);
        }
        return targets.size();
    }

    private static int fail(CommandContext<CommandSourceStack> context, String message) {
        context.getSource().sendFailure(Component.literal(message));
        return 0;
    }

    private static double combine(String operation, double current, double value) {
        return switch (operation) {
            case "set" -> value;
            case "multiply" -> current * value;
            case "divide" -> value == 0 ? current : current / value;
            case "add" -> current + value;
            case "subtract" -> current - value;
            default -> 1;
        };
    }

    private static void apply(Entity entity, String operation, String type, double value) {
        switch (type) {
            case "base" -> attribute(entity, Attributes.SCALE, type, operation, value);
            case "step_height" -> attribute(entity, Attributes.STEP_HEIGHT, type, operation, value);
            case "motion" -> attribute(entity, Attributes.MOVEMENT_SPEED, type, operation, value);
            // Jump height grows with the square of jump strength.
            case "jump_height" -> attribute(entity, Attributes.JUMP_STRENGTH, type, operation,
                    operation.equals("set") ? Math.sqrt(Math.max(0, value)) : value);
            case "reach" -> {
                attribute(entity, Attributes.BLOCK_INTERACTION_RANGE, type, operation, value);
                attribute(entity, Attributes.ENTITY_INTERACTION_RANGE, type, operation, value);
            }
            case "block_reach" -> attribute(entity, Attributes.BLOCK_INTERACTION_RANGE, type, operation, value);
            case "entity_reach" -> attribute(entity, Attributes.ENTITY_INTERACTION_RANGE, type, operation, value);
            case "attack_speed" -> attribute(entity, Attributes.ATTACK_SPEED, type, operation, value);
            case "attack" -> attribute(entity, Attributes.ATTACK_DAMAGE, type, operation, value);
            case "health" -> attribute(entity, Attributes.MAX_HEALTH, type, operation, value);
            case "width", "hitbox_width" -> hitbox(entity, operation, value, 0);
            case "height", "hitbox_height" -> hitbox(entity, operation, value, 1);
            case "eye_height" -> hitbox(entity, operation, value, 2);
            default -> {
                // visual-only types
            }
        }
    }

    private static void attribute(Entity entity, Holder<Attribute> attribute, String type, String operation,
                                  double value) {
        if (!(entity instanceof LivingEntity living)) {
            return;
        }
        AttributeInstance instance = living.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        Identifier id = Identifier.fromNamespaceAndPath("alienevo", "pehkui_" + type);
        AttributeModifier existing = instance.getModifier(id);
        double factor = combine(operation, existing == null ? 1 : existing.amount() + 1, value);
        if (Math.abs(factor - 1) < 1.0E-6) {
            instance.removeModifier(id);
        } else {
            instance.addOrReplacePermanentModifier(
                    new AttributeModifier(id, factor - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private static void hitbox(Entity entity, String operation, double value, int axis) {
        Vec3 old = entity.getData(HITBOX);
        double[] factors = {old.x, old.y, old.z};
        factors[axis] = Math.max(0.01, combine(operation, factors[axis], value));
        entity.setData(HITBOX, new Vec3(factors[0], factors[1], factors[2]));
        entity.refreshDimensions();
    }

    private static void onSize(EntityEvent.Size event) {
        Entity entity = event.getEntity();
        if (!entity.hasData(HITBOX)) {
            return;
        }
        Vec3 factors = entity.getData(HITBOX);
        event.setNewSize(event.getNewSize()
                .scale((float) factors.x, (float) factors.y)
                .withEyeHeight((float) (event.getNewSize().eyeHeight() * factors.z)));
    }

    private static void onTick(EntityTickEvent.Post event) {
        Entity entity = event.getEntity();
        if (entity.hasData(HITBOX) && !entity.getData(HITBOX).equals(entity.getData(APPLIED))) {
            entity.setData(APPLIED, entity.getData(HITBOX));
            entity.refreshDimensions();
        }
    }
}
