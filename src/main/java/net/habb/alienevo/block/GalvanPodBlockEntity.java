package net.habb.alienevo.block;

import net.habb.alienevo.registry.ContentRegistry;
import net.habb.alienevo.util.Game;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Inventory of the Galvan pod, with the loot roll from pod_loot.js (a barrier in the centre slot). */
public class GalvanPodBlockEntity extends BaseContainerBlockEntity {
    private static final int SIZE = 27;
    private static final int MARKER_SLOT = 13;
    private static final int OMNITRIX_RARITY = 300;

    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);

    public GalvanPodBlockEntity(BlockPos pos, BlockState state) {
        super(ContentRegistry.POD_ENTITY.get(), pos, state);
    }

    private record Entry(String item, double weight, int maxStack) {
    }

    private record Group(double weight, int maxTotal, List<Entry> entries) {
    }

    private static List<Group> groups() {
        String[] colors = {"black", "green", "brown", "cyan", "magenta", "light_gray", "gray", "pink", "purple",
                "light_blue", "blue", "red", "orange", "white", "yellow"};
        List<Entry> shards = new ArrayList<>();
        List<Entry> crystals = new ArrayList<>();
        shards.add(new Entry("alienevo:upgrade_shards", 4, 3));
        crystals.add(new Entry("alienevo:upgrade_crystal", 0.5, 1));
        for (String color : colors) {
            shards.add(new Entry("alienevo:upgrade_shards_" + color, 2, 3));
            crystals.add(new Entry("alienevo:upgrade_crystal_" + color, 0.25, 1));
        }
        return List.of(
                new Group(10, 6, shards),
                new Group(4, 2, crystals),
                new Group(15, 8, List.of(
                        new Entry("minecraft:iron_ingot", 6, 2),
                        new Entry("palladium:lead_ingot", 5, 2),
                        new Entry("palladium:raw_titanium", 3, 1),
                        new Entry("alienevo:galvan_scrap", 16, 4),
                        new Entry("alienevo:galvan_metal", 5, 2),
                        new Entry("alienevo:smithing_template_galvan", 3, 1))));
    }

    public void rollLoot() {
        ItemStack marker = this.items.get(MARKER_SLOT);
        if (!marker.is(Items.BARRIER)) {
            return;
        }
        marker.shrink(1);

        boolean omnitrix = Game.random() < 1.0 / OMNITRIX_RARITY;
        int slots = Game.randomInt(6) + 5;
        Set<Integer> used = new HashSet<>();
        int omnitrixSlot = -1;
        if (omnitrix) {
            omnitrixSlot = Game.randomInt(SIZE);
            used.add(omnitrixSlot);
        }
        while (used.size() < slots) {
            used.add(Game.randomInt(SIZE));
        }

        List<Group> groups = groups();
        int[] taken = new int[groups.size()];
        double total = groups.stream().mapToDouble(Group::weight).sum();
        for (int slot : used) {
            if (slot == omnitrixSlot) {
                this.items.set(slot, stack("alienevo:prototype_omnitrix", 1));
                continue;
            }
            double roll = Game.random() * total;
            int index = 0;
            while (index < groups.size() - 1 && roll > groups.get(index).weight()) {
                roll -= groups.get(index).weight();
                index++;
            }
            Group group = groups.get(index);
            double pick = Game.random() * group.entries().stream().mapToDouble(Entry::weight).sum();
            for (Entry entry : group.entries()) {
                pick -= entry.weight();
                if (pick <= 0) {
                    int possible = Math.min(entry.maxStack(), group.maxTotal() - taken[index]);
                    if (possible > 0) {
                        int count = Game.randomInt(possible) + 1;
                        taken[index] += count;
                        this.items.set(slot, stack(entry.item(), count));
                    }
                    break;
                }
            }
        }
        setChanged();
    }

    /** Empty when the item does not exist, for example Palladium materials that version 5 removed. */
    private static ItemStack stack(String id, int count) {
        return BuiltInRegistries.ITEM.getOptional(Identifier.parse(id))
                .map(item -> new ItemStack(item, count))
                .orElse(ItemStack.EMPTY);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        rollLoot();
        super.preRemoveSideEffects(pos, state);
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("block.alienevo.galvan_pod");
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return this.items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        this.items = items;
    }

    @Override
    public int getContainerSize() {
        return SIZE;
    }

    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
        return ChestMenu.threeRows(id, inventory, this);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input, this.items);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, this.items);
    }
}
