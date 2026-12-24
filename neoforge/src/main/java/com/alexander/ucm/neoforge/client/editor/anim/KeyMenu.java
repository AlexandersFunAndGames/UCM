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
import net.minecraft.util.Tuple;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

final class KeyMenu {
	private final AnimationScreen screen;
	private final TreeBuilder.Menu items = TreeBuilder.Menu.start();

	KeyMenu(AnimationScreen screen) {
		this.screen = screen;
	}

	KeyMenu key(@Nullable String bone, List<Clip.Key> row) {
		BoneKeys keys = screen.boneKeys();
		String names = keys.several() ? "ucm.animator.keys." : "ucm.animator.key.";
		items.leaf(names + "copy", keys::copy);
		paste(bone);
		List<Clip.Key> eased = keys.eased();
		if (!eased.isEmpty()) easing(keys.easing(eased), List.of(Easing.values()), keys::ease);
		items.leaf(names + "reset", keys::reset);
		row(row);
		items.crossLine().leaf(names + "delete", keys::delete);
		return this;
	}

	KeyMenu spot(@Nullable String bone, @Nullable Kind kind, List<Clip.Key> row) {
		BoneKeys keys = screen.boneKeys();
		if (bone == null && !row.isEmpty()) items.leaf("ucm.animator.key.add_here", screen::keyPose);
		else if (bone != null && !keys.missing(kind).isEmpty()) items.leaf("ucm.animator.key.add_here", () -> keys.add(kind));
		paste(bone);
		row(row);
		return this;
	}

	private void paste(@Nullable String bone) {
		if (screen.boneKeys().canPaste()) items.leaf("ucm.animator.key.paste_here", () -> screen.boneKeys().paste(bone));
	}

	private void row(List<Clip.Key> row) {
		if (row.isEmpty()) return;
		items.leaf("ucm.animator.keys.row", () -> {
			screen.boneKeys().set(row);
			screen.refreshValues();
		});
	}

	KeyMenu hit() {
		HitKeys keys = screen.hitKeys();
		if (keys.onKey()) items.leaf("ucm.animator.key.delete", keys::delete);
		else if (keys.canKey()) items.leaf("ucm.animator.key.add_here", keys::add);
		return this;
	}

	KeyMenu movement() {
		MoveKeys keys = screen.moveKeys();
		if (keys.onKey()) {
			easing(keys.current().easing(), MoveKeys.EASINGS, keys::ease);
			items.crossLine().leaf("ucm.animator.key.delete", keys::delete);
		} else if (keys.current() == null) {
			items.leaf(keys.list().isEmpty() ? "ucm.animator.move.use_keys" : "ucm.animator.key.add_here", keys::add);
		}
		return this;
	}

	KeyMenu entry() {
		if (screen.rows.onKey()) items.leaf("ucm.animator.rows.delete_key", screen.rows::deleteKey).crossLine();
		items.leaf("ucm.animator.rows.duplicate", screen.rows::duplicate).crossLine().leaf("ucm.animator.rows.delete", screen.rows::delete);
		return this;
	}

	KeyMenu kinds() {
		for (Rows.Kind kind : Rows.Kind.values()) items.leaf("ucm.animator.rows.add." + kind.name().toLowerCase(Locale.ROOT), () -> screen.rows.add(kind));
		return this;
	}

	private void easing(@Nullable Easing now, List<Easing> choices, Consumer<Easing> pick) {
		items.branch(now == null ? IGuiTexture.EMPTY : VanillaSpriteTexture.of(KeyIcon.of(now).sprite), "ucm.animator.easing", menu -> {
			choices.stream().filter(easing -> !KeyIcon.of(easing).isCurve()).forEach(easing -> easing(menu, easing, now, pick));
			for (KeyIcon icon : KeyIcon.values()) {
				if (!icon.isCurve()) continue;
				menu.branch(icon(icon, now != null && KeyIcon.of(now) == icon), "ucm.animator.easing." + icon.name().toLowerCase(Locale.ROOT),
					curves -> choices.stream().filter(easing -> KeyIcon.of(easing) == icon).forEach(easing -> easing(curves, easing, now, pick)));
			}
		});
	}

	private static void easing(TreeBuilder.Menu menu, Easing easing, @Nullable Easing now, Consumer<Easing> pick) {
		menu.leaf(icon(KeyIcon.of(easing), easing == now), KeyIcon.label(easing), () -> pick.accept(easing));
	}

	private static IGuiTexture icon(KeyIcon icon, boolean now) {
		return VanillaSpriteTexture.of(now ? icon.picked : icon.sprite);
	}

	boolean isEmpty() {
		return items.isEmpty();
	}

	Menu<Tuple<IGuiTexture, Component>, Runnable> build() {
		Menu<Tuple<IGuiTexture, Component>, Runnable> menu = new Menu<>(items.build(), KeyMenu::item);
		menu.setHoverTextureProvider(Themes::menuHover).setOnNodeClicked(TreeBuilder.Menu::handle);
		return menu;
	}

	private static UIElement item(Tuple<IGuiTexture, Component> key) {
		UIElement item = TreeBuilder.Menu.uiProvider(key);
		if (key.getA() != IGuiTexture.EMPTY) item.getChildren().getFirst().layout(l -> l.marginLeft(3).marginRight(2).width(7).height(7));
		return item;
	}
}
