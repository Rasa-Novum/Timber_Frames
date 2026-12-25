package net.rasanovum.timberframes.client.viewer;

import net.rasanovum.rosetta.loaders.Platform;
import net.rasanovum.timberframes.client.emi.TimberFrameEmiPlugin;
import net.rasanovum.timberframes.client.jei.TimberFrameJeiPlugin;
import net.rasanovum.timberframes.client.rei.TimberFrameReiPlugin;

public final class RecipeViewerIntegration {
    private RecipeViewerIntegration() {}

    public static void refreshRuntime() {
        if (Platform.INSTANCE.isModLoaded("jei")) {
            TimberFrameJeiPlugin.refreshRuntime();
        }
        if (Platform.INSTANCE.isModLoaded("roughlyenoughitems")) {
            TimberFrameReiPlugin.refreshRuntime();
        }
        if (Platform.INSTANCE.isModLoaded("emi")) {
            TimberFrameEmiPlugin.refreshRuntime();
        }
    }
}
