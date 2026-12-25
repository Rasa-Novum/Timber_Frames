package net.rasanovum.timberframes.client.rei;

import me.shedaniel.rei.api.client.plugins.REIClientPlugin;
import me.shedaniel.rei.api.client.registry.entry.EntryRegistry;
import me.shedaniel.rei.api.common.entry.comparison.ItemComparatorRegistry;
import me.shedaniel.rei.api.common.util.EntryStacks;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.rasanovum.timberframes.init.ContentInit;
import net.rasanovum.timberframes.items.TimberFrameItem;

import java.util.Map;

//? if !fabric {
/*import me.shedaniel.rei.forge.REIPluginClient;

@REIPluginClient
*///?}
public final class TimberFrameReiPlugin implements REIClientPlugin {
    private static volatile Map<ResourceLocation, ItemStack> addedStacks = Map.of();
    private static volatile boolean entriesRegistered;

    @Override
    public void registerItemComparators(ItemComparatorRegistry registry) {
        //? if <1.21 {
        /*registry.registerNbt(ContentInit.TIMBER_FRAME.get().asItem());
        *///?} else {
        registry.registerComponents(ContentInit.TIMBER_FRAME.get().asItem());
        //?}
    }

    @Override
    public void registerEntries(EntryRegistry registry) {
        addedStacks = Map.of();
        refreshEntries(registry);
        entriesRegistered = true;
    }

    public static void refreshRuntime() {
        if (!entriesRegistered) return;
        EntryRegistry registry = EntryRegistry.getInstance();
        if (registry != null && !registry.isReloading()) {
            refreshEntries(registry);
        }
    }

    private static void refreshEntries(EntryRegistry registry) {
        if (registry == null) return;
        Map<ResourceLocation, ItemStack> next = TimberFrameItem.createVariantStacks();
        for (ItemStack stack : addedStacks.values()) {
            registry.removeEntry(EntryStacks.of(stack));
        }
        for (ItemStack stack : next.values()) {
            registry.addEntry(EntryStacks.of(stack));
        }
        addedStacks = Map.copyOf(next);
    }
}
