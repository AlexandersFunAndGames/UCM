package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.FlatView;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.lowdragmc.lowdraglib2.client.scene.WorldSceneRenderer;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Menu;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Scene;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Tuple;
import dev.vfyjxf.taffy.style.FlexDirection;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class Views {
	private static final List<FlatView> PICKED = List.of(FlatView.FRONT, FlatView.SIDE, FlatView.TOP);
	private static final float DEPTH = 100;
	static boolean bones, onion;

	private final AnimationScreen screen;
	private final ThirdPersonView view;
	private final Scene scene;
	private final Map<FlatView, Button> buttons = new LinkedHashMap<>();
	@Nullable
	private FlatView flat;
	@Nullable
	private Menu<?, ?> menu;

	Views(AnimationScreen screen, ThirdPersonView view, Scene scene) {
		this.screen = screen;
		this.view = view;
		this.scene = scene;
	}

	UIElement buttons() {
		UIElement row = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW));
		for (FlatView picked : PICKED) {
			Button button = new Button();
			button.setText(name(picked)).setOnClick(e -> look(picked));
			button.style(s -> s.tooltips(Component.translatable(name(picked) + ".tooltip")));
			button.setId("view_" + picked.name().toLowerCase(Locale.ROOT));
			buttons.put(picked, button);
			row.addChild(button);
		}
		return row;
	}

	private static String name(FlatView view) {
		return "ucm.animator.view." + view.name().toLowerCase(Locale.ROOT);
	}

	void look(FlatView picked) {
		flat = FlatView.next(flat, picked);
		scene.useOrtho(true).setCameraYawAndPitch(flat.yaw, flat.pitch);
		mark();
	}

	boolean isFlat() {
		return flat != null;
	}

	void perspective() {
		if (flat == null) return;
		flat = null;
		scene.useOrtho(false);
		mark();
	}

	private void mark() {
		buttons.forEach((picked, button) -> {
			boolean on = flat != null && PICKED.get(flat.ordinal() / 2) == picked;
			button.setText(name(on ? flat : picked));
			Themes.mark(button, on);
		});
	}

	// ldlib sizes its ortho box without the aspect ratio or any depth
	void update() {
		if (flat == null) return;
		if (scene.getRotationYaw() != flat.yaw || scene.getRotationPitch() != flat.pitch) {
			perspective();
			return;
		}
		float wide = half() * aspect();
		scene.getRenderer().setCameraOrtho(wide, wide, DEPTH);
	}

	private float half() {
		return scene.getZoom() * (float) Math.tan(Math.toRadians(scene.getRenderer().getFov() / 2));
	}

	private float aspect() {
		return scene.getContentWidth() / scene.getContentHeight();
	}

	Matrix4f projection() {
		WorldSceneRenderer renderer = scene.getRenderer();
		if (flat == null) return new Matrix4f().setPerspective((float) Math.toRadians(renderer.getFov()), aspect(), 0.1F, 1000);
		float half = half(), wide = half * aspect();
		return new Matrix4f().setOrtho(-wide, wide, -half, half, -DEPTH, DEPTH);
	}

	void zoom(float notches) {
		scene.setZoom(Mth.clamp(scene.getZoom() * (float) Math.pow(1.15, -notches), 0.3F, 100));
	}

	void menu(UIEvent event) {
		TreeBuilder.Menu items = TreeBuilder.Menu.start();
		for (FlatView picked : PICKED) items.leaf(name(FlatView.next(flat, picked)), () -> look(picked));
		items.leaf("ucm.animator.view.frame", view::frame)
			.leaf("ucm.animator.view.reset", view::reset)
			.crossLine()
			.leaf(bones ? Themes.CHECK : IGuiTexture.EMPTY, Component.translatable("ucm.animator.view.bones"), () -> bones = !bones)
			.leaf(onion ? Themes.CHECK : IGuiTexture.EMPTY, Component.translatable("ucm.animator.view.ghosts"), () -> onion = !onion)
			.leaf(RowPreview.stays ? Themes.CHECK : IGuiTexture.EMPTY, Component.translatable("ucm.animator.view.stay"), () -> {
				RowPreview.stays = !RowPreview.stays;
				screen.refreshValues();
			});
		Menu<Tuple<IGuiTexture, Component>, Runnable> built = new Menu<>(items.build(), TreeBuilder.Menu::uiProvider);
		built.setHoverTextureProvider(Themes::menuHover).setOnNodeClicked(TreeBuilder.Menu::handle).setOnClose(() -> menu = null);
		UIElement root = view.getModularUI().ui.rootElement;
		Vector2f at = root.worldToLocalLayoutOffset(new Vector2f(event.x, event.y));
		root.addChild(built.layout(l -> l.left(at.x).top(at.y)));
		menu = built;
	}

	boolean pressed(int key) {
		if (menu == null) return false;
		menu.close();
		return key == GLFW.GLFW_KEY_ESCAPE;
	}
}
