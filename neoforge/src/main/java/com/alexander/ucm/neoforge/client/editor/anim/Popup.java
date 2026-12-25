package com.alexander.ucm.neoforge.client.editor.anim;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import dev.vfyjxf.taffy.style.TaffyPosition;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;

public abstract class Popup extends UIElement {
	@Nullable
	private static Popup open;

	protected final Button button = new Button();
	protected final UIElement list = new UIElement();

	Popup() {
		open = null;
		button.setOnClick(e -> {
			if (isOpen()) hide();
			else show();
		});
		list.addClass("__selector_dialog__");
		list.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).gapAll(3).paddingAll(3)).style(s -> s.zIndex(2));
		list.stopInteractionEventsPropagation();
	}

	boolean isOpen() {
		return list.getParent() != null;
	}

	@Nullable
	public static Popup open() {
		return open;
	}

	public void show() {
		close();
		open = this;
		place();
		getModularUI().ui.rootElement.addChild(list);
	}

	protected abstract void place();

	@Override
	public void screenTick() {
		super.screenTick();
		if (isOpen()) place();
	}

	public static void close() {
		if (open != null) open.hide();
	}

	// losing focus doesn't cover clicks in the other window
	void clickedElsewhere(@Nullable UIElement on) {
		hide();
	}

	public boolean pressed(int key) {
		if (key != GLFW.GLFW_KEY_ESCAPE) return false;
		hide();
		return true;
	}

	void hide() {
		if (!isOpen()) return;
		// clearing focus can call hide() again
		if (list.isChildFocused()) list.getModularUI().clearFocus();
		if (isOpen()) list.getParent().removeChild(list);
		if (open == this) open = null;
	}
}
