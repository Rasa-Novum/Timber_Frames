package net.rasanovum.timberframes.client.emi;

import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.stack.Comparison;
import net.rasanovum.timberframes.TimberFrames;
import net.rasanovum.timberframes.init.ContentInit;
import net.rasanovum.timberframes.items.TimberFrameItem;
import net.rasanovum.timberframes.recipe.RecipeGenerator;
import net.rasanovum.rosetta.util.ItemCompat;

//? if !fabric {
/*import dev.emi.emi.api.EmiEntrypoint;

@EmiEntrypoint
*///?}
public final class TimberFrameEmiPlugin implements EmiPlugin {
    private static volatile long registeredRevision = -1L;
    private static volatile long requestedRevision = -1L;

    @Override
    public void register(EmiRegistry registry) {
        registry.setDefaultComparison(ContentInit.TIMBER_FRAME.get().asItem(),
                Comparison.compareData(stack -> TimberFrameItem.getTimberId(stack.getItemStack())));
        registry.removeEmiStacks(stack -> stack.getItemStack().is(ContentInit.TIMBER_FRAME.get().asItem())
                && !ItemCompat.copyCustomData(stack.getItemStack()).contains("timber_id"));
        registeredRevision = RecipeGenerator.getVariantRevision();
    }

    public static void refreshRuntime() {
        long revision = RecipeGenerator.getVariantRevision();
        if (registeredRevision < 0 || revision == registeredRevision || revision == requestedRevision) return;
        requestedRevision = revision;
        try {
            // EMI exposes index registration on reload, but no public API to request one.
            Class.forName("dev.emi.emi.runtime.EmiReloadManager").getMethod("reload").invoke(null);
        } catch (ReflectiveOperationException | LinkageError exception) {
            requestedRevision = -1L;
            TimberFrames.LOGGER.warn("Could not refresh EMI's Timber Frame variants", exception);
        }
    }
}
