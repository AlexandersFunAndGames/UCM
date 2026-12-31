package com.alexander.ucm.neoforge.client.editor;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.utils.UIElementProvider;
import org.joml.Vector2f;

public class Dropdown<T> extends Selector<T> {
	// 0 keeps the list as wide as the head
	public float listWidth;

	public Dropdown() {
		// the border already covers 2 px of it
		listView.layout(l -> l.paddingHorizontal(4));
		scrollerView.viewPort.layout(l -> l.paddingHorizontal(4));
	}

	// long names roll inside the box instead of drawing past it
	@Override
	public Selector<T> setCandidateUIProvider(UIElementProvider<T> provider) {
		return super.setCandidateUIProvider(value -> {
			UIElement ui = provider.apply(value);
			if (ui instanceof TextElement text) Themes.roll(text);
			return ui;
		});
	}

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
		if (listWidth > 0) {
			float width = Math.min(listWidth, getModularUI().ui.rootElement.getSizeWidth());
			dialog.layout(l -> l.minWidth(width));
		}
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
