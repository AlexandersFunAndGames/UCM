package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class PlayAlong {
	final Label count = new Label();
	private final AnimationScreen screen;
	private final Set<ResourceLocation> on = new LinkedHashSet<>();

	PlayAlong(AnimationScreen screen) {
		this.screen = screen;
		count.textStyle(s -> s.adaptiveWidth(true)).layout(l -> l.flexShrink(0));
	}

	boolean has(ResourceLocation id) {
		return on.contains(id);
	}

	void flip(ResourceLocation id) {
		if (on.remove(id)) return;
		if (screen.drafts.clip(id) == null) screen.say(Component.translatable("ucm.animator.along.refused", screen.drafts.original(id).refused()));
		else on.add(id);
	}

	void take(PlayAlong from) {
		on.addAll(from.on);
	}

	void refresh(List<Entry> entries) {
		Entry open = screen.entry();
		on.removeIf(id -> open != null && open.id().equals(id) || entries.stream().noneMatch(entry -> entry.id().equals(id)));
		List<Component> names = new ArrayList<>(List.of(Component.translatable("ucm.animator.along.playing")));
		for (ResourceLocation id : on)
			entries.stream().filter(entry -> entry.id().equals(id)).findFirst().ifPresent(entry -> names.add(entry.title()));
		count.setText(Component.translatable("ucm.animator.along.count", on.size()));
		count.style(s -> s.tooltips(names.toArray(Component[]::new))).setDisplay(!on.isEmpty());
	}

	List<Animation> playing(float seconds) {
		List<Animation> playing = new ArrayList<>();
		for (ResourceLocation id : on) {
			Animation animation = screen.drafts.posed(screen.drafts.clip(id).animation());
			boolean once = animation.loop() == Animation.Loop.ONCE;
			if (once && seconds > animation.length()) continue;
			playing.add(once ? animation.hold() : animation);
		}
		return playing;
	}
}
