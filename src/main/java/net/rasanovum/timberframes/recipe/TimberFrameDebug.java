package net.rasanovum.timberframes.recipe;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.rasanovum.timberframes.TimberFrames;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

/** Opt-in debug diagnostics comparing generated Timber Frame variants against registered stripped wood blocks. */
public final class TimberFrameDebug {
    private static final Pattern STRIPPED_WOOD_BLOCK = Pattern.compile(
            "^(?:stripped_.+|.+_stripped)_(?:log|wood|stem|hyphae|block|bundle|trunk|stalk|bark)$"
    );

    private TimberFrameDebug() {}

    public static boolean isEnabled() {
        return Boolean.getBoolean("timber_frames.debug") || "1".equals(System.getenv("TIMBER_FRAMES_DEBUG"));
    }

    public static void logVariants(List<RecipeGenerator.TimberVariant> variants,
                                   Set<ResourceLocation> targetTagBlocks,
                                   Set<ResourceLocation> inputTagItems) {
        if (!isEnabled()) return;

        Map<String, Integer> byNamespace = new TreeMap<>();
        Set<ResourceLocation> generatedTargets = new HashSet<>();
        Set<ResourceLocation> coveredInputs = new HashSet<>();
        List<ResourceLocation> nonStrippedVariants = new ArrayList<>();

        for (RecipeGenerator.TimberVariant variant : variants) {
            ResourceLocation timberId = variant.timberId();
            generatedTargets.add(timberId);
            coveredInputs.addAll(variant.ingredientIds());
            byNamespace.merge(timberId.getNamespace(), 1, Integer::sum);
            if (!timberId.getPath().contains("stripped")) {
                nonStrippedVariants.add(timberId);
            }
        }

        List<ResourceLocation> missedNotInTags = new ArrayList<>();
        List<ResourceLocation> missedNoInput = new ArrayList<>();
        List<ResourceLocation> missedPattern = new ArrayList<>();
        int matchedDirectly = 0;
        int coveredByFamily = 0;

        List<ResourceLocation> allBlocks = new ArrayList<>(BuiltInRegistries.BLOCK.keySet());
        allBlocks.sort(Comparator.comparing(ResourceLocation::toString));

        for (ResourceLocation blockId : allBlocks) {
            String path = blockId.getPath();
            if (!STRIPPED_WOOD_BLOCK.matcher(path).matches()) continue;
            if (generatedTargets.contains(blockId)) {
                matchedDirectly++;
                continue;
            }
            if (coveredInputs.contains(blockId)) {
                coveredByFamily++;
                continue;
            }
            if (!targetTagBlocks.contains(blockId)) {
                missedNotInTags.add(blockId);
            } else if (!inputTagItems.contains(blockId)) {
                missedNoInput.add(blockId);
            } else {
                missedPattern.add(blockId);
            }
        }

        TimberFrames.LOGGER.info(
                "[DEBUG] Variant summary: total={}, namespaces={}, strippedCandidates(matched={}, coveredByFamily={}, missedNotInTags={}, missedNoInput={}, missedPattern={}), nonStrippedVariants={}",
                variants.size(),
                byNamespace,
                matchedDirectly,
                coveredByFamily,
                missedNotInTags.size(),
                missedNoInput.size(),
                missedPattern.size(),
                nonStrippedVariants.size()
        );
        if (!missedNotInTags.isEmpty()) {
            TimberFrames.LOGGER.info("[DEBUG] Stripped blocks NOT in target tags ({}): {}", missedNotInTags.size(), missedNotInTags);
        }
        if (!missedNoInput.isEmpty()) {
            TimberFrames.LOGGER.info("[DEBUG] Stripped blocks in target tags with NO matching input item ({}): {}", missedNoInput.size(), missedNoInput);
        }
        if (!missedPattern.isEmpty()) {
            TimberFrames.LOGGER.info("[DEBUG] Stripped blocks in target tags missed by glob patterns ({}): {}", missedPattern.size(), missedPattern);
        }
        if (!nonStrippedVariants.isEmpty()) {
            TimberFrames.LOGGER.info("[DEBUG] Generated variants without 'stripped' in timberId ({}): {}", nonStrippedVariants.size(), nonStrippedVariants);
        }

        Map<String, List<String>> sampleByMod = new LinkedHashMap<>();
        for (RecipeGenerator.TimberVariant variant : variants) {
            sampleByMod.computeIfAbsent(variant.timberId().getNamespace(), ignored -> new ArrayList<>())
                    .add(variant.timberId().getPath());
        }
        TimberFrames.LOGGER.info("[DEBUG] Generated variants by namespace: {}", sampleByMod);
    }
}
