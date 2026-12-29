package com.alexander.ucm.neoforge.client.editor;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import org.joml.Vector2f;

public class Dropdown<T> extends Selector<T> {
	// LSS selectors match by element name
	@Override
	public String name() {
		return "selector";
	}

	// setActive alone still opens the list
	@Override
	protected void onMouseDown(UIEvent event) {
		if (isActive()) super.onMouseDown(event);
	}

	@Override
	protected void updateDialogPosition() {
		super.updateDialogPosition();
		fit(dialog, this);
	}

	// LDLib2's adaptPositionToScreen keeps moving a list that doesn't fit
	static void fit(UIElement list, UIElement head) {
		UIElement root = list.getModularUI().ui.rootElement;
		Vector2f bottomLeft = new Vector2f(head.getPositionX(), head.getPositionY() + head.getSizeHeight());
		Vector2f under = root.worldToLocalLayoutOffset(head.localToWorld(bottomLeft));
		float height = list.getSizeHeight();
		float top = under.y + height > root.getSizeHeight() ? Math.max(0, under.y - head.getSizeHeight() - height) : under.y;
		list.layout(l -> l.left(Math.min(under.x, root.getSizeWidth() - list.getSizeWidth())).top(top));
	}
}
