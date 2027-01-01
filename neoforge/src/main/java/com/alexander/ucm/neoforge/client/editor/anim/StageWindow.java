package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.EditorKeys;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.alexander.ucm.neoforge.client.editor.EditorWindow;
import com.alexander.ucm.neoforge.client.editor.OwnWindow;
import com.lowdragmc.lowdraglib2.client.window.OsWindowEvent;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

final class StageWindow extends OwnWindow {
	final UIElement root;
	private AnimationScreen screen;
	private Stage stage;

	StageWindow() {
		super(ModularUI.of(UI.of(new UIElement())), Component.translatable("ucm.animator.window").getString(), UCMClientConfig.PREVIEW_WINDOW_BOUNDS);
		getModularUI().getTaffyTree().enableRounding();
		root = getModularUI().ui.rootElement;
		root.addClasses("panel_bg", "ucm_editor").layout(l -> l.widthPercent(100).heightPercent(100));
	}

	void attach(AnimationScreen screen, Stage stage) {
		this.screen = screen;
		this.stage = stage;
		setStyleSource(screen.getModularUI());
	}

	@Override
	public void onDestroyed() {
		stage.firstPerson.release();
		screen.press.letGo();
		stage.comeBack();
		if (focused) screen.raise();
		super.onDestroyed();
	}

	@Override
	protected ModularUI shown() {
		return getModularUI();
	}

	@Override
	protected GuiEventListener target() {
		return getModularUI().getWidget();
	}

	@Override
	protected void clicked(int button) {
		if (button > GLFW.GLFW_MOUSE_BUTTON_MIDDLE && screen.shortcut(getModularUI(), EditorKeys.mouse(button), 0)) return;
		screen.press.down(getModularUI(), button);
		super.clicked(button);
	}

	@Override
	protected void released(int button) {
		super.released(button);
		screen.press.up(button);
	}

	@Override
	protected void pressed(OsWindowEvent.Key key) {
		if (!screen.shortcut(getModularUI(), key.key(), key.scancode())) super.pressed(key);
	}

	@Override
	protected void draw(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		// playback advances on draw, do it here while minimized
		if (EditorWindow.minimized(screen)) screen.frame();
		graphics.fill(0, 0, surface().guiScaledWidth(), surface().guiScaledHeight(), EditorTheme.current().back);
		getModularUI().getWidget().render(graphics, mouseX, mouseY, partialTick, surface());
	}
}
