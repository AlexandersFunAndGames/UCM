package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.FlatView;
import com.alexander.ucm.neoforge.client.editor.ButtonMenu;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.lowdragmc.lowdraglib2.client.scene.WorldSceneRenderer;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Menu;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Scene;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Tuple;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;

final class Views {
	private static final List<FlatView> PICKED = List.of(FlatView.FRONT, FlatView.SIDE, FlatView.TOP);
	private static final float DEPTH = 100;
	static boolean bones, onion;

	private final AnimationScreen screen;
	private final ThirdPersonView view;
	private final Scene scene;
	@Nullable
	private FlatView flat;
	@Nullable
	private Menu<?, ?> menu;

	Views(AnimationScreen screen, ThirdPersonView view, Scene scene) {
		this.screen = screen;
		this.view = view;
		this.scene = scene;
	}

	static String name(FlatView view) {
		return "ucm.animator.view." + view.name().toLowerCase(Locale.ROOT);
	}

	void look(FlatView picked) {
		show(next(picked));
	}

	FlatView next(FlatView picked) {
		return FlatView.next(flat, picked);
	}

	void show(FlatView picked) {
		flat = picked;
		scene.useOrtho(true).setCameraYawAndPitch(flat.yaw, flat.pitch);
	}

	void orbit(float x, float y) {
		perspective();
		scene.setCameraYawAndPitch((scene.getRotationYaw() + x + 360) % 360, Mth.clamp(scene.getRotationPitch() + y, -89.9F, 89.9F));
	}

	Vector3f facing() {
		return FlatView.facing(scene.getRotationYaw(), scene.getRotationPitch());
	}

	boolean isFlat() {
		return flat != null;
	}

	void perspective() {
		if (flat == null) return;
		flat = null;
		scene.useOrtho(false);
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
		for (FlatView picked : PICKED) items.leaf(name(next(picked)), () -> look(picked));
		items.leaf("ucm.animator.view.frame", view::frame)
			.leaf("ucm.animator.view.reset", view::reset)
			.crossLine()
			.leaf(bones ? Themes.CHECK : IGuiTexture.EMPTY, Component.translatable("ucm.animator.view.bones"), () -> bones = !bones)
			.leaf(onion ? Themes.CHECK : IGuiTexture.EMPTY, Component.translatable("ucm.animator.view.ghosts"), () -> onion = !onion)
			.leaf(RowPreview.stays ? Themes.CHECK : IGuiTexture.EMPTY, Component.translatable("ucm.animator.view.stay"), () -> {
				RowPreview.stays = !RowPreview.stays;
				screen.refreshValues();
			});
		open(items, new Vector2f(event.x, event.y));
	}

	Menu<Tuple<IGuiTexture, Component>, Runnable> open(TreeBuilder.Menu items, Vector2f spot) {
		ButtonMenu built = new ButtonMenu(items, TreeBuilder.Menu::uiProvider, ButtonMenu.pressed(view.getModularUI()));
		built.setHoverTextureProvider(Themes::menuHover).setOnNodeClicked(TreeBuilder.Menu::handle).setOnClose(() -> menu = null);
		UIElement root = view.getModularUI().ui.rootElement;
		Vector2f at = root.worldToLocalLayoutOffset(spot);
		built.layout(l -> l.left(at.x).top(at.y));
		if (built.show(root)) menu = built;
		return built;
	}

	boolean menuOpen() {
		return menu != null;
	}

	boolean pressed(int key) {
		if (menu == null) return false;
		menu.close();
		return key == GLFW.GLFW_KEY_ESCAPE;
	}
}
