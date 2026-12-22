package com.alexander.ucm.neoforge.client.editor.anim;

import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Consumer;

final class EffectPicker extends SearchList {
	private final List<ResourceLocation> ids;
	private final String empty;
	private final Consumer<ResourceLocation> pick;
	@Nullable
	private ResourceLocation current;

	private EffectPicker(List<ResourceLocation> ids, String empty, String tooltip, Consumer<ResourceLocation> pick) {
		this.ids = ids;
		this.empty = empty;
		this.pick = pick;
		button.style(s -> s.tooltips(Component.translatable(tooltip)));
		button.layout(l -> l.widthPercent(100));
		layout(l -> l.flex(1).minWidth(0)).addChild(button);
	}

	static EffectPicker sounds(String empty, String tooltip, Consumer<ResourceLocation> pick) {
		return new EffectPicker(BuiltInRegistries.SOUND_EVENT.keySet().stream().sorted().toList(), empty, tooltip, pick);
	}

	static EffectPicker particles(String empty, String tooltip, Consumer<ResourceLocation> pick) {
		return new EffectPicker(BuiltInRegistries.PARTICLE_TYPE.keySet().stream().filter(id -> BuiltInRegistries.PARTICLE_TYPE.get(id) instanceof SimpleParticleType).sorted().toList(), empty, tooltip, pick);
	}

	void current(@Nullable ResourceLocation id) {
		current = id;
		name(id == null ? Component.translatable(empty) : Component.literal(shortName(id)));
	}

	@Override
	protected void fill() {
		Component none = Component.translatable(empty);
		if (matches(none.getString())) row(none, none.getString(), current == null, 2, () -> pick.accept(null));
		List<ResourceLocation> found = ids.stream().filter(id -> matches(id.toString())).toList();
		found.stream().limit(MOST).forEach(id -> row(Component.literal(shortName(id)), id.toString(), id.equals(current), 2, () -> pick.accept(id)));
		if (found.size() > MOST) note("ucm.animator.search.more");
		String typed = search.getText().trim();
		ResourceLocation own = ResourceLocation.tryParse(typed);
		if (found.isEmpty() && own != null && typed.indexOf(':') > 0) row(Component.literal(typed), typed, false, 2, () -> pick.accept(own));
	}

	private static String shortName(ResourceLocation id) {
		return id.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE) ? id.getPath() : id.toString();
	}
}
