package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.util.DrawerHelper;

import java.util.function.Consumer;

final class Divider extends UIElement {
	private final boolean upright;

	Divider(boolean upright, Consumer<Float> moved) {
		this.upright = upright;
		if (upright) layout(l -> l.width(5).heightPercent(100));
		else layout(l -> l.height(5).widthPercent(100));
		addEventListener(UIEvents.MOUSE_DOWN, e -> {
			if (e.button == 0) startDrag(this, null);
		});
		addEventListener(UIEvents.DRAG_SOURCE_UPDATE, e -> {
			var mouse = getLocalMouse(e.x, e.y);
			moved.accept(upright ? mouse.x - getPositionX() - 2.5F : mouse.y - getPositionY() - 2.5F);
		});
	}

	@Override
	public void drawBackgroundAdditional(GUIContext context) {
		int color = isHover() ? EditorTheme.current().selected : EditorTheme.current().pickedLane;
		if (upright) DrawerHelper.drawSolidRect(context.graphics, (int) getPositionX() + 2, (int) (getPositionY() + getSizeHeight() / 2) - 10, 1, 20, color);
		else DrawerHelper.drawSolidRect(context.graphics, (int) (getPositionX() + getSizeWidth() / 2) - 10, (int) getPositionY() + 2, 20, 1, color);
	}
}
