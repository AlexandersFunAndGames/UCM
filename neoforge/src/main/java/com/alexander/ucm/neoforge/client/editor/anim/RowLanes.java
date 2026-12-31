package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.neoforge.client.PackKeys;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.util.DrawerHelper;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.ChatFormatting;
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
	private static final Component ADD = Component.translatable("ucm.animator.rows.add");

	private final AnimationScreen screen;
	private final Timeline timeline;
	private final Button open = new Button();
	private final UIElement buttons = new UIElement();
	private final Map<Line, Label> built = new LinkedHashMap<>();
	@Nullable
	private Rows.Row marked;
	private int shownValues;
	private List<LoadError> shownErrors = List.of();

	private record Line(Rows.Kind kind, @Nullable Rows.Spot spot, Component name) {
		private boolean has(Rows.Row row) {
			return spot == null ? row.spot().kind() == kind : row.spot().equals(spot);
		}
	}

	RowLanes(AnimationScreen screen, Timeline timeline) {
		this.screen = screen;
		this.timeline = timeline;
		Button add = new Button();
		add.setText(ADD).setOnClick(e -> timeline.openAt(add, new KeyMenu(screen).kinds())).setId("row_add");
		add.style(s -> s.tooltips(Component.translatable("ucm.animator.rows.add.tooltip")));
		open.setOnClick(e -> screen.show(new ValuesDialog(screen, open))).setId("row_values");
		open.style(s -> s.tooltips(Component.translatable("ucm.animator.rows.values.tooltip")));
		buttons.layout(l -> l.flexGrow(1).flexDirection(FlexDirection.ROW).justifyContent(AlignContent.FLEX_END).gapAll(4)).addChildren(add, open);
		screen.playback.row.addChild(buttons);
	}

	private static String key(Rows.Kind kind) {
		return "ucm.animator.rows." + kind.name().toLowerCase(Locale.ROOT);
	}

	private List<Line> lines() {
		List<Line> lines = new ArrayList<>();
		for (Rows.Row row : screen.rows.all()) {
			boolean together = row.spot().kind() == Rows.Kind.EVENTS || row.spot().kind() == Rows.Kind.MOVEMENT || row.spot().kind() == Rows.Kind.CAMERA;
			Line line = new Line(row.spot().kind(), together ? null : row.spot(), name(screen, row));
			if (!lines.contains(line)) lines.add(line);
		}
		return lines;
	}

	static Component name(AnimationScreen screen, Rows.Row row) {
		Rows.Kind kind = row.spot().kind();
		String at = row.spot().at();
		return switch (kind) {
			case EVENTS, MOVEMENT, CAMERA -> Component.translatable(key(kind));
			case EFFECTS, CONTACTS -> row.name().isEmpty() ? Component.translatable(key(kind))
				: Component.literal(row.name().substring(row.name().indexOf(':') + 1));
			case TICKS, HITBOXES -> Component.translatable(key(kind), Integer.parseInt(at) + 1);
			case WINDOWS -> Component.translatable(key(kind), at);
			case STOPS -> Component.translatable(key(kind),
				Component.translatableWithFallback("ucm.animator.rows.input_key." + row.name(), PackKeys.name(row.name())));
			case SKIPS, CARRY -> screen.rows.all().stream().filter(other -> other.spot().kind() == kind).count() > 1
				? Component.translatable(key(kind) + ".several", Integer.parseInt(at) + 1)
				: Component.translatable(key(kind));
		};
	}

	int widest() {
		return lines().stream().mapToInt(line -> wide(line.name) - 3).max().orElse(0);
	}

	private static int wide(Component text) {
		return Minecraft.getInstance().font.width(Timeline.text(text.copy())) + 8;
	}

	private Component valuesName() {
		return count() == 0 ? Component.translatable("ucm.animator.rows.values") : Component.translatable("ucm.animator.rows.values.count", count());
	}

	private int count() {
		return screen.rows.get() == null ? 0 : screen.rows.get().values().size();
	}

	void clear() {
		built.clear();
		marked = null;
		shownValues = 0;
		shownErrors = List.of();
		buttons.setDisplay(false);
	}

	boolean outdated() {
		return shownValues != count() || !shownErrors.equals(screen.rows.others()) || !lines().equals(List.copyOf(built.keySet()));
	}

	void build(ScrollerView rows) {
		if (screen.rows.get() == null) return;
		buttons.setDisplay(true);
		open.setText(valuesName());
		shownValues = count();
		shownErrors = screen.rows.others();
		if (!shownErrors.isEmpty()) rows.addScrollViewChild(mistakes());
		for (Line line : lines()) {
			Label label = new Label();
			label.setText(line.name).layout(l -> l.width(timeline.names).paddingLeft(2));
			label.textStyle(s -> s.textWrap(TextWrap.HIDE));
			label.style(s -> s.tooltips(Component.translatable(key(line.kind) + ".tooltip", line.spot == null ? "" : line.spot.at())));
			label.addEventListener(UIEvents.MOUSE_DOWN, e -> {
				screen.rows.all().stream().filter(line::has).min(Comparator.comparingDouble(row -> Math.abs(row.from() - screen.time())))
					.ifPresent(row -> screen.rows.pick(row.spot()));
			});
			built.put(line, label);
			UIElement row = Timeline.line(label, new Lane(line));
			rows.addScrollViewChild(row.setId("row_" + line.kind.name().toLowerCase(Locale.ROOT) + (line.spot == null ? "" : "_" + line.spot.at())));
		}
		refresh();
	}

	private UIElement mistakes() {
		Label label = new Label();
		label.setText(shownErrors.size() == 1
			? Component.translatable("ucm.animator.rows.errors.one")
			: Component.translatable("ucm.animator.rows.errors", shownErrors.size()));
		label.layout(l -> l.widthPercent(100).height(Timeline.ROW - 1).paddingLeft(2));
		label.style(s -> s.backgroundTexture(new ColorRectTexture(0xFF000000 | EditorTheme.ERROR)).tooltips(red(shownErrors)));
		UIElement line = new UIElement() {
			@Override
			public void drawBackgroundAdditional(GUIContext context) {
				timeline.playhead(context, this);
			}
		};
		line.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0).widthPercent(100).heightPercent(100)).setAllowHitTest(false);
		return label.addChild(line).setId("row_errors");
	}

	private static Component[] red(List<LoadError> errors) {
		return errors.stream().map(error -> OpenRows.line(error).copy().withStyle(ChatFormatting.RED)).toArray(Component[]::new);
	}

	void refresh() {
		Rows.Row picked = screen.rows.picked();
		if (Objects.equals(picked, marked)) return;
		marked = picked;
		built.forEach((line, label) ->
			label.setText(picked != null && line.has(picked) ? line.name.copy().withStyle(s -> s.withColor(EditorTheme.current().selected & 0xFFFFFF)) : line.name));
	}

	private enum Part {
		START, MIDDLE, END, KEY
	}

	private record Grab(Part part, float grabbed, boolean[] moved) {
	}

	private final class Lane extends UIElement {
		private final Line line;

		Lane(Line line) {
			this.line = line;
			setOverflowVisible(false);
			addEventListener(UIEvents.MOUSE_DOWN, this::pressed);
			addEventListener(UIEvents.DRAG_SOURCE_UPDATE, this::dragged);
			addEventListener(UIEvents.HOVER_TOOLTIPS, e -> {
				Rows.Row row = under(getLocalMouse(getModularUI().getLastMouseX(), getModularUI().getLastMouseY()).x);
				if (row != null && !screen.rows.errors(row).isEmpty())
					e.hoverTooltips = new HoverTooltips(List.of(red(screen.rows.errors(row))), null, null, null);
			});
		}

		private void pressed(UIEvent event) {
			if (event.button > 1 || timeline.isDragging()) return;
			float mouse = getLocalMouse(event.x, event.y).x;
			Rows.Row picked = screen.rows.picked();
			Float key = picked == null || !line.has(picked) ? null : key(picked, mouse);
			Rows.Row row = key != null ? picked : under(mouse);
			if (row == null) {
				if (event.button == 0) startDrag(this, null);
				screen.rows.pick(null);
				timeline.scrub(this, event);
				if (event.button == 1) timeline.open(new KeyMenu(screen).empty(), event);
				return;
			}
			Part part = part(row, mouse);
			if (key != null && part == Part.MIDDLE) part = Part.KEY;
			float edge = part == Part.KEY ? key : part == Part.END ? row.to() : row.from();
			if (event.button == 0) {
				timeline.targets(screen.time(), edge, List.of(), row.spot(), part == Part.KEY ? key : Float.NaN);
				startDrag(new Grab(part, timeline.at(mouse) - edge, new boolean[1]), null);
			}
			screen.rows.pick(row.spot());
			if (part == Part.MIDDLE && !row.point()) timeline.scrub(this, event);
			else screen.scrub(key != null ? key : edge);
			if (event.button == 1) timeline.open(new KeyMenu(screen).entry(), event);
		}

		@Nullable
		private Rows.Row under(float mouse) {
			Rows.Row closest = screen.rows.all().stream().filter(line::has).min(Comparator.comparingDouble(row -> distance(row, mouse))).orElse(null);
			return closest != null && distance(closest, mouse) < (closest.point() ? 5 : 4) ? closest : null;
		}

		@Nullable
		private Float key(Rows.Row row, float mouse) {
			return row.keys().stream().filter(at -> at <= screen.length() + 0.0005F && Math.abs(timeline.x(at) - mouse) < 5)
				.min(Comparator.comparingDouble(at -> Math.abs(timeline.x(at) - mouse))).orElse(null);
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
			Rows.Row dragged = screen.rows.picked();
			float width = grab.part == Part.MIDDLE && !dragged.point() ? Math.min(dragged.to(), screen.length()) - dragged.from() : 0;
			float stuck = timeline.stick(to, width, event.isShiftDown() || event.isCtrlDown());
			// a stuck time must not round to the usual steps
			boolean fine = event.isShiftDown() || !Float.isNaN(stuck);
			if (!Float.isNaN(stuck)) to = stuck;
			switch (grab.part) {
				case START -> screen.rows.moveStart(to, fine);
				case MIDDLE -> screen.rows.move(to, fine);
				case END -> screen.rows.moveEnd(to, fine);
				case KEY -> {
					screen.rows.moveKey(Math.min(to, screen.length()), fine);
					timeline.landed(screen.time(), screen.time());
					return;
				}
			}
			Rows.Row row = screen.rows.picked();
			float end = Math.min(row.to(), screen.length());
			timeline.landed(grab.part == Part.END ? end : row.from(), grab.part == Part.START ? row.from() : end);
			if (grab.part == Part.MIDDLE && !row.point()) timeline.scrub(this, event);
			else screen.scrub(grab.part == Part.END ? row.to() : row.from());
		}

		@Override
		public void drawBackgroundAdditional(GUIContext context) {
			EditorTheme theme = EditorTheme.current();
			DrawerHelper.drawSolidRect(context.graphics, getPositionX(), getPositionY(), getSizeWidth(), getSizeHeight() - 1, theme.lane);
			Rows.Row picked = screen.rows.picked();
			for (Rows.Row row : screen.rows.all()) {
				if (!line.has(row) || row.from() >= screen.length() && !row.point()) continue;
				if (!row.point()) bar(context.graphics, row, row.equals(picked));
				else if (!screen.rows.errors(row).isEmpty())
					DrawerHelper.drawSolidRect(context.graphics, Math.round(timeline.x(row.from())) - 5, getPositionY(), 11, getSizeHeight() - 1,
						0xFF000000 | EditorTheme.ERROR);
			}
			timeline.playhead(context, this);
			// flush or the rects draw on top of the sprites
			context.graphics.flush();
			for (Rows.Row row : screen.rows.all()) {
				if (!line.has(row)) continue;
				if (row.point()) key(context.graphics, switch (line.kind) {
					case CAMERA -> icon(screen.rows.get().get(row.spot(), "easing"));
					case EFFECTS -> KeyIcon.EFFECT;
					default -> KeyIcon.LINEAR;
				}, row.from(), row.equals(picked));
				for (float at : row.keys()) key(context.graphics, icon(row, at), at, row.equals(picked) && Math.abs(at - screen.time()) < 0.0005F);
			}
		}

		private void bar(GuiGraphics graphics, Rows.Row row, boolean picked) {
			EditorTheme theme = EditorTheme.current();
			int from = Math.round(timeline.x(row.from()));
			int wide = Math.max(2, Math.round(timeline.x(Math.min(row.to(), screen.length()))) - from - 1);
			float top = getPositionY(), high = getSizeHeight() - 1;
			int color = switch (line.kind) {
				case HITBOXES -> theme.hitPhase;
				case CONTACTS -> 0xFF000000 | theme.kinds.effect();
				default -> theme.phase;
			};
			if (!screen.rows.errors(row).isEmpty()) color = 0xFF000000 | EditorTheme.ERROR;
			DrawerHelper.drawSolidRect(graphics, from, top, wide, high, color);
			if (!picked) return;
			DrawerHelper.drawSolidRect(graphics, from, top, wide, 1, theme.selected);
			DrawerHelper.drawSolidRect(graphics, from, top + high - 1, wide, 1, theme.selected);
			DrawerHelper.drawSolidRect(graphics, from, top, 1, high, theme.selected);
			DrawerHelper.drawSolidRect(graphics, from + wide - 1, top, 1, high, theme.selected);
		}

		private KeyIcon icon(Rows.Row row, float at) {
			return icon(screen.rows.get().keys().get(row.spot(), at, "easing"));
		}

		private KeyIcon icon(@Nullable JsonElement written) {
			Easing easing = written instanceof JsonPrimitive p ? Easing.byName(p.getAsString()) : null;
			return easing == null ? KeyIcon.LINEAR : KeyIcon.of(easing);
		}

		private void key(GuiGraphics graphics, KeyIcon icon, float time, boolean picked) {
			if (time <= screen.length() + 0.0005F)
				graphics.blitSprite(picked ? icon.picked : icon.sprite, Math.round(timeline.x(time)) - 3, (int) getPositionY() + 1, 7, 7);
		}
	}
}
