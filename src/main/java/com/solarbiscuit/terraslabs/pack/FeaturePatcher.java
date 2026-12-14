package com.solarbiscuit.terraslabs.pack;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.solarbiscuit.terraslabs.TerraSlabs;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.forgespi.language.IModFileInfo;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Some decoration features only place on a sturdy top face, which a slab doesn't have. For the mods listed here, every
 * "has_sturdy_face up" placement check is widened to also accept the slabs worldgen makes; the decoration is then
 * drawn on the slab by the slab support layer. The patched copies are served by the generated pack, which overrides
 * the mods' own files.
 */
final class FeaturePatcher {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final List<String> MODS = List.of("realmrpg_skeletons");
    private static final List<String> FOLDERS = List.of("configured_feature", "placed_feature");

    private FeaturePatcher() {
    }

    static void patch(Map<ResourceLocation, byte[]> files) {
        for (String modId : MODS) {
            IModFileInfo info = ModList.get().getModFileById(modId);
            if (info == null) {
                continue;
            }
            for (String folder : FOLDERS) {
                Path root = info.getFile().findResource("data", modId, "worldgen", folder);
                if (!Files.isDirectory(root)) {
                    continue;
                }
                try (Stream<Path> paths = Files.walk(root)) {
                    for (Path file : (Iterable<Path>) paths.filter(f -> f.toString().endsWith(".json"))::iterator) {
                        JsonElement json;
                        try (Reader reader = Files.newBufferedReader(file)) {
                            json = JsonParser.parseReader(reader);
                        }
                        if (widen(json)) {
                            String relative = root.relativize(file).toString().replace('\\', '/');
                            GeneratedContent.put(files, modId, "worldgen/" + folder + "/" + relative, json.toString());
                        }
                    }
                } catch (IOException | RuntimeException e) {
                    LOGGER.warn("TerraSlabs: could not patch {} {} features", modId, folder, e);
                }
            }
        }
    }

    /** Replaces each upward has_sturdy_face predicate with any_of(it, "is a worldgen slab") in place. */
    private static boolean widen(JsonElement element) {
        boolean changed = false;
        if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            for (int i = 0; i < array.size(); i++) {
                JsonElement child = array.get(i);
                if (isSturdyUp(child)) {
                    array.set(i, widened(child.getAsJsonObject()));
                    changed = true;
                } else {
                    changed |= widen(child);
                }
            }
        } else if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                if (isSturdyUp(entry.getValue())) {
                    entry.setValue(widened(entry.getValue().getAsJsonObject()));
                    changed = true;
                } else {
                    changed |= widen(entry.getValue());
                }
            }
        }
        return changed;
    }

    private static boolean isSturdyUp(JsonElement element) {
        if (!element.isJsonObject()) {
            return false;
        }
        JsonObject o = element.getAsJsonObject();
        return o.has("type") && "minecraft:has_sturdy_face".equals(o.get("type").getAsString())
                && o.has("direction") && "up".equals(o.get("direction").getAsString());
    }

    private static JsonObject widened(JsonObject sturdy) {
        JsonObject slab = new JsonObject();
        slab.addProperty("type", "minecraft:matching_block_tag");
        slab.addProperty("tag", TerraSlabs.MOD_ID + ":decoration_surfaces");
        if (sturdy.has("offset")) {
            slab.add("offset", sturdy.get("offset").deepCopy());
        }
        JsonArray predicates = new JsonArray();
        predicates.add(sturdy);
        predicates.add(slab);
        JsonObject anyOf = new JsonObject();
        anyOf.addProperty("type", "minecraft:any_of");
        anyOf.add("predicates", predicates);
        return anyOf;
    }
}
