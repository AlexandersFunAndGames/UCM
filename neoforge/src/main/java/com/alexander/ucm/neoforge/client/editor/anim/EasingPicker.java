package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.neoforge.client.editor.Dropdown;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import org.joml.Vector2f;

final class EasingPicker extends Dropdown<Easing> {
	private static final int WIDTH = 130;

	EasingPicker() {
		selectorStyle(s -> s.scrollerViewHeight(130));
	}

	@Override
	protected void updateDialogPosition() {
		super.updateDialogPosition();
		UIElement root = dialog.getModularUI().ui.rootElement;
		Vector2f below = new Vector2f(getPositionX() + getSizeWidth() - WIDTH, getPositionY() + getSizeHeight());
		Vector2f corner = root.worldToLocalLayoutOffset(localToWorld(below));
		dialog.layout(l -> l.left(corner.x).width(WIDTH));
		float room = Math.max(root.getSizeHeight() - corner.y, corner.y - getSizeHeight());
		float edges = dialog.getSizeHeight() - scrollerView.getSizeHeight();
		scrollerView.layout(l -> l.height(Math.clamp(room - edges, 30, getSelectorStyle().scrollerViewHeight())));
	}
}
