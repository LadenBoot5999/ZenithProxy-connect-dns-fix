package dev.zenithproxy.connectdnsfix.mixin;

import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * Selects the ConnectScreen mixin that matches the running Minecraft version.
 *
 * <p>1.21.x runs under intermediary class names and uses {@link ConnectScreenThreadMixin}
 * ({@code net.minecraft.class_412$1}); 26.4+ runs under official names and uses
 * {@link ConnectScreenThreadMixin264} ({@code net.minecraft.client.gui.screens.ConnectScreen$1}).
 * Applying both would make the missing target fail the mixin config, so only the matching one is
 * enabled here.
 */
public class VersionMixinPlugin implements IMixinConfigPlugin {
    private boolean modernMappings;

    @Override
    public void onLoad(String mixinPackage) {
        String version = FabricLoader.getInstance()
                .getModContainer("minecraft")
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("");
        modernMappings = !version.isEmpty() && !version.startsWith("1.");
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        boolean modernMixin = mixinClassName.endsWith("ConnectScreenThreadMixin264");
        return modernMixin == modernMappings;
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