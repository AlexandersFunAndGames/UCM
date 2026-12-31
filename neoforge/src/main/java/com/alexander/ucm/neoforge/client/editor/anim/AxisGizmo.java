package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.anim.FlatView;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

final class AxisGizmo extends UIElement {
	static final int SIZE = 44;
	private static final int BALL = 9, REACH = (SIZE - BALL) / 2;
	private static final int[] COLORS = {0xFF5A5A, 0x6AD14A, 0x5A8CFF};
	private static final String[] LETTERS = {"X", "Y", "Z"};

	private final Views views;
	private final List<Ball> balls = new ArrayList<>(), order = new ArrayList<>();
	private final Vector3f facing = new Vector3f();
	@Nullable
	private Ball pressed;
	private boolean moved;

	private static final class Ball extends UIElement {
		private final FlatView view;
		private final Vector3f at = new Vector3f();
		private final int axis;
		private final boolean positive;

		private Ball(FlatView view) {
			this.view = view;
			Vector3f way = view.axis();
			axis = way.x != 0 ? 0 : way.y != 0 ? 1 : 2;
			positive = way.get(axis) > 0;
			setId("view_" + view.name().toLowerCase(Locale.ROOT));
			layout(l -> l.positionType(TaffyPosition.ABSOLUTE).width(BALL).height(BALL));
		}
	}

	AxisGizmo(Views views) {
		this.views = views;
		layout(l -> l.width(SIZE).height(SIZE));
		for (FlatView view : FlatView.values()) {
			Ball ball = new Ball(view);
			// the ball facing you names the other side
			ball.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> e.hoverTooltips =
				new HoverTooltips(List.of(Component.translatable(Views.name(views.next(view)))), null, null, null));
			balls.add(ball);
		}
		balls.forEach(this::addChild);
		order.addAll(balls);
		addEventListener(UIEvents.MOUSE_DOWN, this::press);
		addEventListener(UIEvents.DRAG_SOURCE_UPDATE, this::drag);
		addEventListener(UIEvents.DRAG_END, e -> {
			if (!moved && pressed != null) views.look(pressed.view);
		});
	}

	private void press(UIEvent e) {
		e.stopPropagation();
		if (e.button != 0) return;
		pressed = e.target instanceof Ball ball ? ball : null;
		moved = false;
		startDrag(null, null);
	}

	private void drag(UIEvent e) {
		if (!moved && Math.abs(e.x - e.dragStartX) < 2 && Math.abs(e.y - e.dragStartY) < 2) return;
		moved = true;
		views.orbit(e.deltaX, e.deltaY);
	}

	// x goes right, y up and z towards the camera
	private void turn() {
		Vector3f now = views.facing();
		if (now.equals(facing)) return;
		facing.set(now);
		Matrix3f camera = new Matrix3f().setLookAlong(new Vector3f(now).negate(), new Vector3f(0, 1, 0));
		for (Ball ball : balls) camera.transform(ball.view.axis(), ball.at);
		order.sort(Comparator.comparingDouble(ball -> ball.at.z));
		for (int i = 0; i < order.size(); i++) {
			Ball ball = order.get(i);
			int depth = i;
			ball.style(s -> s.zIndex(depth));
			ball.layout(l -> l.left(Math.round(REACH + ball.at.x * REACH)).top(Math.round(REACH - ball.at.y * REACH)));
		}
	}

	@Override
	public void drawBackgroundAdditional(GUIContext context) {
		turn();
		GuiGraphics graphics = context.graphics;
		int x = (int) getPositionX(), y = (int) getPositionY();
		if (isSelfOrChildHover()) sprite(graphics, "gizmo_back", x, y, SIZE, EditorTheme.current().text, 0.15F);
		for (Ball ball : order) {
			int left = x + Math.round(REACH + ball.at.x * REACH), top = y + Math.round(REACH - ball.at.y * REACH);
			int color = COLORS[ball.axis];
			if (ball.positive) {
				line(graphics, x + SIZE / 2, y + SIZE / 2, left + BALL / 2, top + BALL / 2, 0xFF000000 | color);
				sprite(graphics, "ball", left, top, BALL, color, 1);
				graphics.drawString(Minecraft.getInstance().font, LETTERS[ball.axis], left + 2, top + 1, 0xFF101010, false);
			} else {
				sprite(graphics, "ball", left, top, BALL, color, 0.35F);
				sprite(graphics, "ball_ring", left, top, BALL, color, 0.9F);
			}
			if (ball.isHover()) sprite(graphics, "ball_ring", left, top, BALL, 0xFFFFFF, 1);
		}
	}

	private static void sprite(GuiGraphics graphics, String name, int x, int y, int size, int color, float alpha) {
		RenderSystem.enableBlend();
		graphics.setColor((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, alpha);
		graphics.blitSprite(Constants.id("editor/" + name), x, y, size, size);
		graphics.setColor(1, 1, 1, 1);
	}

	private static void line(GuiGraphics graphics, int x, int y, int toX, int toY, int color) {
		int steps = Math.max(Math.abs(toX - x), Math.abs(toY - y));
		for (int i = 0; i <= steps; i++) {
			float along = steps == 0 ? 0 : (float) i / steps;
			int atX = Math.round(Mth.lerp(along, x, toX)), atY = Math.round(Mth.lerp(along, y, toY));
			graphics.fill(atX, atY, atX + 1, atY + 1, color);
		}
	}
}
