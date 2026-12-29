package net.habb.alienevo.registry;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.habb.alienevo.block.CrystalBlock;
import net.habb.alienevo.block.CrystalBlockEntity;
import net.habb.alienevo.block.GalvanPodBlock;
import net.habb.alienevo.block.GalvanPodBlockEntity;
import net.habb.alienevo.block.IceBlock;
import net.habb.alienevo.block.OmnitrixWorkbenchBlock;
import net.habb.alienevo.entity.ShardProjectile;
import net.habb.alienevo.util.Pal;
import net.habb.alienevo.util.Res;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SmithingTemplateItem;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** Blocks, items, particles, sounds, effects and tabs, mostly read from the converter's JSON. */
public final class ContentRegistry {
    private static final Map<String, DeferredRegister.Blocks> BLOCKS = new HashMap<>();
    private static final Map<String, DeferredRegister.Items> ITEMS = new HashMap<>();
    private static final Map<String, DeferredRegister<ParticleType<?>>> PARTICLES = new HashMap<>();
    private static final Map<String, DeferredRegister<SoundEvent>> SOUNDS = new HashMap<>();
    private static final Map<String, DeferredRegister<MobEffect>> EFFECTS = new HashMap<>();
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, "alienevo");
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "alienevo");
    private static final DeferredRegister.Entities ENTITIES = DeferredRegister.createEntities("alienevo");

    public static final List<Supplier<SimpleParticleType>> ALL_PARTICLES = new ArrayList<>();
    public static final Map<Identifier, JsonObject> PARTICLE_SETTINGS = new LinkedHashMap<>();
    public static final List<DeferredBlock<? extends Block>> CRYSTAL_BLOCKS = new ArrayList<>();

    public static Supplier<BlockEntityType<CrystalBlockEntity>> CRYSTAL_ENTITY;
    public static Supplier<BlockEntityType<GalvanPodBlockEntity>> POD_ENTITY;
    public static Supplier<EntityType<ShardProjectile>> SHARD;

    private static final ToolMaterial GALVAN = new ToolMaterial(BlockTags.INCORRECT_FOR_DIAMOND_TOOL, 1756, 8.0F,
            3.0F, 10, TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("alienevo", "galvan_repair")));

    private ContentRegistry() {
    }

    private static DeferredRegister.Blocks blocks(String namespace) {
        return BLOCKS.computeIfAbsent(namespace, DeferredRegister::createBlocks);
    }

    private static DeferredRegister.Items items(String namespace) {
        return ITEMS.computeIfAbsent(namespace, DeferredRegister::createItems);
    }

    public static void register(IEventBus bus) {
        registerBlocks();
        registerItems();
        registerParticlesAndSounds();
        registerEffects();
        registerTabs();

        SHARD = ENTITIES.registerEntityType("shard", ShardProjectile::new, MobCategory.MISC,
                builder -> builder.sized(0.25F, 0.25F).clientTrackingRange(4).updateInterval(10));

        BLOCKS.values().forEach(register -> register.register(bus));
        ITEMS.values().forEach(register -> register.register(bus));
        PARTICLES.values().forEach(register -> register.register(bus));
        SOUNDS.values().forEach(register -> register.register(bus));
        EFFECTS.values().forEach(register -> register.register(bus));
        BLOCK_ENTITIES.register(bus);
        ENTITIES.register(bus);
        TABS.register(bus);
    }

    // ---- blocks ----------------------------------------------------------

    private static BlockBehaviour.Properties solid(float hardness, float resistance, SoundType sound) {
        return BlockBehaviour.Properties.of().strength(hardness, resistance).sound(sound).requiresCorrectToolForDrops();
    }

    private static void registerBlocks() {
        DeferredRegister.Blocks alienevo = blocks("alienevo");

        DeferredBlock<GalvanPodBlock> pod = alienevo.registerBlock("galvan_pod", GalvanPodBlock::new,
                () -> solid(5, 1200, SoundType.NETHERITE_BLOCK));
        blockItem("alienevo", "galvan_pod", pod);
        cube("machined_metal", 4, 6, SoundType.COPPER);
        cube("machined_panel", 4, 6, SoundType.METAL);
        cube("permanent_taydenite_block", 12, 255, SoundType.AMETHYST);
        cube("permanent_smooth_taydenite_block", 12, 255, SoundType.AMETHYST);

        // The original workbench opened a custom screen, which is not ported yet.
        DeferredBlock<Block> workbench = alienevo.registerBlock("omnitrix_workbench", OmnitrixWorkbenchBlock::new,
                () -> solid(1.9F, 1200, SoundType.METAL).noOcclusion());
        blockItem("alienevo", "omnitrix_workbench", workbench);

        for (String name : new String[]{"crystal_block", "smooth_crystal_block"}) {
            CRYSTAL_BLOCKS.add(alienevo.registerBlock(name, CrystalBlock::new,
                    () -> BlockBehaviour.Properties.of().strength(25, 255).sound(SoundType.AMETHYST)
                            .noOcclusion().noLootTable()));
        }

        for (int height = 2; height <= 14; height += 2) {
            String name = height == 2 ? "ice" : "ice" + height;
            int size = height;
            alienevo.registerBlock(name, properties -> new IceBlock(size, properties), () -> ice().noOcclusion());
        }
        alienevo.registerBlock("ice_block", properties -> new IceBlock(16, properties), ContentRegistry::ice);
        DeferredRegister.Blocks afomni = blocks("afomni");
        afomni.registerBlock("ice", properties -> new IceBlock(16, properties), () -> ice().noOcclusion());
        afomni.registerBlock("packed_ice", properties -> new IceBlock(16, properties), ContentRegistry::ice);
        afomni.registerBlock("blue_ice", properties -> new IceBlock(16, properties), ContentRegistry::ice);

        CRYSTAL_ENTITY = BLOCK_ENTITIES.register("crystal_block", () -> new BlockEntityType<>(CrystalBlockEntity::new,
                CRYSTAL_BLOCKS.stream().map(DeferredBlock::get).toArray(Block[]::new)));
        POD_ENTITY = BLOCK_ENTITIES.register("galvan_pod",
                () -> new BlockEntityType<>(GalvanPodBlockEntity::new, pod.get()));
    }

    private static BlockBehaviour.Properties ice() {
        return BlockBehaviour.Properties.of().strength(0.5F).sound(SoundType.GLASS).friction(0.98F)
                .randomTicks().noLootTable();
    }

    private static void cube(String name, float hardness, float resistance, SoundType sound) {
        DeferredBlock<Block> block = blocks("alienevo").registerBlock(name, Block::new,
                () -> solid(hardness, resistance, sound));
        blockItem("alienevo", name, block);
    }

    private static void blockItem(String namespace, String name, DeferredBlock<? extends Block> block) {
        items(namespace).registerSimpleBlockItem(name, block);
    }

    // ---- items -----------------------------------------------------------

    private static Item.Properties common(Item.Properties properties, JsonObject json) {
        properties.stacksTo(json.get("stack").getAsInt())
                .rarity(Rarity.valueOf(json.get("rarity").getAsString().toUpperCase(java.util.Locale.ROOT)));
        return json.get("fire_resistant").getAsBoolean() ? properties.fireResistant() : properties;
    }

    private static void registerItems() {
        for (JsonElement element : Res.json("/alienevo_generated/items.json").getAsJsonArray()) {
            JsonObject json = element.getAsJsonObject();
            String name = json.get("id").getAsString();
            String kind = json.get("kind").getAsString();
            float damage = json.has("attack_damage") ? json.get("attack_damage").getAsFloat() : 0;
            float speed = json.has("attack_speed") ? json.get("attack_speed").getAsFloat()
                    + json.get("attack_speed_bonus").getAsFloat() : 0;
            items("alienevo").registerItem(name, properties -> {
                common(properties, json);
                return switch (kind) {
                    case "axe" -> new AxeItem(GALVAN, damage, speed, properties);
                    case "hoe" -> new HoeItem(GALVAN, damage, speed, properties);
                    case "shovel" -> new ShovelItem(GALVAN, damage, speed, properties);
                    case "pickaxe" -> new Item(properties.pickaxe(GALVAN, damage, speed));
                    case "sword" -> new Item(properties.sword(GALVAN, damage, speed));
                    case "smithing_template" -> smithingTemplate(properties);
                    default -> new Item(properties);
                };
            });
        }
    }

    private static Item smithingTemplate(Item.Properties properties) {
        String base = "upgrade.alienevo.smithing_template_galvan.";
        return new SmithingTemplateItem(
                Component.translatable(base + "applies_to"),
                Component.translatable(base + "ingredients"),
                Component.translatable(base + "base_slot_description"),
                Component.translatable(base + "additions_slot_description"),
                List.of(), List.of(), properties);
    }

    // ---- particles, sounds, effects, tabs --------------------------------

    private static void registerParticlesAndSounds() {
        for (JsonElement element : Res.json("/alienevo_generated/particles.json").getAsJsonArray()) {
            JsonObject json = element.getAsJsonObject();
            Identifier id = Identifier.parse(json.get("id").getAsString());
            PARTICLE_SETTINGS.put(id, json);
            particle(id);
        }
        particle(Identifier.fromNamespaceAndPath("alienevo", "pyronite_fire"));
        for (JsonElement element : Res.json("/alienevo_generated/sounds.json").getAsJsonArray()) {
            Identifier id = Identifier.parse(element.getAsString());
            SOUNDS.computeIfAbsent(id.getNamespace(),
                            namespace -> DeferredRegister.create(Registries.SOUND_EVENT, namespace))
                    .register(id.getPath(), () -> SoundEvent.createVariableRangeEvent(id));
        }
    }

    private static void particle(Identifier id) {
        ALL_PARTICLES.add(PARTICLES.computeIfAbsent(id.getNamespace(),
                        namespace -> DeferredRegister.create(Registries.PARTICLE_TYPE, namespace))
                .register(id.getPath(), () -> new SimpleParticleType(false)));
    }

    private interface EffectTick {
        void run(net.minecraft.server.level.ServerLevel level, LivingEntity entity);
    }

    private static final class ScriptEffect extends MobEffect {
        private final EffectTick tick;

        private ScriptEffect(MobEffectCategory category, int color, EffectTick tick) {
            super(category, color);
            this.tick = tick;
        }

        @Override
        public boolean applyEffectTick(net.minecraft.server.level.ServerLevel level, LivingEntity entity, int amplifier) {
            this.tick.run(level, entity);
            return true;
        }

        @Override
        public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
            return true;
        }
    }

    private static void effect(String name, MobEffectCategory category, int color, EffectTick tick) {
        EFFECTS.computeIfAbsent("alienevo", namespace -> DeferredRegister.create(Registries.MOB_EFFECT, namespace))
                .register(name, () -> new ScriptEffect(category, color, tick));
    }

    private static void registerEffects() {
        effect("scared", MobEffectCategory.HARMFUL, 0x000000, (level, entity) -> {
            if (entity.tickCount % 20 == 0) {
                entity.hurtServer(level, level.damageSources().generic(), 1);
            }
        });
        effect("goo", MobEffectCategory.HARMFUL, 0x00FF00, ContentRegistry::goo);
        effect("flatten", MobEffectCategory.HARMFUL, 0x808080, (level, entity) -> {
            if (!Pal.hasPower(entity, "alienevo:flatten")) {
                Pal.addPower(entity, "alienevo:flatten");
            }
        });
        effect("freeze_effect", MobEffectCategory.NEUTRAL, 0x0000FF, (level, entity) -> entity.setTicksFrozen(240));
        effect("night_vision_effect", MobEffectCategory.NEUTRAL, 0x00FF00, (level, entity) ->
                entity.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 300, 0, false, true)));
    }

    private static void goo(net.minecraft.server.level.ServerLevel level, LivingEntity entity) {
        if (entity.tickCount % 20 == 0) {
            entity.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 3, false, false));
            entity.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 120, 0, false, false));
            entity.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 6, false, false));
        }
        if (level.getGameTime() % 5 == 0
                && BuiltInRegistries.PARTICLE_TYPE.getValue(Identifier.parse("alienevo:slime"))
                instanceof SimpleParticleType slime) {
            level.sendParticles(slime, entity.getX(), entity.getY() + 1, entity.getZ(), 4, 0.2, 0.4, 0.2, 0.05);
        }
        boolean nearWall = entity.horizontalCollision || level.getBlockCollisions(entity,
                entity.getBoundingBox().inflate(0.2, 0.1, 0.2)).iterator().hasNext();
        if (nearWall) {
            entity.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            entity.hurtMarked = true;
            entity.addTag("alienevo:goo_stuck");
        } else {
            entity.removeTag("alienevo:goo_stuck");
        }
    }

    private static void registerTabs() {
        for (JsonElement element : Res.json("/alienevo_generated/tabs.json").getAsJsonArray()) {
            JsonObject json = element.getAsJsonObject();
            String name = json.get("id").getAsString();
            TABS.register(name, () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.alienevo." + name))
                    .icon(() -> stack(json.get("icon").getAsString()))
                    .displayItems((parameters, output) -> json.getAsJsonArray("items").forEach(item -> {
                        ItemStack stack = stack(item.getAsString());
                        if (!stack.isEmpty()) {
                            output.accept(stack);
                        }
                    }))
                    .build());
        }
    }

    private static ItemStack stack(String id) {
        return BuiltInRegistries.ITEM.getOptional(Identifier.parse(id)).map(ItemStack::new).orElse(ItemStack.EMPTY);
    }
}
