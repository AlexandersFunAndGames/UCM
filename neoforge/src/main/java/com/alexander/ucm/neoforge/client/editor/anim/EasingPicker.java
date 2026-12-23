package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Easing;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import org.joml.Vector2f;

final class EasingPicker extends Selector<Easing> {
	private static final int WIDTH = 130;

	EasingPicker() {
		selectorStyle(s -> s.scrollerViewHeight(130));
	}

	@Override
	public String name() {
		return "selector";
	}

	@Override
	protected void updateDialogPosition() {
		super.updateDialogPosition();
		UIElement root = getModularUI().ui.rootElement;
		Vector2f corner = root.worldToLocalLayoutOffset(localToWorld(new Vector2f(getPositionX() + getSizeWidth() - WIDTH, getPositionY() + getSizeHeight())));
		dialog.layout(l -> l.left(corner.x).width(WIDTH));
		float edges = dialog.getSizeHeight() - scrollerView.getSizeHeight();
		scrollerView.layout(l -> l.height(Math.clamp(root.getSizeHeight() - corner.y - edges, 30, getSelectorStyle().scrollerViewHeight())));
	}
}
