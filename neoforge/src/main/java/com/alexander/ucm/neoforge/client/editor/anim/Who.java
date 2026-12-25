package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.neoforge.EditorClient;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;

final class Who extends SearchList {
	@Nullable
	private static EntityType<?> mob;

	private final AnimationScreen screen;
	private final PreviewPlayer player;
	private Preview preview;
	private final List<EntityType<?>> mobs;
	@Nullable
	private final EntityType<?> looked;

	Who(AnimationScreen screen, PreviewPlayer player) {
		this.screen = screen;
		this.player = player;
		mobs = BuiltInRegistries.ENTITY_TYPE.stream().filter(Who::isMob)
			.<EntityType<?>>map(type -> type).sorted(Comparator.comparing(type -> type.getDescription().getString())).toList();
		Entity aimed = Minecraft.getInstance().crosshairPickEntity;
		looked = aimed != null && mobs.contains(aimed.getType()) ? aimed.getType() : null;
		button.style(s -> s.tooltips(Component.translatable("ucm.animator.who.tooltip")));
		button.layout(l -> l.widthPercent(100));
		layout(l -> l.width(84).minWidth(48).flexShrink(20)).addChild(button);
		become(mob);
	}

	static boolean isMob(EntityType<?> type) {
		return type != EntityType.PLAYER && DefaultAttributes.hasSupplier(type);
	}

	@Nullable
	static EntityType<?> of(ResourceLocation file) {
		return BuiltInRegistries.ENTITY_TYPE.stream().filter(type -> isMob(type) && file.getPath().equals("animations/" + EntityType.getKey(type).getPath()))
			.findFirst().orElse(null);
	}

	void become(@Nullable EntityType<?> picked) {
		mob = picked;
		if (picked == null) player.stand();
		preview = picked == null ? player : new PreviewMob(picked, player.level(), screen.drafts);
		name(picked == null ? Component.translatable("ucm.animator.who.player") : picked.getDescription());
	}

	@Nullable
	EntityType<?> mob() {
		return mob;
	}

	Preview preview() {
		return preview;
	}

	@Nullable
	ResourceLocation file() {
		return mob == null ? null : Drafts.inPack("animations/" + EntityType.getKey(mob).getPath());
	}

	private boolean hasSomething(EntityType<?> type) {
		return EditorClient.mobAttacks.stream().anyMatch(attack -> attack.types().contains(type)) || screen.drafts.hasOwn(type);
	}

	@Override
	protected void fill() {
		Component you = Component.translatable("ucm.animator.who.player");
		if (matches(you.getString())) row(you, "minecraft:player", mob == null, 2, () -> screen.pick(null));
		if (looked != null) rows("ucm.animator.who.looked", Stream.of(looked));
		Predicate<EntityType<?>> animated = this::hasSomething;
		rows("ucm.animator.who.animated", mobs.stream().filter(type -> type != looked).filter(animated));
		rows("ucm.animator.who.others", mobs.stream().filter(type -> type != looked).filter(animated.negate()));
	}

	private void rows(String group, Stream<EntityType<?>> types) {
		List<EntityType<?>> shown = types.filter(type -> matches(type.getDescription().getString() + " " + EntityType.getKey(type))).toList();
		if (shown.isEmpty()) return;
		header(Component.translatable(group));
		for (EntityType<?> type : shown) row(type.getDescription(), EntityType.getKey(type).toString(), type == mob, 8, () -> screen.pick(type));
	}
}
