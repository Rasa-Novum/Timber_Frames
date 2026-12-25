package net.rasanovum.timberframes.recipe;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.rasanovum.rosetta.util.RegistryCompat;
import net.rasanovum.timberframes.TimberFrames;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class RecipeGenerator {
    private static final String BLOCK_TAG_PREFIX = "tags/block/";
    private static final String ITEM_TAG_PREFIX = "tags/item/";
    private static final String PLURAL_BLOCK_TAG_PREFIX = "tags/blocks/";
    private static final String PLURAL_ITEM_TAG_PREFIX = "tags/items/";
    private static final String GROUP_RESOURCE_PREFIX = "timber_frame_groups/";
    private static final String LEGACY_GROUP_RESOURCE_PREFIX = "recipe/timber_frame_groups/";
    private static final String PLURAL_LEGACY_GROUP_RESOURCE_PREFIX = "recipes/timber_frame_groups/";
    private static final Map<ResourceLocation, List<String>> BLOCK_TAGS = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, List<String>> ITEM_TAGS = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, GroupDefinition> GROUPS = new ConcurrentHashMap<>();
    private static final Object TAG_STATE_LOCK = new Object();
    private static volatile List<TimberVariant> timberVariants = List.of();
    private static volatile Map<ResourceLocation, ResourceLocation> backgroundTextures = Map.of();
    private static volatile long variantRevision;
    private static volatile Runnable clientRefresh = () -> {};

    private RecipeGenerator() {}

    public static List<ResourceLocation> getTimberIds() {
        return timberVariants.stream().map(TimberVariant::timberId).distinct().toList();
    }

    public static long getVariantRevision() {
        return variantRevision;
    }

    public static List<TimberVariant> getTimberVariants() {
        return timberVariants;
    }

    public static ResourceLocation backgroundTexture(ResourceLocation timberId) {
        return backgroundTextures.get(timberId);
    }

    public static void setClientTimberVariants(List<TimberVariant> variants) {
        setTimberVariants(variants);
        clientRefresh.run();
    }

    public static void setClientRefresh(Runnable refresh) {
        clientRefresh = refresh != null ? refresh : () -> {};
    }

    /**
     * Reads Timber Frames' private metadata and injects only valid recipe JSON
     * into RecipeManager's prepared recipe map before Minecraft parses it.
     * This avoids relying on another mod preserving a resource-map
     * mutation when it wraps the recipe reload.
     */
    public static void generateRecipes(ResourceManager resourceManager, Map<ResourceLocation, JsonElement> recipes) {
        resetState();
        collectResources(resourceManager);
        recipes.entrySet().removeIf(entry -> entry.getKey().getPath().startsWith(GROUP_RESOURCE_PREFIX));

        List<Variant> variants = new ArrayList<>();
        Set<ResourceLocation> allTargetTagBlocks = new LinkedHashSet<>();
        Set<ResourceLocation> allInputTagItems = new LinkedHashSet<>();
        GROUPS.entrySet().stream()
                .sorted((a, b) -> a.getKey().toString().compareTo(b.getKey().toString()))
                .forEach(entry -> addGroupVariants(entry.getKey(), entry.getValue(), variants, allTargetTagBlocks, allInputTagItems));

        setTimberVariants(variants.stream()
                .map(variant -> new TimberVariant(
                        variant.timberId(), variant.ingredientIds(),
                        variant.presentation().nameProfile(), variant.presentation().backgroundTexture()
                ))
                .toList());
        TimberFrameDebug.logVariants(timberVariants, allTargetTagBlocks, allInputTagItems);
        for (Variant variant : variants) {
            recipes.put(
                    recipeId(variant.groupId(), variant.timberId()),
                    createRecipeJson(variant.ingredientIds(), variant.timberId())
            );
        }

        TimberFrames.LOGGER.info("Generated {} dynamic timber frame recipes from {} datapack groups.", variants.size(), GROUPS.size());
        clientRefresh.run();
        TimberFrames.onTimberIdsChanged();
    }

    private static void collectResources(ResourceManager resourceManager) {
        for (String prefix : List.of(BLOCK_TAG_PREFIX, ITEM_TAG_PREFIX, PLURAL_BLOCK_TAG_PREFIX, PLURAL_ITEM_TAG_PREFIX)) {
            resourceManager.listResourceStacks(prefix.substring(0, prefix.length() - 1), id -> id.getPath().endsWith(".json"))
                    .forEach((id, resources) -> resources.forEach(resource -> {
                        try {
                            collectTag(id, readJson(id, resource));
                        } catch (RuntimeException exception) {
                            TimberFrames.LOGGER.warn("Skipping unreadable tag resource {}: {}", id, exception.getMessage());
                        }
                    }));
        }

        collectGroupResources(resourceManager, GROUP_RESOURCE_PREFIX);
        collectGroupResources(resourceManager, LEGACY_GROUP_RESOURCE_PREFIX);
        collectGroupResources(resourceManager, PLURAL_LEGACY_GROUP_RESOURCE_PREFIX);
    }

    private static void collectGroupResources(ResourceManager resourceManager, String resourcePrefix) {
        resourceManager.listResources(
                        resourcePrefix.substring(0, resourcePrefix.length() - 1),
                        id -> id.getPath().endsWith(".json")
                )
                .forEach((id, resource) -> collectGroup(id, readJson(id, resource), resourcePrefix));
    }

    private static JsonObject readJson(ResourceLocation resourceId, Resource resource) {
        try (Reader reader = resource.openAsReader()) {
            JsonElement json = JsonParser.parseReader(reader);
            if (!json.isJsonObject()) {
                throw new IllegalArgumentException("must contain a JSON object");
            }
            return json.getAsJsonObject();
        } catch (IOException | RuntimeException exception) {
            throw new IllegalArgumentException(
                    "Unable to read Timber Frames resource " + resourceId, exception
            );
        }
    }

    private static String tagPrefix(String path) {
        if (path.startsWith(BLOCK_TAG_PREFIX)) return BLOCK_TAG_PREFIX;
        if (path.startsWith(ITEM_TAG_PREFIX)) return ITEM_TAG_PREFIX;
        if (path.startsWith(PLURAL_BLOCK_TAG_PREFIX)) return PLURAL_BLOCK_TAG_PREFIX;
        if (path.startsWith(PLURAL_ITEM_TAG_PREFIX)) return PLURAL_ITEM_TAG_PREFIX;
        return null;
    }

    private static void resetState() {
        synchronized (TAG_STATE_LOCK) {
            BLOCK_TAGS.clear();
            ITEM_TAGS.clear();
            GROUPS.clear();
            setTimberVariants(List.of());
        }
    }

    private static void collectTag(ResourceLocation resourceId, JsonObject json) {
        String path = resourceId.getPath();
        String prefix = tagPrefix(path);
        if (prefix == null) return;
        boolean blockTag = prefix.equals(BLOCK_TAG_PREFIX) || prefix.equals(PLURAL_BLOCK_TAG_PREFIX);
        String tagPath = path.substring(prefix.length());
        if (tagPath.endsWith(".json")) {
            tagPath = tagPath.substring(0, tagPath.length() - ".json".length());
        }
        ResourceLocation tagId = RegistryCompat.getLocation(resourceId.getNamespace(), tagPath);

        Map<ResourceLocation, List<String>> tags = blockTag ? BLOCK_TAGS : ITEM_TAGS;
        List<String> values = tags.computeIfAbsent(tagId, ignored -> new CopyOnWriteArrayList<>());
        JsonElement replaceElement = json.get("replace");
        if (replaceElement != null && replaceElement.isJsonPrimitive() && replaceElement.getAsJsonPrimitive().isBoolean()
                && replaceElement.getAsBoolean()) {
            values.clear();
        }

        JsonElement valuesElement = json.get("values");
        if (valuesElement == null) return;
        if (!valuesElement.isJsonArray()) {
            TimberFrames.LOGGER.warn("Skipping malformed tag resource {}: 'values' is not an array", resourceId);
            return;
        }
        for (JsonElement value : valuesElement.getAsJsonArray()) {
            String id = extractTagEntryId(value);
            if (id != null && !id.isBlank()) {
                values.add(id);
            } else {
                TimberFrames.LOGGER.warn("Skipping malformed entry in tag resource {}: {}", resourceId, value);
            }
        }
    }

    private static String extractTagEntryId(JsonElement value) {
        if (value == null || value.isJsonNull()) return null;
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
            return value.getAsString();
        }
        if (value.isJsonObject()) {
            JsonElement idElement = value.getAsJsonObject().get("id");
            if (idElement != null && idElement.isJsonPrimitive() && idElement.getAsJsonPrimitive().isString()) {
                return idElement.getAsString();
            }
        }
        return null;
    }

    private static void collectGroup(ResourceLocation resourceId, JsonObject json,
                                     String resourcePrefix) {
        String path = resourceId.getPath();
        String groupPath = path.substring(resourcePrefix.length());
        if (groupPath.endsWith(".json")) {
            groupPath = groupPath.substring(0, groupPath.length() - ".json".length());
        }
        ResourceLocation groupId = RegistryCompat.getLocation(
                resourceId.getNamespace(), groupPath
        );

        GROUPS.put(groupId, new GroupDefinition(
                readTagIds(json, "target", "block_tag", groupId),
                readTagIds(json, "inputs", "item_tag", groupId),
                readPatterns(json, "target", groupId),
                readPatterns(json, "inputs", groupId),
                GroupPresentation.read(json, groupId)
        ));
    }

    private static List<ResourceLocation> readTagIds(JsonObject group, String selectorName, String fieldName, ResourceLocation groupId) {
        JsonObject selector = required(group, selectorName, groupId, selectorName, JsonObject.class);
        JsonArray alternatives = required(selector, "any", groupId, selectorName + ".any", JsonArray.class);
        if (alternatives.isEmpty()) {
            throw schemaError(groupId, selectorName + ".any", "must not be empty");
        }
        List<ResourceLocation> tagIds = new ArrayList<>();
        for (int i = 0; i < alternatives.size(); i++) {
            JsonElement alternative = alternatives.get(i);
            if (!alternative.isJsonObject()) {
                throw schemaError(groupId, selectorName + ".any[" + i + "]", "must be an object");
            }
            String tagId = requiredString(
                    alternative.getAsJsonObject(), fieldName, groupId,
                    selectorName + ".any[" + i + "]." + fieldName
            );
            try {
                tagIds.add(RegistryCompat.getLocation(tagId));
            } catch (IllegalArgumentException exception) {
                throw schemaError(
                        groupId, selectorName + ".any[" + i + "]." + fieldName,
                        "must be a valid resource location: " + tagId
                );
            }
        }
        return List.copyOf(tagIds);
    }

    private static List<GlobPattern> readPatterns(JsonObject group, String selectorName, ResourceLocation groupId) {
        JsonObject match = required(group, "match", groupId, "match", JsonObject.class);
        JsonArray patterns = required(match, selectorName, groupId, "match." + selectorName, JsonArray.class);
        if (patterns.isEmpty()) {
            throw schemaError(groupId, "match." + selectorName, "must not be empty");
        }
        List<GlobPattern> result = new ArrayList<>();
        for (int i = 0; i < patterns.size(); i++) {
            JsonElement pattern = patterns.get(i);
            if (!pattern.isJsonPrimitive() || !pattern.getAsJsonPrimitive().isString()) {
                throw schemaError(groupId, "match." + selectorName + "[" + i + "]", "must be a string");
            }
            String source = pattern.getAsString();
            try {
                result.add(GlobPattern.compile(source, i));
            } catch (IllegalArgumentException exception) {
                throw schemaError(
                        groupId, "match." + selectorName + "[" + i + "]", exception.getMessage()
                );
            }
        }
        return List.copyOf(result);
    }

    private static <T extends JsonElement> T required(JsonObject parent, String field,
                                                      ResourceLocation groupId, String fieldPath,
                                                      Class<T> type) {
        JsonElement value = parent.get(field);
        if (value == null || !type.isInstance(value)) {
            throw schemaError(groupId, fieldPath, "must be a " + type.getSimpleName());
        }
        return type.cast(value);
    }

    private static String requiredString(JsonObject parent, String field,
                                         ResourceLocation groupId, String fieldPath) {
        JsonPrimitive value = required(parent, field, groupId, fieldPath, JsonPrimitive.class);
        if (!value.isString()) {
            throw schemaError(groupId, fieldPath, "must be a string");
        }
        return value.getAsString();
    }

    private static IllegalArgumentException schemaError(ResourceLocation groupId, String fieldPath, String detail) {
        return new IllegalArgumentException("Invalid Timber Frames group " + groupId + ": " + fieldPath + " " + detail);
    }

    private static void addGroupVariants(ResourceLocation groupId, GroupDefinition group,
                                         List<Variant> variants,
                                         Set<ResourceLocation> allTargetTagBlocks,
                                         Set<ResourceLocation> allInputTagItems) {
        Set<ResourceLocation> targetMembers = resolveTags(group.targetTags(), BLOCK_TAGS, BuiltInRegistries.BLOCK::containsKey);
        Set<ResourceLocation> inputMembers = new LinkedHashSet<>(
                resolveTags(group.inputTags(), ITEM_TAGS, BuiltInRegistries.ITEM::containsKey)
        );
        allTargetTagBlocks.addAll(targetMembers);
        allInputTagItems.addAll(inputMembers);
        Map<String, TargetMatch> targetsByFamily = new LinkedHashMap<>();
        List<ResourceLocation> ignoredTargets = new ArrayList<>();
        for (ResourceLocation targetId : targetMembers) {
            GlobMatch match = match(targetId, group.targetPatterns());
            if (match != null) {
                TargetMatch candidate = new TargetMatch(targetId, match.patternPriority());
                targetsByFamily.merge(match.familyKey(), candidate, RecipeGenerator::preferTarget);
            } else {
                ignoredTargets.add(targetId);
            }
        }

        Map<String, List<ResourceLocation>> inputsByFamily = new LinkedHashMap<>();
        for (ResourceLocation inputId : inputMembers) {
            GlobMatch match = match(inputId, group.inputPatterns());
            if (match != null) {
                inputsByFamily.computeIfAbsent(match.familyKey(), ignored -> new ArrayList<>())
                        .add(inputId);
            }
        }

        int added = 0;
        for (String familyKey : targetsByFamily.keySet().stream().sorted().toList()) {
            List<ResourceLocation> inputs = inputsByFamily.get(familyKey);
            if (inputs == null || inputs.isEmpty()) {
                TimberFrames.LOGGER.debug(
                        "Timber group {} has no matching inputs for family {}.", groupId, familyKey
                );
                continue;
            }

            inputs.sort(Comparator.comparing(ResourceLocation::toString));
            variants.add(new Variant(
                    groupId,
                    group.presentation(),
                    List.copyOf(inputs),
                    targetsByFamily.get(familyKey).targetId()
            ));
            added++;
        }
        TimberFrames.LOGGER.info(
                "Timber group {} resolved {} target blocks and {} input items; generated {} variants and ignored {} targets outside its match patterns.",
                groupId, targetMembers.size(), inputMembers.size(), added, ignoredTargets.size()
        );
        if (!ignoredTargets.isEmpty()) {
            TimberFrames.LOGGER.debug(
                    "Timber group {} ignored target blocks: {}", groupId, ignoredTargets
            );
        }
        if (added == 0) {
            TimberFrames.LOGGER.warn("Timber group {} has no matching registered block items.", groupId);
        }
    }

    private static TargetMatch preferTarget(TargetMatch first, TargetMatch second) {
        int priority = Integer.compare(first.patternPriority(), second.patternPriority());
        if (priority != 0) return priority < 0 ? first : second;
        return first.targetId().toString().compareTo(second.targetId().toString()) <= 0 ? first : second;
    }

    private static GlobMatch match(ResourceLocation id, List<GlobPattern> patterns) {
        for (GlobPattern pattern : patterns) {
            GlobMatch match = pattern.match(id);
            if (match != null) return match;
        }
        return null;
    }

    private static void setTimberVariants(List<TimberVariant> variants) {
        timberVariants = List.copyOf(variants);
        backgroundTextures = timberVariants.stream()
                .filter(variant -> variant.backgroundTexture() != null)
                .collect(java.util.stream.Collectors.toUnmodifiableMap(
                        TimberVariant::timberId, TimberVariant::backgroundTexture, (first, second) -> first
                ));
        variantRevision++;
    }

    private static Set<ResourceLocation> resolveTags(List<ResourceLocation> tagIds,
                                                     Map<ResourceLocation, List<String>> tags,
                                                     Predicate<ResourceLocation> isRegistered) {
        Set<ResourceLocation> resolved = new LinkedHashSet<>();
        for (ResourceLocation tagId : tagIds) {
            List<String> values = tags.get(tagId);
            if (values != null) {
                resolved.addAll(resolve(values, tags, new LinkedHashSet<>(), isRegistered));
            }
        }
        return resolved;
    }

    private static Set<ResourceLocation> resolve(List<String> values, Map<ResourceLocation, List<String>> tags, Set<ResourceLocation> resolving, Predicate<ResourceLocation> isRegistered) {
        Set<ResourceLocation> resolved = new LinkedHashSet<>();
        for (String value : values) {
            if (value.startsWith("#")) {
                ResourceLocation tagId = ResourceLocation.tryParse(value.substring(1));
                if (tagId == null || !resolving.add(tagId)) continue;
                List<String> nested = tags.get(tagId);
                if (nested != null) {
                    resolved.addAll(resolve(nested, tags, resolving, isRegistered));
                }
                resolving.remove(tagId);
            } else {
                ResourceLocation memberId = ResourceLocation.tryParse(value);
                if (memberId != null && isRegistered.test(memberId)) {
                    resolved.add(memberId);
                }
            }
        }
        return resolved;
    }

    private static ResourceLocation recipeId(ResourceLocation groupId, ResourceLocation timberId) {
        return RegistryCompat.getLocation(TimberFrames.MODID, "timber_frame_" + groupId.getNamespace() + "_" + groupId.getPath() + "_" + timberId.getNamespace() + "_" + timberId.getPath());
    }

    private static JsonObject createRecipeJson(List<ResourceLocation> ingredientIds, ResourceLocation timberId) {
        JsonObject json = new JsonObject();
        json.addProperty("type", "minecraft:crafting_shaped");
        json.addProperty("category", "building");

        JsonArray pattern = new JsonArray();
        pattern.add("SCS");
        pattern.add("CLC");
        pattern.add("SCS");
        json.add("pattern", pattern);

        JsonObject key = new JsonObject();
        JsonArray sandOptions = new JsonArray();
        sandOptions.add(itemTag("minecraft:sand"));
        sandOptions.add(itemTag("c:sands"));
        sandOptions.add(itemTag("forge:sand"));
        key.add("S", sandOptions);
        key.add("C", item("minecraft:clay"));
        JsonArray inputOptions = new JsonArray();
        ingredientIds.forEach(id -> inputOptions.add(item(id.toString())));
        key.add("L", inputOptions);
        json.add("key", key);

        JsonObject result = new JsonObject();
        result.addProperty("count", 8);
        //? if <1.21 {
        /*result.addProperty("item", TimberFrames.MODID + ":timber_frame");
        *///?} else {
        result.addProperty("id", TimberFrames.MODID + ":timber_frame");
        //?}

        //? if <1.21 {
        /*result.addProperty("nbt", "{timber_id:\"" + timberId + "\"}");
        *///?} else {
        JsonObject components = new JsonObject();
        JsonObject customData = new JsonObject();
        customData.addProperty("timber_id", timberId.toString());
        components.add("minecraft:custom_data", customData);
        result.add("components", components);
        //?}

        json.add("result", result);
        return json;
    }

    private static JsonObject item(String id) {
        JsonObject item = new JsonObject();
        item.addProperty("item", id);
        return item;
    }

    private static JsonObject itemTag(String id) {
        JsonObject tag = new JsonObject();
        tag.addProperty("tag", id);
        return tag;
    }

    private record Variant(ResourceLocation groupId, GroupPresentation presentation, List<ResourceLocation> ingredientIds, ResourceLocation timberId) {}

    public record TimberVariant(ResourceLocation timberId, List<ResourceLocation> ingredientIds, ResourceLocation nameProfile, ResourceLocation backgroundTexture) {
        public TimberVariant {
            ingredientIds = List.copyOf(ingredientIds);
        }
    }

    private record GroupDefinition(List<ResourceLocation> targetTags, List<ResourceLocation> inputTags, List<GlobPattern> targetPatterns,
                                   List<GlobPattern> inputPatterns, GroupPresentation presentation) {
    }

    private record TargetMatch(ResourceLocation targetId, int patternPriority) {}

    private record GlobMatch(String familyKey, int patternPriority) {}

    private record GlobPattern(Pattern regex, int patternPriority) {
        private static GlobPattern compile(String source, int patternPriority) {
            StringBuilder regex = new StringBuilder("^");
            boolean hasWildcard = false;
            for (int i = 0; i < source.length(); i++) {
                char character = source.charAt(i);
                if (character == '*') {
                    if (hasWildcard) {
                        throw new IllegalArgumentException(
                                "Timber Frames family glob may contain only one '*': " + source
                        );
                    }
                    hasWildcard = true;
                    regex.append("(.*)");
                } else {
                    regex.append(Pattern.quote(String.valueOf(character)));
                }
            }
            if (!hasWildcard) {
                throw new IllegalArgumentException(
                        "Timber Frames family glob must contain '*': " + source
                );
            }
            return new GlobPattern(Pattern.compile(regex.append('$').toString()), patternPriority);
        }

        private GlobMatch match(ResourceLocation id) {
            Matcher matcher = regex.matcher(id.getPath());
            return matcher.matches() ? new GlobMatch(id.getNamespace() + ":" + matcher.group(1), patternPriority) : null;
        }
    }
}
