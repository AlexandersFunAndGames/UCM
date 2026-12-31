package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.neoforge.client.editor.anim.TargetPreview.Pick;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

// has no button of its own, the target panel opens it
final class TargetBrowser extends Browser {
	private final TargetPreview target;
	private final Portraits portraits = new Portraits();
	private final List<Pick> mobs = BuiltInRegistries.ENTITY_TYPE.stream().filter(Who::isMob).map(type -> new Pick(type, false))
		.sorted(Comparator.comparing(pick -> pick.name().getString())).toList();

	TargetBrowser(TargetPreview target) {
		super(72, 76);
		this.target = target;
	}

	@Override
	protected List<Category> categories() {
		return List.of(new Category("suggested", Component.translatable("ucm.animator.browser.suggested"), this::suggested),
			new Category(ALL, Component.translatable("ucm.animator.who.all"), () -> Stream.concat(usual(), mobs.stream().map(this::tile)).toList()));
	}

	private Stream<Tile> usual() {
		return Stream.of(tile(null), tile(new Pick(EntityType.ZOMBIE, true)));
	}

	private List<Tile> suggested() {
		Entity aimed = Minecraft.getInstance().crosshairPickEntity;
		Stream<EntityType<?>> looked = aimed != null && Who.isMob(aimed.getType()) ? Stream.of(aimed.getType()) : Stream.empty();
		return Stream.concat(usual(), Stream.concat(looked, Stream.of(EntityType.ZOMBIE, EntityType.SPIDER, EntityType.ENDERMAN, EntityType.PIG,
			EntityType.IRON_GOLEM, EntityType.RAVAGER)).distinct().map(type -> tile(new Pick(type, false)))).toList();
	}

	private Tile tile(@Nullable Pick pick) {
		Component name = pick == null ? Component.translatable("ucm.animator.target.none") : pick.name();
		String id = pick == null ? "none" : EntityType.getKey(pick.type()).toString();
		return new Tile(id, name, List.of(), (name.getString() + " " + id).toLowerCase(Locale.ROOT), pick == null ? TargetPreview.picked == null : pick.equals(TargetPreview.picked),
			() -> pick == null ? new UIElement() : portraits.of(pick, () -> TargetPreview.create(pick, Minecraft.getInstance().level)), () -> target.pick(pick));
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
