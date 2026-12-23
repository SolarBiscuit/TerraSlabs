package com.solarbiscuit.terraslabs.mixin;

import net.minecraftforge.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;

import java.io.IOException;
import java.util.List;
import java.util.Set;

public final class TerraSlabsMixinPlugin implements IMixinConfigPlugin {
    private static final List<String> SODIUM_FORKS = List.of("xenon", "embeddium", "rubidium");

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.contains(".compat.Sodium")) {
            LoadingModList mods = LoadingModList.get();
            return mods != null && SODIUM_FORKS.stream().anyMatch(id -> mods.getModFileById(id) != null)
                    && (!mixinClassName.endsWith("ContextMixin") || hasMethod(targetClassName, "localSlice"));
        }
        if (mixinClassName.contains(".compat.AlternateCurrent")) {
            LoadingModList mods = LoadingModList.get();
            return mods != null && mods.getModFileById("alternate_current") != null;
        }
        if (mixinClassName.endsWith(".compat.JadeRayTracingMixin")) {
            LoadingModList mods = LoadingModList.get();
            return mods != null && mods.getModFileById("jade") != null;
        }
        return true;
    }

    private static boolean hasMethod(String className, String method) {
        try {
            return MixinService.getService().getBytecodeProvider().getClassNode(className).methods.stream().anyMatch(m -> m.name.equals(method));
        } catch (ClassNotFoundException | IOException e) {
            return false;
        }
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
