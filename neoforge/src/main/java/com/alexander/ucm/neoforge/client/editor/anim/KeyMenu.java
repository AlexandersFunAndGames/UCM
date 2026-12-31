package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.VanillaSpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Menu;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.Tuple;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

final class KeyMenu {
	private static final String FIELD = "ucm.animator.rows.field.";

	private final AnimationScreen screen;
	private final TreeBuilder.Menu items = TreeBuilder.Menu.start();

	KeyMenu(AnimationScreen screen) {
		this.screen = screen;
	}

	KeyMenu key(@Nullable String bone, List<Clip.Key> row) {
		BoneKeys keys = screen.boneKeys;
		String names = keys.several() ? "ucm.animator.keys." : "ucm.animator.key.";
		items.leaf(names + "copy", keys::copy);
		paste(bone);
		List<Clip.Key> eased = keys.eased();
		if (!eased.isEmpty()) easing(keys.easing(eased), List.of(Easing.values()), keys::ease);
		items.leaf(names + "reset", keys::reset);
		items.leaf(names + "mirror", keys::mirror).leaf("ucm.animator.pose.mirror", keys::mirrorPose);
		row(row);
		items.crossLine().leaf(names + "delete", keys::delete);
		return this;
	}

	KeyMenu spot(@Nullable String bone, @Nullable Kind kind, List<Clip.Key> row) {
		BoneKeys keys = screen.boneKeys;
		if (bone == null && !row.isEmpty()) items.leaf("ucm.animator.key.add_here", screen::keyPose);
		else if (bone != null && !keys.missing(kind).isEmpty()) items.leaf("ucm.animator.key.add_here", () -> keys.add(kind));
		paste(bone);
		items.leaf("ucm.animator.pose.mirror", keys::mirrorPose);
		row(row);
		return this;
	}

	KeyMenu empty() {
		paste(null);
		return this;
	}

	private void paste(@Nullable String bone) {
		if (screen.boneKeys.canPaste()) items.leaf("ucm.animator.key.paste_here", () -> screen.boneKeys.paste(bone));
	}

	private void row(List<Clip.Key> row) {
		if (row.isEmpty()) return;
		items.leaf("ucm.animator.keys.row", () -> {
			screen.boneKeys.set(row);
			screen.refreshValues();
		});
	}

	KeyMenu entry() {
		if (screen.rows.onKey()) items.leaf("ucm.animator.rows.delete_key", screen.rows::deleteKey).crossLine();
		items.leaf("ucm.animator.rows.copy", screen.boneKeys::copy).leaf("ucm.animator.rows.cut", screen.boneKeys::cut);
		paste(null);
		items.leaf("ucm.animator.rows.duplicate", screen.rows::duplicate).crossLine().leaf("ucm.animator.rows.delete", screen.rows::delete);
		return this;
	}

	KeyMenu field(HeldField field) {
		List<String> values = field.values();
		if (values.isEmpty()) items.leaf(FIELD + "value", () -> screen.say(Component.translatable(FIELD + "value.none." + field.kind())));
		else items.branch(FIELD + "value", menu -> values.forEach(name -> menu.leaf(Component.literal(name), () -> field.use(name))));
		items.leaf(FIELD + (field.hasBlock() ? "block.edit" : "block"), field::editBlock);
		if (field.isHeld()) items.crossLine().leaf(FIELD + "back." + field.kind(), field::back);
		return this;
	}

	KeyMenu kinds() {
		for (Rows.Kind kind : Rows.Kind.values()) items.leaf("ucm.animator.rows.add." + kind.name().toLowerCase(Locale.ROOT), () -> screen.rows.add(kind));
		return this;
	}

	private void easing(@Nullable Easing current, List<Easing> choices, Consumer<Easing> pick) {
		items.branch(current == null ? IGuiTexture.EMPTY : VanillaSpriteTexture.of(KeyIcon.of(current).sprite), "ucm.animator.easing", menu -> {
			choices.stream().filter(easing -> !KeyIcon.of(easing).isCurve()).forEach(easing -> easing(menu, easing, current, pick));
			for (KeyIcon icon : KeyIcon.values()) {
				if (!icon.isCurve()) continue;
				menu.branch(icon(icon, current != null && KeyIcon.of(current) == icon), "ucm.animator.easing." + icon.name().toLowerCase(Locale.ROOT),
					curves -> choices.stream().filter(easing -> KeyIcon.of(easing) == icon).forEach(easing -> easing(curves, easing, current, pick)));
			}
		});
	}

	private static void easing(TreeBuilder.Menu menu, Easing easing, @Nullable Easing current, Consumer<Easing> pick) {
		menu.leaf(icon(KeyIcon.of(easing), easing == current), KeyIcon.label(easing), () -> pick.accept(easing));
	}

	private static IGuiTexture icon(KeyIcon icon, boolean current) {
		return VanillaSpriteTexture.of(current ? icon.picked : icon.sprite);
	}

	boolean isEmpty() {
		return items.isEmpty();
	}

	Menu<Tuple<IGuiTexture, Component>, Runnable> build() {
		Menu<Tuple<IGuiTexture, Component>, Runnable> menu = new Menu<>(items.build(), KeyMenu::item);
		menu.setHoverTextureProvider(Themes::menuHover).setOnNodeClicked(TreeBuilder.Menu::handle);
		return menu;
	}

	// ldlib stretches menu icons to 10 pixels, ours are 7
	private static UIElement item(Tuple<IGuiTexture, Component> key) {
		UIElement item = TreeBuilder.Menu.uiProvider(key);
		if (key.getA() != IGuiTexture.EMPTY) item.getChildren().getFirst().layout(l -> l.marginLeft(3).marginRight(2).width(7).height(7));
		if (key.getB().getContents() instanceof TranslatableContents name && (name.getKey().startsWith("ucm.animator.rows.add.") || name.getKey().endsWith(".mirror"))) {
			item.style(s -> s.tooltips(Component.translatable(name.getKey() + ".tooltip")));
		}
		return item;
	}
}
