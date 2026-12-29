package net.habb.alienevo.block;

import net.habb.alienevo.util.Data;
import net.habb.alienevo.util.Game;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/** Placing tinted Petrosapien crystals and reading the wearer's palette. */
public final class Crystals {
    private static final String[] FALLBACK = {"EF0909", "CE4E4A", "A99C86", "870B18", "6DE1F8", "58B764"};

    private Crystals() {
    }

    public static String uniform(Entity entity) {
        String uniform = Data.propString(entity, "uniform");
        return uniform.isEmpty() ? "prototype" : uniform;
    }

    public static int[] colors(Entity entity) {
        String uniform = uniform(entity);
        int[] colors = new int[FALLBACK.length];
        for (int i = 0; i < FALLBACK.length; i++) {
            String hex = Data.propString(entity, "petrosapien_" + uniform + "_skincolor_palette_1_color_" + (i + 1));
            colors[i] = parse(hex.isEmpty() ? FALLBACK[i] : hex, FALLBACK[i]);
        }
        return colors;
    }

    private static int parse(String hex, String fallback) {
        String text = hex.replace("#", "");
        if (text.length() == 3) {
            text = "" + text.charAt(0) + text.charAt(0) + text.charAt(1) + text.charAt(1) + text.charAt(2) + text.charAt(2);
        }
        try {
            return Integer.parseInt(text, 16);
        } catch (NumberFormatException e) {
            return Integer.parseInt(fallback, 16);
        }
    }

    public static void place(Level level, BlockPos pos, boolean smooth, int[] colors) {
        Block block = BuiltInRegistries.BLOCK.getValue(
                Identifier.fromNamespaceAndPath("alienevo", smooth ? "smooth_crystal_block" : "crystal_block"));
        level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_ALL);
        if (level.getBlockEntity(pos) instanceof CrystalBlockEntity crystal) {
            crystal.setColors(colors);
        }
    }

    /** Places one crystal (a random mix of the two shapes) if the spot is plain air. */
    public static boolean placeInAir(Entity source, BlockPos pos, int[] colors) {
        Level level = source.level();
        if (!BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString().equals("minecraft:air")) {
            return false;
        }
        place(level, pos, Game.random() < 0.4, colors);
        level.playSound(null, pos, net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_PLACE, source.getSoundSource(), 1.0F, 1.3F);
        return true;
    }
}
