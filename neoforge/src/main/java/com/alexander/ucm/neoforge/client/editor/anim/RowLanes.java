package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.util.DrawerHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

final class RowLanes {
	private final AnimationScreen screen;
	private final Timeline timeline;
	private final Map<Line, Label> built = new LinkedHashMap<>();
	@Nullable
	private Rows.Row marked;

	private record Line(Rows.Kind kind, @Nullable Rows.Spot spot, Component name) {
		private boolean has(Rows.Row row) {
			return spot == null ? row.spot().kind() == kind : row.spot().equals(spot);
		}
	}

	RowLanes(AnimationScreen screen, Timeline timeline) {
		this.screen = screen;
		this.timeline = timeline;
	}

	private static String key(Rows.Kind kind) {
		return "ucm.animator.rows." + kind.name().toLowerCase(Locale.ROOT);
	}

	private List<Line> lines() {
		List<Line> lines = new ArrayList<>();
		for (Rows.Row row : screen.rows.all()) {
			boolean together = row.spot().kind() == Rows.Kind.EVENTS || row.spot().kind() == Rows.Kind.MOVEMENT;
			Line line = new Line(row.spot().kind(), together ? null : row.spot(), name(row));
			if (!lines.contains(line)) lines.add(line);
		}
		return lines;
	}

	private Component name(Rows.Row row) {
		Rows.Kind kind = row.spot().kind();
		String at = row.spot().at();
		return switch (kind) {
			case EVENTS, MOVEMENT -> Component.translatable(key(kind));
			case TICKS, HITBOXES -> Component.translatable(key(kind), Integer.parseInt(at) + 1);
			case WINDOWS -> Component.translatable(key(kind), at);
			case STOPS -> Component.translatable(key(kind), Component.translatableWithFallback("ucm.animator.branch.on." + row.name(), row.name()));
			case SKIPS, CARRY -> screen.rows.all().stream().filter(other -> other.spot().kind() == kind).count() > 1 ? Component.translatable(key(kind) + ".several", Integer.parseInt(at) + 1) : Component.translatable(key(kind));
		};
	}

	int widest() {
		return lines().stream().mapToInt(line -> Minecraft.getInstance().font.width(Timeline.text(line.name.copy())) + 5).max().orElse(0);
	}

	void clear() {
		built.clear();
		marked = null;
	}

	boolean outdated() {
		return !screen.onHits() && !lines().equals(List.copyOf(built.keySet()));
	}

	void build(ScrollerView rows) {
		if (screen.rows.get() == null) return;
		Button add = new Button();
		add.setText("ucm.animator.rows.add").setOnClick(e -> timeline.open(new KeyMenu(screen).kinds(), e)).setId("row_add");
		add.style(s -> s.tooltips(Component.translatable("ucm.animator.rows.add.tooltip")));
		add.layout(l -> l.width(timeline.names).height(Timeline.ROW).paddingTop(2).paddingBottom(0));
		rows.addScrollViewChild(Timeline.line(add, new UIElement()));
		for (Line line : lines()) {
			Label label = new Label();
			label.setText(line.name).layout(l -> l.width(timeline.names).paddingLeft(2));
			label.textStyle(s -> s.textWrap(TextWrap.HIDE));
			label.style(s -> s.tooltips(Component.translatable(key(line.kind) + ".tooltip", line.spot == null ? "" : line.spot.at())));
			label.addEventListener(UIEvents.MOUSE_DOWN, e -> {
				screen.tab(Tab.BONES);
				screen.rows.all().stream().filter(line::has).min(Comparator.comparingDouble(row -> Math.abs(row.from() - screen.time()))).ifPresent(row -> screen.rows.pick(row.spot()));
			});
			built.put(line, label);
			UIElement row = Timeline.line(label, new Lane(line));
			rows.addScrollViewChild(row.setId("row_" + line.kind.name().toLowerCase(Locale.ROOT) + (line.spot == null ? "" : "_" + line.spot.at())));
		}
		refresh();
	}

	void refresh() {
		Rows.Row picked = screen.rows.picked();
		if (Objects.equals(picked, marked)) return;
		marked = picked;
		built.forEach((line, label) -> label.setText(picked != null && line.has(picked) ? line.name.copy().withStyle(s -> s.withColor(EditorTheme.current().selected & 0xFFFFFF)) : line.name));
	}

	private enum Part {
		START, MIDDLE, END
	}

	private record Grab(Part part, float grabbed, boolean[] moved) {
	}

	private final class Lane extends UIElement {
		private final Line line;

		Lane(Line line) {
			this.line = line;
			addEventListener(UIEvents.MOUSE_DOWN, this::pressed);
			addEventListener(UIEvents.DRAG_SOURCE_UPDATE, this::dragged);
		}

