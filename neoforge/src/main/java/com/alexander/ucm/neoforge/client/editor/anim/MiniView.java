package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.lowdragmc.lowdraglib2.gui.texture.ColorBorderTexture;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.util.DrawerHelper;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.joml.Vector2f;

import javax.annotation.Nullable;
import java.util.List;

final class MiniView extends UIElement {
	private static final float MIN = 0.2F, MAX = 0.8F;
	private static float wide = 0.4F, high = 0.4F;
	private static float right = 1, down = 1;

	final UIElement back = new UIElement();
	@Nullable
	private UIElement view;
	private int edgeX, edgeY;
	private float left, top, width, height;
	private boolean moved;

	MiniView(AnimationScreen screen, Runnable resized) {
		for (UIElement part : List.of(back, this)) part.layout(l -> l.positionType(TaffyPosition.ABSOLUTE)).style(s -> s.zIndex(1));
		style(s -> s.tooltips(Component.translatable("ucm.animator.mini.tooltip")));
		addEventListener(UIEvents.MOUSE_DOWN, e -> {
			if (e.button != 0) return;
			Vector2f mouse = getLocalMouse(e.x, e.y);
			edgeX = edge(mouse.x - getPositionX(), getSizeWidth());
			edgeY = edge(mouse.y - getPositionY(), getSizeHeight());
			left = right * (1 - wide);
			top = down * (1 - high);
			width = wide;
			height = high;
			moved = false;
			startDrag(null, null);
		});
		addEventListener(UIEvents.DRAG_SOURCE_UPDATE, this::drag);
		addEventListener(UIEvents.DRAG_END, e -> {
			edgeX = edgeY = 0;
			if (moved) resized.run();
			else screen.flipView();
		});
	}

	private static int edge(float at, float size) {
		float reach = Math.min(5, size / 4);
		return at < reach ? -1 : at > size - reach ? 1 : 0;
	}

	static float room() {
		return 100 - wide * 100;
	}

	void hold(@Nullable UIElement small) {
		if (view != null) {
			view.layout(l -> l.positionType(TaffyPosition.RELATIVE).leftAuto().topAuto().widthAuto().heightPercent(100)).style(s -> s.zIndex(0));
		}
		view = small;
		setDisplay(small != null);
		back.setDisplay(small != null);
		if (small == null) return;
		small.layout(l -> l.positionType(TaffyPosition.ABSOLUTE)).style(s -> s.zIndex(1));
		back.style(s -> s.backgroundTexture(new ColorRectTexture(EditorTheme.current().back)));
		style(s -> s.overlayTexture(new ColorBorderTexture(-1, EditorTheme.current().pickedLane)));
		place();
	}

	private void drag(UIEvent e) {
		float x = e.x - e.dragStartX, y = e.y - e.dragStartY;
		if (!moved && Math.abs(x) < 3 && Math.abs(y) < 3) return;
		moved = true;
		x /= getParent().getSizeWidth();
		y /= getParent().getSizeHeight();
		if (edgeX == 0 && edgeY == 0) {
			right = Mth.clamp((left + x) / (1 - wide), 0, 1);
			down = Mth.clamp((top + y) / (1 - high), 0, 1);
		} else {
			wide = resized(left, width, edgeX, x);
			high = resized(top, height, edgeY, y);
			right = (edgeX < 0 ? left + width - wide : left) / (1 - wide);
			down = (edgeY < 0 ? top + height - high : top) / (1 - high);
		}
		place();
	}

	private static float resized(float start, float size, int edge, float by) {
		float most = edge < 0 ? start + size : 1 - start;
		return edge == 0 ? size : Mth.clamp(size + edge * by, MIN, Math.min(MAX, most));
	}

	private void place() {
		for (UIElement part : List.of(back, view, this)) {
			part.layout(l -> l.widthPercent(wide * 100).heightPercent(high * 100).leftPercent(right * (1 - wide) * 100).topPercent(down * (1 - high) * 100));
		}
	}

	@Override
	public void drawBackgroundAdditional(GUIContext context) {
		int x = edgeX, y = edgeY;
		if (isHover() && x == 0 && y == 0) {
			x = edge(context.mouseX - getPositionX(), getSizeWidth());
			y = edge(context.mouseY - getPositionY(), getSizeHeight());
		}
		int color = EditorTheme.current().selected;
		if (x != 0) {
			int edge = (int) (x < 0 ? getPositionX() : getPositionX() + getSizeWidth() - 2);
			DrawerHelper.drawSolidRect(context.graphics, edge, (int) getPositionY(), 2, (int) getSizeHeight(), color);
		}
		if (y != 0) {
			int edge = (int) (y < 0 ? getPositionY() : getPositionY() + getSizeHeight() - 2);
			DrawerHelper.drawSolidRect(context.graphics, (int) getPositionX(), edge, (int) getSizeWidth(), 2, color);
		}
	}
}
