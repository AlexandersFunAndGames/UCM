package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Curves;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.util.DrawerHelper;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.joml.Vector2f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class CurveView extends UIElement {
	private static final String[] AXES = {"X", "Y", "Z"};
	// room above and below the range for the key squares
	private static final int MARGIN = 4;

	private final AnimationScreen screen;
	private final Timeline timeline;
	private final Label[] names = new Label[3];
	private final boolean[] hidden = new boolean[3];
	private final boolean[] formulas = new boolean[3];
	private List<Dot> dots = List.of();
	// one value per pixel column and axis
	private float[][] columns = new float[3][0];
	@Nullable
	private Object read;
	private Curves.Range fitted = new Curves.Range(-10, 10);
	// set by zooming or a drag, instead of fitting the curves
	@Nullable
	private Curves.Range zoomed;
	@Nullable
	private Curves.ValueDrag held;
	@Nullable
	private Read shown;
	// an axis is a formula that can't be read, and a hinge would move the bone along
	private boolean unknown, pinned, told;
	@Nullable
	private Box box;
	@Nullable
	private Dot unpick, clicked;

	private record Dot(Clip.Key key, int axis, float value) {
	}

	private record Read(Clip clip, int change, String bone, Kind kind, float start, float end, int width) {
	}

	private static final class Box {
		private final Set<Clip.Key> before;
		private final float x, y;
		private float toX, toY;
		private boolean moved;

		private Box(Set<Clip.Key> before, float x, float y) {
			this.before = before;
			this.x = toX = x;
			this.y = toY = y;
		}
	}

	private final class Pull {
		private final BoneKeys.Drag drag;
		private final float[] from;
		private final Dot grabbed;
		private final float number;
		private boolean moved;

		private Pull(List<Clip.Key> keys, Dot grabbed) {
			drag = screen.boneKeys.new Drag(keys, grabbed.key.time());
			this.grabbed = grabbed;
			number = screen.clip().stored(grabbed.key, grabbed.axis);
			from = new float[keys.size()];
			for (int i = 0; i < from.length; i++) {
				Clip.Key key = keys.get(i);
				// keys of other bones only move in time
				from[i] = isShown(key.track()) ? screen.clip().stored(key, grabbed.axis) : Float.NaN;
			}
		}
	}

	CurveView(AnimationScreen screen, Timeline timeline) {
		this.screen = screen;
		this.timeline = timeline;
		setId("curve_view");
		setOverflowVisible(false);
		for (int i = 0; i < 3; i++) {
			int axis = i;
			Label name = names[i] = new Label();
			name.setText(Component.literal(AXES[i]));
			name.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(3).top(2 + axis * 10).width(8).height(9));
			name.setId("curve_axis_" + i);
			name.addEventListener(UIEvents.MOUSE_DOWN, e -> {
				e.stopPropagation();
				hidden[axis] = !hidden[axis];
				stale();
			});
			addChild(name);
		}
		addEventListener(UIEvents.MOUSE_DOWN, this::pressed);
		addEventListener(UIEvents.DOUBLE_CLICK, this::doubled);
		addEventListener(UIEvents.DRAG_SOURCE_UPDATE, this::dragged);
		addEventListener(UIEvents.DRAG_END, this::dropped);
	}

	void stale() {
		read = null;
	}

	void fit() {
		zoomed = null;
	}

	boolean zoomed() {
		return zoomed != null;
	}

	void zoom(float y, float notches) {
		Vector2f mouse = getLocalMouse(0, y);
		Curves.Range range = range();
		zoomed = range.zoom(range.at(mouse.y, top(), height()), (float) Math.pow(0.8, notches), Curves.step(screen.kind()));
	}

	private Curves.Range range() {
		return held != null ? held.range() : zoomed != null ? zoomed : fitted;
	}

	private float top() {
		return getPositionY() + MARGIN;
	}

	private float height() {
		return Math.max(1, getSizeHeight() - MARGIN * 2 - 1);
	}

	private float y(float value) {
		return range().y(value, top(), height());
	}

	private float left() {
		return timeline.firstLane().getPositionX();
	}

	private boolean isShown(Clip.Track track) {
		return track.bone().equals(screen.bone()) && track.kind() == screen.kind();
	}

	private boolean ready() {
		return screen.clip() != null && !screen.bone().isEmpty() && timeline.firstLane() != null;
	}

	private void sample() {
		Clip clip = screen.clip();
		String bone = screen.bone();
		Kind kind = screen.kind();
		int width = Math.max(0, (int) timeline.firstLane().getSizeWidth());
		TimeView view = timeline.view;
		// x measures the view
		timeline.x(0);
		Read now = new Read(clip, clip.changed(), bone, kind, view.start(), view.end(), width);
		if (now.equals(read)) return;
		read = now;
		// other units, an old zoom makes no sense
		if (shown != null && (shown.clip != clip || !shown.bone.equals(bone) || shown.kind != kind)) zoomed = null;
		shown = now;
		float[] times = new float[width];
		for (int i = 0; i < width; i++) times[i] = timeline.at(left() + i + 0.5F);
		columns = clip.curves(bone, kind, times);
		// nothing before the start or past the end
		for (int i = 0; i < width; i++) {
			if (times[i] >= 0 && times[i] <= screen.length()) continue;
			for (float[] column : columns) column[i] = Float.NaN;
		}
		List<Float> keyed = clip.times(bone, kind);
		float[] at = new float[keyed.size()];
		for (int i = 0; i < at.length; i++) at[i] = keyed.get(i);
		float[][] values = clip.curves(bone, kind, at);
		dots = new ArrayList<>();
		unknown = false;
		float min = Float.POSITIVE_INFINITY, max = Float.NEGATIVE_INFINITY;
		for (int axis = 0; axis < 3; axis++) {
			formulas[axis] = clip.hasFormula(bone, kind, axis);
			boolean unread = formulas[axis] && at.length > 0 && Float.isNaN(values[axis][0]);
			unknown |= unread;
			label(axis, unread);
			if (hidden[axis]) continue;
			for (float value : columns[axis]) {
				if (Float.isNaN(value)) continue;
				min = Math.min(min, value);
				max = Math.max(max, value);
			}
			for (int i = 0; i < at.length; i++) {
				if (!Float.isNaN(values[axis][i])) dots.add(new Dot(new Clip.Key(new Clip.Track(bone, kind), at[i]), axis, values[axis][i]));
			}
		}
		fitted = min > max ? Curves.Range.fit(0, 0, Curves.step(kind)) : Curves.Range.fit(min, max, Curves.step(kind));
	}

	private void label(int axis, boolean unknown) {
		Component name = unknown ? Component.translatable("ucm.animator.curves.formula", AXES[axis]) : Component.literal(AXES[axis]);
		int color = hidden[axis] ? EditorTheme.current().fadedOnList() : color(axis);
		names[axis].setText(Timeline.text(name.copy().withStyle(s -> s.withColor(color & 0xFFFFFF).withStrikethrough(hidden[axis]))));
		names[axis].layout(l -> l.width(unknown ? timeline.names - 3 : 8));
		names[axis].style(s -> s.tooltips(Component.translatable(hidden[axis] ? "ucm.animator.curves.show" : "ucm.animator.curves.hide", AXES[axis])));
	}

	// the gizmo colors are too pale on the light theme
	private static int color(int axis) {
		EditorTheme theme = EditorTheme.current();
		return 0xFF000000 | (theme == EditorTheme.LIGHT ? theme.axis(axis) : AxisGizmo.COLORS[axis]);
	}

	@Override
	public void drawBackgroundAdditional(GUIContext context) {
		EditorTheme theme = EditorTheme.current();
		for (Label name : names) name.setDisplay(ready());
		if (screen.clip() == null || timeline.firstLane() == null) return;
		Font font = context.mc.font;
		float left = left(), width = timeline.firstLane().getSizeWidth();
		DrawerHelper.drawSolidRect(context.graphics, left, getPositionY(), width, getSizeHeight() - 1, theme.lane);
		pinned = !screen.bone().isEmpty() && screen.hinges.isOn() && screen.hinges.moves(screen.bone(), new Clip.Track(screen.bone(), screen.kind()));
		boolean over = pinned && near(getLocalMouse(context.mouseX, context.mouseY)) != null;
		if (over != told) {
			told = over;
			style(s -> s.tooltips(over ? new Component[] {Component.translatable("ucm.animator.curves.pinned")} : new Component[0]));
		}
		if (screen.bone().isEmpty()) {
			Component none = Timeline.text(Component.translatable("ucm.animator.curves.none"));
			context.graphics.drawString(font, none, (int) (left + (width - font.width(none)) / 2), (int) (getPositionY() + getSizeHeight() / 2) - 4,
				theme.text, false);
			return;
		}
		sample();
		grid(context, font, left, width);
		for (int axis = 2; axis >= 0; axis--) {
			if (!hidden[axis]) curve(context, columns[axis], left, color(axis));
		}
		timeline.playhead(context, this);
		for (int i = dots.size() - 1; i >= 0; i--) dot(context, dots.get(i));
		if (box != null && box.moved) {
			float x = Math.min(box.x, box.toX), y = Math.min(box.y, box.toY), wide = Math.abs(box.toX - box.x), high = Math.abs(box.toY - box.y);
			DrawerHelper.drawSolidRect(context.graphics, x, y, wide, high, theme.selected & 0xFFFFFF | 0x30000000);
			Timeline.frame(context, x, y, wide, high, theme.selected);
		}
	}

	private void grid(GUIContext context, Font font, float left, float width) {
		EditorTheme theme = EditorTheme.current();
		Curves.Range range = range();
		float step = range.grid(height(), 14);
		for (int i = Mth.ceil(range.from() / step); i * step <= range.to(); i++) {
			int y = Math.round(y(i * step));
			DrawerHelper.drawSolidRect(context.graphics, left, y, width, 1, 0xFF000000 | (i == 0 ? theme.gridMajor : theme.grid));
			if (y - 4 < getPositionY() || y + 4 > getPositionY() + getSizeHeight()) continue;
			Component text = Timeline.text(Component.literal(Clip.text(i * step)));
			context.graphics.drawString(font, text, (int) (getPositionX() + timeline.names) - font.width(text) - 3, y - 4, theme.text, false);
		}
	}

	// every column reaches to the one before, so steep parts and jumps have no gaps
	private void curve(GUIContext context, float[] values, float left, int color) {
		float before = Float.NaN;
		for (int i = 0; i < values.length; i++) {
			if (Float.isNaN(values[i])) {
				before = Float.NaN;
				continue;
			}
			float y = Math.round(y(values[i]));
			float from = Float.isNaN(before) || before == y ? y : before < y ? before + 1 : before - 1;
			DrawerHelper.drawSolidRect(context.graphics, left + i, Math.min(from, y), 1, Math.abs(y - from) + 1, color);
			before = y;
		}
	}

	private void dot(GUIContext context, Dot dot) {
		if (!timeline.view.shows(dot.key.time())) return;
		int x = Math.round(timeline.x(dot.key.time())), y = Math.round(y(dot.value)), color = color(dot.axis);
		boolean picked = screen.boneKeys.has(dot.key);
		// brighter and with a ring, color alone is easy to miss
		if (picked) {
			Timeline.frame(context, x - 3, y - 3, 7, 7, EditorTheme.current().selected);
			DrawerHelper.drawSolidRect(context.graphics, x - 2, y - 2, 5, 5, brighter(color));
		} else if (timeOnly(dot.axis)) {
			Timeline.frame(context, x - 2, y - 2, 5, 5, color);
		} else {
			DrawerHelper.drawSolidRect(context.graphics, x - 2, y - 2, 5, 5, color);
		}
		if (picked && timeOnly(dot.axis)) DrawerHelper.drawSolidRect(context.graphics, x - 1, y - 1, 3, 3, EditorTheme.current().lane);
	}

	private boolean timeOnly(int axis) {
		return pinned || formulas[axis];
	}

	private static int brighter(int color) {
		return 0xFF000000 | (color & 0xFEFEFE) + 0xFEFEFE >> 1 & 0xFFFFFF;
	}

	@Nullable
	private Dot near(Vector2f mouse) {
		return dots.stream()
			.filter(dot -> Math.abs(timeline.x(dot.key.time()) - mouse.x) < 5 && Math.abs(y(dot.value) - mouse.y) < 5)
			.min(Comparator.comparingDouble(dot -> mouse.distance(timeline.x(dot.key.time()), y(dot.value)))).orElse(null);
	}

	private void pressed(UIEvent event) {
		if (!ready() || timeline.isDragging()) return;
		Vector2f mouse = getLocalMouse(event.x, event.y);
		if (mouse.x < left()) return;
		if (event.button == 1) rightClicked(event, mouse);
		if (event.button != 0) return;
		BoneKeys keys = screen.boneKeys;
		Dot near = near(mouse);
		clicked = null;
		unpick = null;
		if (near == null) {
			box = new Box(event.isShiftDown() || event.isCtrlDown() ? Set.copyOf(keys.picked()) : Set.of(), mouse.x, mouse.y);
			startDrag(box, null);
			return;
		}
		boolean adds = event.isShiftDown() || event.isCtrlDown();
		if (adds && keys.has(near.key)) {
			unpick = near;
			grab(keys.picked(), near);
			return;
		}
		if (adds) {
			keys.toggle(List.of(near.key));
			grab(keys.picked(), near);
			return;
		}
		float playhead = screen.time();
		screen.scrub(near.key.time());
		if (keys.several() && keys.has(near.key)) clicked = near;
		grab(clicked == null ? keys.together(List.of(near.key)) : keys.picked(), near, playhead);
		if (clicked == null) keys.row(null);
	}

	private void grab(List<Clip.Key> keys, Dot near) {
		grab(keys, near, screen.time());
	}

	private void grab(List<Clip.Key> keys, Dot near, float playhead) {
		timeline.targets(playhead, near.key.time(), keys, null, Float.NaN);
		held = new Curves.ValueDrag(range());
		startDrag(new Pull(keys, near), null);
	}

	private void rightClicked(UIEvent event, Vector2f mouse) {
		BoneKeys keys = screen.boneKeys;
		Dot near = near(mouse);
		if (near == null) timeline.scrub(this, event);
		else screen.scrub(near.key.time());
		if (near != null && !keys.has(near.key)) keys.row(null);
		String bone = screen.bone();
		List<Clip.Key> row = keys.together(screen.clip().keys().stream().filter(key -> isShown(key.track())).toList());
		KeyMenu items = new KeyMenu(screen);
		timeline.open(near == null ? items.spot(bone, screen.kind(), row) : items.key(bone, row), event);
	}

	// adds a key on the curve under the mouse
	private void doubled(UIEvent event) {
		// an unknown formula would put the new key at rest
		if (!ready() || unknown || event.button != 0) return;
		Vector2f mouse = getLocalMouse(event.x, event.y);
		int column = (int) (mouse.x - left());
		if (column < 0 || near(mouse) != null) return;
		for (int axis = 0; axis < 3; axis++) {
			float[] values = columns[axis];
			if (hidden[axis] || column >= values.length || Float.isNaN(values[column])) continue;
			float before = values[Math.max(0, column - 1)], after = values[Math.min(values.length - 1, column + 1)];
			float high = y(Math.max(values[column], Math.max(before, after))), low = y(Math.min(values[column], Math.min(before, after)));
			if (mouse.y < high - 4 || mouse.y > low + 4) continue;
			screen.scrub(timeline.time(mouse.x, event.isShiftDown()));
			if (!screen.boneKeys.missing(screen.kind()).isEmpty()) screen.boneKeys.add(screen.kind());
			return;
		}
	}

	private void dragged(UIEvent event) {
		Vector2f mouse = getLocalMouse(event.x, event.y);
		switch (event.dragHandler.getDraggingObject()) {
			case Box drawn -> {
				if (!drawn.moved && Math.abs(event.x - event.dragStartX) < 3 && Math.abs(event.y - event.dragStartY) < 3) return;
				drawn.moved = true;
				drawn.toX = Mth.clamp(mouse.x, left(), left() + timeline.firstLane().getSizeWidth());
				drawn.toY = Mth.clamp(mouse.y, getPositionY(), getPositionY() + getSizeHeight());
				Set<Clip.Key> inside = new HashSet<>(drawn.before);
				for (Dot dot : dots) {
					float x = timeline.x(dot.key.time()), y = y(dot.value);
					if (x > Math.min(drawn.x, drawn.toX) - 3 && x < Math.max(drawn.x, drawn.toX) + 3
						&& y > Math.min(drawn.y, drawn.toY) - 3 && y < Math.max(drawn.y, drawn.toY) + 3) inside.add(dot.key);
				}
				screen.boneKeys.set(inside);
			}
			case Pull pull -> pull(pull, event, mouse);
			default -> {
			}
		}
	}

	private void pull(Pull pull, UIEvent event, Vector2f mouse) {
		float across = event.x - event.dragStartX, down = event.y - event.dragStartY;
		if (!pull.moved && Math.abs(across) < 3 && Math.abs(down) < 3) return;
		pull.moved = true;
		clicked = null;
		unpick = null;
		if (event.isShiftDown()) {
			if (Math.abs(across) >= Math.abs(down)) down = 0;
			else across = 0;
		}
		float time = pull.grabbed.key.time(), to = time;
		if (Math.abs(across) >= 3) {
			to = timeline.stick(timeline.at(mouse.x), 0, event.isCtrlDown());
			if (Float.isNaN(to)) to = timeline.time(mouse.x, event.isCtrlDown());
		}
		pull.drag.move(to);
		timeline.landed(pull.drag.at(), pull.drag.at());
		if (timeOnly(pull.grabbed.axis)) return;
		float by = held.by(pull.number, pull.grabbed.value, down, height(), event.isCtrlDown() ? 0 : Curves.step(screen.kind()));
		if (Float.isNaN(by)) return;
		Map<Clip.Key, Float> values = new LinkedHashMap<>();
		for (int i = 0; i < pull.from.length; i++) {
			if (!Float.isNaN(pull.from[i])) values.put(pull.drag.keys().get(i), pull.from[i] + by);
		}
		screen.changed(() -> screen.clip().setAxis(values, pull.grabbed.axis));
	}

	private void dropped(UIEvent event) {
		if (box != null && box.before.isEmpty() && !box.moved) {
			screen.scrub(timeline.time(box.x, false));
			screen.boneKeys.row(null);
		}
		box = null;
		held = null;
		stale();
		if (clicked != null) screen.boneKeys.row(null);
		if (unpick != null) screen.boneKeys.toggle(List.of(unpick.key));
		clicked = null;
		unpick = null;
	}
}