		private void pressed(UIEvent event) {
			if (event.button > 1 || timeline.isDragging()) return;
			float mouse = getLocalMouse(event.x, event.y).x;
			Rows.Row row = under(mouse);
			if (row == null) {
				if (event.button == 0) startDrag(this, null);
				screen.tab(Tab.BONES);
				screen.rows.pick(null);
				timeline.scrub(this, event);
				return;
			}
			Part part = part(row, mouse);
			float edge = part == Part.END ? row.to() : row.from();
			if (event.button == 0) startDrag(new Grab(part, timeline.at(mouse) - edge, new boolean[1]), null);
			screen.tab(Tab.BONES);
			screen.rows.pick(row.spot());
			if (part == Part.MIDDLE && !row.point()) timeline.scrub(this, event);
			else screen.scrub(edge);
			if (event.button == 1) timeline.open(new KeyMenu(screen).entry(), event);
		}

		@Nullable
		private Rows.Row under(float mouse) {
			return screen.rows.all().stream().filter(line::has).min(Comparator.comparingDouble(row -> distance(row, mouse))).filter(row -> distance(row, mouse) < (row.point() ? 5 : 4)).orElse(null);
		}

		private float distance(Rows.Row row, float mouse) {
			return Math.max(0, Math.max(timeline.x(row.from()) - mouse, mouse - timeline.x(row.to())));
		}

		private Part part(Rows.Row row, float mouse) {
			if (row.point()) return Part.MIDDLE;
			float from = timeline.x(row.from()), to = timeline.x(row.to());
			float reach = Math.min(4, (to - from) / 3);
			return mouse - from < reach ? Part.START : to - mouse < reach ? Part.END : Part.MIDDLE;
		}

		private void dragged(UIEvent event) {
			if (!(event.dragHandler.getDraggingObject() instanceof Grab grab)) {
				timeline.scrub(this, event);
				return;
			}
			if (!grab.moved[0] && Math.abs(event.x - event.dragStartX) < 3 || screen.rows.picked() == null) return;
			grab.moved[0] = true;
			float to = timeline.at(getLocalMouse(event.x, event.y).x) - grab.grabbed;
			switch (grab.part) {
				case START -> screen.rows.moveStart(to, event.isShiftDown());
				case MIDDLE -> screen.rows.move(to, event.isShiftDown());
				case END -> screen.rows.moveEnd(to, event.isShiftDown());
			}
			Rows.Row now = screen.rows.picked();
			if (grab.part == Part.MIDDLE && !now.point()) timeline.scrub(this, event);
			else screen.scrub(grab.part == Part.END ? now.to() : now.from());
		}

		@Override
		public void drawBackgroundAdditional(GUIContext context) {
			EditorTheme theme = EditorTheme.current();
			DrawerHelper.drawSolidRect(context.graphics, getPositionX(), getPositionY(), getSizeWidth(), getSizeHeight() - 1, theme.lane);
			Rows.Row picked = screen.rows.picked();
			for (Rows.Row row : screen.rows.all()) {
				if (line.has(row) && !row.point() && row.from() < screen.length()) bar(context.graphics, row, row.equals(picked));
			}
			timeline.playhead(context, this);
			context.graphics.flush();
			for (Rows.Row row : screen.rows.all()) {
				if (!line.has(row)) continue;
				if (row.point()) key(context.graphics, row.from(), row.equals(picked));
				for (float at : row.keys()) key(context.graphics, at, false);
			}
		}

		private void bar(GuiGraphics graphics, Rows.Row row, boolean picked) {
			EditorTheme theme = EditorTheme.current();
			int from = Math.round(timeline.x(row.from())), wide = Math.max(2, Math.round(timeline.x(Math.min(row.to(), screen.length()))) - from - 1);
			float top = getPositionY(), high = getSizeHeight() - 1;
			DrawerHelper.drawSolidRect(graphics, from, top, wide, high, line.kind == Rows.Kind.HITBOXES ? theme.hitPhase : theme.phase);
			if (!picked) return;
			DrawerHelper.drawSolidRect(graphics, from, top, wide, 1, theme.selected);
			DrawerHelper.drawSolidRect(graphics, from, top + high - 1, wide, 1, theme.selected);
			DrawerHelper.drawSolidRect(graphics, from, top, 1, high, theme.selected);
			DrawerHelper.drawSolidRect(graphics, from + wide - 1, top, 1, high, theme.selected);
		}

		private void key(GuiGraphics graphics, float time, boolean picked) {
			if (time <= screen.length() + 0.0005F) graphics.blitSprite(picked ? KeyIcon.LINEAR.picked : KeyIcon.LINEAR.sprite, Math.round(timeline.x(time)) - 3, (int) getPositionY() + 1, 7, 7);
		}
	}
}
