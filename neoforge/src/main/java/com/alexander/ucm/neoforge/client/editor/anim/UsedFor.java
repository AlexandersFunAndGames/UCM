package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Animation.Original;
import com.alexander.ucm.neoforge.client.anim.MobInputs;
import com.alexander.ucm.neoforge.client.anim.RecordedAnimations;
import com.alexander.ucm.neoforge.client.editor.Dropdown;
import com.google.gson.JsonObject;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

public enum UsedFor {
	PLAY(""), WALKING(MobInputs.WALK), STANDING(MobInputs.IDLE);

	private final String replaced;

	UsedFor(String replaced) {
		this.replaced = replaced;
	}

	public static Selector<UsedFor> selector() {
		Selector<UsedFor> selector = new Dropdown<UsedFor>().setCandidates(List.of(values()));
		selector.setCandidateUIProvider(use -> new Label().setText((use == null ? PLAY : use).key()));
		selector.setSelected(PLAY, false);
		selector.style(s -> s.tooltips(Component.translatable("ucm.animator.used_for.tooltip")));
		selector.setId("used_for");
		return selector;
	}

	private String key() {
		return "ucm.animator.used_for." + name().toLowerCase(Locale.ROOT);
	}

	Original original(EntityType<?> mob) {
		return new Original(EntityType.getKey(mob), replaced);
	}

	// why the mob can't have a new one, null when it can
	@Nullable
	public Component refused(EntityType<?> mob, Stream<Animation> animations) {
		if (this == PLAY) return null;
		Entity entity = PreviewMob.create(mob, Minecraft.getInstance().level);
		List<Original> moves = entity == null ? List.of() : RecordedAnimations.originals(entity);
		// standing needs no motion of its own, walking goes by the mob's steps
		if (this == WALKING ? !moves.contains(original(mob)) : moves.isEmpty())
			return Component.translatable(key() + ".refused", mob.getDescription());
		Animation taken = Animation.replacement(animations, original(mob));
		return taken == null ? null : Component.translatable("ucm.animator.used_for.taken", mob.getDescription(), taken.id().getPath());
	}

	// one round of the mob's own walk, so keys line up with its legs
	float length(EntityType<?> mob) {
		if (this == STANDING) return 2;
		Entity entity = PreviewMob.create(mob, Minecraft.getInstance().level);
		JsonObject walk = RecordedAnimations.json(entity, replaced);
		return walk == null ? 1 : walk.get("animation_length").getAsFloat();
	}
}
