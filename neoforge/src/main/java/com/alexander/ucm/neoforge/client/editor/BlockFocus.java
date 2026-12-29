package com.alexander.ucm.neoforge.client.editor;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

record BlockFocus(BlockView view) {
	// committing on blur can rebuild while the click still moves focus, the clicked field has to get it back
	void commit(TextField left, @Nullable UIElement clicked) {
		List<TextField> before = fields();
		int at = before.indexOf(clicked);
		view.flush();
		if (at < 0) return;
		BlockView.later(() -> {
			List<TextField> now = fields();
			if (now.contains(clicked)) return;
			// an emptied list item or argument takes its fields with it
			int gone = before.indexOf(left) < at ? Math.max(before.size() - now.size(), 0) : 0;
			if (at - gone < now.size()) focus(now.get(at - gone));
		});
	}

	private static void focus(TextField field) {
		// a new field has no layout yet, focusing it now scrolls to the top
		field.addEventListener(UIEvents.TICK, e -> {
			if (field.getSizeHeight() == 0) return;
			field.removeEventListener(UIEvents.TICK, e.currentListener);
			field.focus();
		});
	}

	private List<TextField> fields() {
		List<TextField> fields = new ArrayList<>();
		collect(view.viewContainer, fields);
		return fields;
	}

	private static void collect(UIElement element, List<TextField> into) {
		if (element instanceof TextField field) into.add(field);
		element.getChildren().forEach(child -> collect(child, into));
	}
}
