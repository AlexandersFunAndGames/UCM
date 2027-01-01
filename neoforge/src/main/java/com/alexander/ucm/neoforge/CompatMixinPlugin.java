package com.alexander.ucm.neoforge;

import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Map;
import java.util.Set;

public final class CompatMixinPlugin implements IMixinConfigPlugin {
	private static final Map<String, String> MODS = Map.of("com.alexander.ucm.mixin.ldlib", "ldlib2", "com.alexander.ucm.mixin.geckolib", "geckolib",
		"com.alexander.ucm.mixin.azurelib", "azurelib", "com.alexander.ucm.mixin.dummmmmmy", "dummmmmmy",
		"com.alexander.ucm.mixin.emf", "entity_model_features", "com.alexander.ucm.mixin.playeranimator", "playeranimator",
		"com.alexander.ucm.mixin.player_animation_library", "player_animation_library", "com.alexander.ucm.mixin.irons_artifice", "irons_artifice");
	private static final Map<String, String> BOXES = Map.of("com.github.alexthe666.citadel", "citadel", "com.github.L_Ender.lionfishapi", "lionfishapi",
		"com.ilexiconn.llibrary", "mowziesmobs");
	private String mod;

	@Override
	public void onLoad(String mixinPackage) {
		mod = MODS.get(mixinPackage);
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		if (mod != null) return isThere(mod);
		return BOXES.entrySet().stream().anyMatch(box -> targetClassName.startsWith(box.getKey()) && isThere(box.getValue()));
	}

	private static boolean isThere(String mod) {
		return LoadingModList.get().getModFileById(mod) != null;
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
