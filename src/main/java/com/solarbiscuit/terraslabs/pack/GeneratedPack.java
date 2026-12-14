package com.solarbiscuit.terraslabs.pack;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.resources.IoSupplier;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * An in-memory pack. Its files are generated once per pack type from the registered slabs (see GeneratedContent,
 * which memoises them) and only on first use, so reading the pack's metadata costs nothing. Every open of the pack
 * (each reload or world join) shares the same immutable contents. It holds only heap byte arrays, so close() has
 * nothing to release.
 */
public final class GeneratedPack implements PackResources {
    public static final String ID = "terraslabs_generated";

    /** The generated files and their namespaces; immutable. HashMap order (stable: ResourceLocation hashes strings). */
    public record Contents(Map<ResourceLocation, byte[]> files, Set<String> namespaces) {
        static Contents of(Map<ResourceLocation, byte[]> files) {
            Set<String> namespaces = new HashSet<>();
            for (ResourceLocation id : files.keySet()) {
                namespaces.add(id.getNamespace());
            }
            return new Contents(Collections.unmodifiableMap(files), Collections.unmodifiableSet(namespaces));
        }
    }

    private final PackType type;
    private final Supplier<Contents> contents;

    public GeneratedPack(PackType type, Supplier<Contents> contents) {
        this.type = type;
        this.contents = contents;
    }

    @Nullable
    @Override
    public IoSupplier<InputStream> getRootResource(String... path) {
        return null;
    }

    @Nullable
    @Override
    public IoSupplier<InputStream> getResource(PackType packType, ResourceLocation id) {
        if (packType != type) {
            return null;
        }
        byte[] bytes = contents.get().files().get(id);
        return bytes == null ? null : () -> new ByteArrayInputStream(bytes);
    }

    @Override
    public void listResources(PackType packType, String namespace, String path, ResourceOutput output) {
        if (packType != type) {
            return;
        }
        String prefix = path.endsWith("/") ? path : path + "/";
        for (Map.Entry<ResourceLocation, byte[]> file : contents.get().files().entrySet()) {
            ResourceLocation id = file.getKey();
            if (id.getNamespace().equals(namespace) && id.getPath().startsWith(prefix)) {
                byte[] bytes = file.getValue();
                output.accept(id, () -> new ByteArrayInputStream(bytes));
            }
        }
    }

    @Override
    public Set<String> getNamespaces(PackType packType) {
        return packType == type ? contents.get().namespaces() : Set.of();
    }

    @SuppressWarnings("unchecked")
    @Nullable
    @Override
    public <T> T getMetadataSection(MetadataSectionSerializer<T> serializer) {
        if (serializer == PackMetadataSection.TYPE) {
            return (T) new PackMetadataSection(Component.literal("TerraSlabs generated slabs"), 15);
        }
        return null;
    }

    @Override
    public String packId() {
        return ID;
    }

    @Override
    public boolean isBuiltin() {
        return true;
    }

    @Override
    public boolean isHidden() {
        return true;
    }

    @Override
    public void close() {
    }
}
