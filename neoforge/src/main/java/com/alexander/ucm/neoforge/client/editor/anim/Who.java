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
import java.util.Locale;
import java.util.stream.Stream;

final class Who extends Browser {
	@Nullable
	private static EntityType<?> mob;

	private final AnimationScreen screen;
	private final PreviewPlayer player;
	private Preview preview;
	private final List<EntityType<?>> mobs;
	@Nullable
	private final EntityType<?> looked;
	private final Portraits portraits = new Portraits();

	Who(AnimationScreen screen, PreviewPlayer player) {
		super(72, 76);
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
	protected List<Category> categories() {
		return List.of(new Category("suggested", Component.translatable("ucm.animator.browser.suggested"), this::suggested),
			new Category(ALL, Component.translatable("ucm.animator.who.all"), this::everyone));
	}

	// a search also finds you
	private List<Tile> everyone() {
		Stream<Tile> every = mobs.stream().map(type -> tile(type, null));
		return (search.getText().isBlank() ? every : Stream.concat(Stream.of(yourself()), every)).toList();
	}

	private Tile yourself() {
		Component you = Component.translatable("ucm.animator.who.player");
		return new Tile("minecraft:player", you, List.of(), (you.getString() + " minecraft:player").toLowerCase(Locale.ROOT),
			mob == null, () -> portraits.of(null, () -> Minecraft.getInstance().player), () -> screen.pick(null));
	}

	private List<Tile> suggested() {
		Stream<Tile> first = Stream.of(yourself());
		if (looked != null) first = Stream.concat(first, Stream.of(tile(looked, Component.translatable("ucm.animator.who.looked"))));
		return Stream.concat(first, mobs.stream().filter(type -> type != looked && hasSomething(type)).map(type -> tile(type, null))).toList();
	}

	private Tile tile(EntityType<?> type, @Nullable Component line) {
		String id = EntityType.getKey(type).toString();
		return new Tile(id, type.getDescription(), line == null ? List.of() : List.of(line), (type.getDescription().getString() + " " + id).toLowerCase(Locale.ROOT),
			type == mob, () -> portraits.of(type, () -> PreviewMob.create(type, player.level())), () -> screen.pick(type));
	}

	@Override
	protected void frame() {
		portraits.frame();
	}

	@Override
	void hide() {
		super.hide();
		portraits.clear();
	}
}
