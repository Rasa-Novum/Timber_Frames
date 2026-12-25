package net.rasanovum.timberframes;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.entity.player.Player;
import net.rasanovum.rosetta.entrypoint.RosettaClientEntrypoint;
import net.rasanovum.rosetta.util.ClientCompat;
import net.rasanovum.rosetta.util.RegistryCompat;
import net.rasanovum.timberframes.storage.TimberDataManager;
import net.rasanovum.timberframes.client.render.BroadKnifePreviewState;
import net.rasanovum.timberframes.client.render.TimberFrameNameProfiles;
import net.rasanovum.timberframes.client.render.TimberFrameDebugRenderer;
import net.rasanovum.timberframes.client.render.TimberFrameRenderSync;
import net.rasanovum.timberframes.items.TimberFrameItem;
import net.rasanovum.timberframes.recipe.RecipeGenerator;
import net.rasanovum.timberframes.recipe.TimberFrameDebug;
import net.rasanovum.timberframes.client.viewer.RecipeViewerIntegration;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import java.util.ArrayList;
import java.util.List;

//? if fabric {
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.client.resources.model.Material;
import net.minecraft.world.inventory.InventoryMenu;
import net.rasanovum.timberframes.client.render.TimberFrameBakedModel;

import java.util.function.Function;
//?} else {
/*import net.rasanovum.timberframes.client.render.ForgeTimberFrameBakedModel;
*///?}

/** Client initialization and lifecycle callbacks routed through Rosetta. */
public final class TimberFramesClientEntrypoint implements RosettaClientEntrypoint {
    private long presentationRevision = -1L;
    private long appliedRevision = -1L;

    @Override
    public void initialize() {
        TimberDataManager.setClientRefresh(TimberFrameRenderSync::refresh);
        TimberFrameAssets.setClientRefresh(() -> Minecraft.getInstance().execute(() -> {
            TimberFrameNameProfiles.refresh();
            refreshPresentation();
        }));
        RecipeGenerator.setClientRefresh(() -> Minecraft.getInstance().execute(this::refreshPresentation));
        TimberFrameAssets.setClientBackgroundRefresh(() -> Minecraft.getInstance().execute(() -> Minecraft.getInstance().reloadResourcePacks()));

        //? if fabric {
        Material plasterMaterial = new Material(InventoryMenu.BLOCK_ATLAS, RegistryCompat.getLocation(TimberFrames.MODID, "block/plaster_white"));

        ModelLoadingPlugin.register(pluginContext -> {
            TimberFrameBakedModel.clearBlockSpriteCache();

            pluginContext.modifyModelAfterBake().register((model, context) -> {
                //? if <1.21 {
                /*ResourceLocation id = context.id();
                *///?} else {
                ResourceLocation id = context.resourceId();
                if (id == null && context.topLevelId() != null) {
                    id = context.topLevelId().id();
                }
                //?}

                if (id != null && id.getNamespace().equals(TimberFrames.MODID) && id.getPath().contains("timber_frame")) {
                    Function<Material, TextureAtlasSprite> textureGetter = context.textureGetter();
                    TextureAtlasSprite plaster = textureGetter.apply(plasterMaterial);
                    return new TimberFrameBakedModel(model, plaster);
                }
                return model;
            });
        });
        //?}
    }

    @Override
    public void onJoin(Player player) {
        TimberDataManager.clearClientPreviewLine();
        refreshPresentation();
    }

    @Override
    public void onDisconnect() {
        TimberDataManager.clearClientLines();
        TimberDataManager.clearClientPreviewLine();
        TimberFrameAssets.clearClientSnapshots();
        TimberFrameNameProfiles.clear();
        presentationRevision = -1L;
        appliedRevision = -1L;
    }

    @Override
    public void renderWorld(PoseStack poseStack, ClientLevel level, Player player, float tickDelta, Frustum frustum) {
        BroadKnifePreviewState.update(level, player);
        TimberFrameDebugRenderer.render(poseStack);
    }

    private void refreshPresentation() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return;

        long revision = RecipeGenerator.getVariantRevision() * 31 + TimberFrameAssets.getRevision();
        if (revision == presentationRevision && revision == appliedRevision) return;
        if (revision != presentationRevision) {
            TimberFrameItem.updateVariantNames(
                    RecipeGenerator.getTimberVariants(), TimberFrameNameProfiles.get()
            );
            presentationRevision = revision;
            RecipeViewerIntegration.refreshRuntime();
        }
        if (ClientCompat.refreshCreativeTabs(minecraft)) {
            appliedRevision = revision;
            logClientSprites(minecraft);
        }
    }

    private static void logClientSprites(Minecraft minecraft) {
        if (!TimberFrameDebug.isEnabled()) return;
        List<RecipeGenerator.TimberVariant> variants = RecipeGenerator.getTimberVariants();
        int resolved = 0;
        int matchedParticle = 0;
        List<ResourceLocation> missing = new ArrayList<>();
        List<String> mismatched = new ArrayList<>();

        for (RecipeGenerator.TimberVariant variant : variants) {
            ResourceLocation id = variant.timberId();
            //? if fabric {
            TextureAtlasSprite sprite = TimberFrameBakedModel.resolveSprite(id);
            boolean isMissing = TimberFrameBakedModel.isMissingSprite(sprite);
            //?} else {
            /*TextureAtlasSprite sprite = ForgeTimberFrameBakedModel.resolveSprite(id);
            boolean isMissing = ForgeTimberFrameBakedModel.isMissingSprite(sprite);
            *///?}
            if (isMissing) {
                missing.add(id);
                continue;
            }
            resolved++;
            if (BuiltInRegistries.BLOCK.containsKey(id)) {
                Block block = BuiltInRegistries.BLOCK.get(id);
                TextureAtlasSprite particle = minecraft.getBlockRenderer()
                        .getBlockModel(block.defaultBlockState()).getParticleIcon();
                if (particle != null && sprite.contents().name().equals(particle.contents().name())) {
                    matchedParticle++;
                } else {
                    mismatched.add(id + " (frame=" + sprite.contents().name()
                            + ", blockParticle=" + (particle == null ? "null" : particle.contents().name()) + ")");
                }
            }
        }
        TimberFrames.LOGGER.info(
                "[DEBUG] Client sprite check: {}/{} resolved non-missing, {}/{} match stripped-log block particle, {} missing, {} mismatched",
                resolved, variants.size(), matchedParticle, variants.size(), missing.size(), mismatched.size()
        );
        if (!missing.isEmpty()) {
            TimberFrames.LOGGER.warn("[DEBUG] Missing timber sprites ({}): {}", missing.size(), missing);
        }
        if (!mismatched.isEmpty()) {
            TimberFrames.LOGGER.info("[DEBUG] Timber sprites differing from block particle ({}): {}", mismatched.size(), mismatched);
        }
    }

}
