package net.rasanovum.timberframes.client.jei;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
//? if <1.21 {
/*import mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter;
*///?} else {
import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
//?}
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.registration.ISubtypeRegistration;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.rasanovum.timberframes.TimberFrames;
import net.rasanovum.timberframes.init.ContentInit;
import net.rasanovum.timberframes.items.TimberFrameItem;
import net.rasanovum.rosetta.util.RegistryCompat;

import java.util.List;
import java.util.Map;

@JeiPlugin
public final class TimberFrameJeiPlugin implements IModPlugin {
    private static final ResourceLocation PLUGIN_ID = RegistryCompat.getLocation(TimberFrames.MODID, "jei");
    private static IJeiRuntime runtime;
    private static Map<ResourceLocation, ItemStack> addedStacks = Map.of();

    @Override
    public ResourceLocation getPluginUid() {
        return PLUGIN_ID;
    }

    @Override
    public void registerItemSubtypes(ISubtypeRegistration registration) {
        //? if <1.21 {
        /*registration.registerSubtypeInterpreter(ContentInit.TIMBER_FRAME.get().asItem(),
                (IIngredientSubtypeInterpreter<ItemStack>) (stack, context) -> TimberFrameItem.getTimberId(stack).toString());
        *///?} else {
        registration.registerSubtypeInterpreter(ContentInit.TIMBER_FRAME.get().asItem(),
                new ISubtypeInterpreter<>() {
                    @Override
                    public Object getSubtypeData(ItemStack stack, UidContext context) {
                        return TimberFrameItem.getTimberId(stack);
                    }

                    @Override
                    public String getLegacyStringSubtypeInfo(ItemStack stack, UidContext context) {
                        return TimberFrameItem.getTimberId(stack).toString();
                    }
                });
        //?}
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        if (runtime != jeiRuntime) {
            addedStacks = Map.of();
        }
        runtime = jeiRuntime;
        refreshRuntime();
    }

    @Override
    public void onRuntimeUnavailable() {
        runtime = null;
        addedStacks = Map.of();
    }

    public static void refreshRuntime() {
        IJeiRuntime current = runtime;
        if (current == null) return;

        Map<ResourceLocation, ItemStack> next = TimberFrameItem.createVariantStacks();

        IIngredientManager ingredients = current.getIngredientManager();
        if (!addedStacks.isEmpty()) {
            ingredients.removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK, List.copyOf(addedStacks.values()));
        }
        if (!next.isEmpty()) {
            ingredients.addIngredientsAtRuntime(VanillaTypes.ITEM_STACK, List.copyOf(next.values()));
        }
        addedStacks = Map.copyOf(next);
    }
}
