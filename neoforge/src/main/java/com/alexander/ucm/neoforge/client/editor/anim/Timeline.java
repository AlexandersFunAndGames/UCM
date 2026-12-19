package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.util.DrawerHelper;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Stream;

final class Timeline extends UIElement {
	private static final ResourceLocation KEY = Constants.id("editor/keyframe"), SELECTED = Constants.id("editor/keyframe_selected"), LOCKED = Constants.id("editor/keyframe_locked");
	private static final int NAMES = 64, ROW = 11;
	private static final float SNAP = 0.025F;
	private static final int INSET = 5;

	private final AnimationScreen screen;
	private final ScrollerView rows = new ScrollerView();
	private final Label phaseNames = new Label();
	private final Phases phases = new Phases();
	private final UIElement hits, moves;
	@Nullable
	private Lane first;
	private float left, width = 1;
	private List<String> bones = List.of();
	@Nullable
	private Clip sorted;

	Timeline(AnimationScreen screen) {
		this.screen = screen;
		rows.layout(l -> l.flex(1).widthPercent(100));
		rows.viewPort.style(s -> s.backgroundTexture(IGuiTexture.EMPTY));
		rows.viewPort.layout(l -> l.paddingAll(0));
		Label name = new Label();
		name.setText("ucm.animator.tab.attack").layout(l -> l.width(NAMES).paddingLeft(2));
		name.addEventListener(UIEvents.MOUSE_DOWN, e -> screen.tab(AnimationScreen.Tab.HIT));
		hits = line(name, new HitLane());
		Label movement = new Label();
		movement.setText("ucm.animator.movement").layout(l -> l.width(NAMES).paddingLeft(2)).style(s -> s.tooltips(Component.translatable("ucm.animator.movement.tooltip")));
		moves = line(movement, new MoveLane());
		addChildren(new Ruler(), phases, hits, moves, rows);
	}

	void rebuild() {
		rows.clearAllScrollViewChildren();
		first = null;
		if (screen.clip() == null) return;
		row(null, null);
		sort();
		for (String bone : bones) {
			row(bone, null);
			if (!bone.equals(screen.bone())) continue;
			for (Kind kind : Kind.values()) row(bone, kind);
		}
	}

	private void sort() {
		List<String> all = screen.preview().bones();
		if (screen.clip() == sorted && bones.size() == all.size() && all.containsAll(bones)) return;
		sorted = screen.clip();
		bones = screen.mob() == null ? all : all.stream().sorted(Comparator.comparing(bone -> !sorted.animation().bones().containsKey(bone))).toList();
	}

	void showPhases() {
		rows.setDisplay(!screen.whole());
		phases.setDisplay(!screen.bands().isEmpty());
		phaseNames.style(s -> s.tooltips(Component.translatable("ucm.animator.phases.words"), Component.translatable(screen.mob() == null ? "ucm.animator.phases.tooltip" : "ucm.animator.phases.mob")));
		moves.setDisplay(screen.whole());
		hits.setDisplay(screen.bands().stream().anyMatch(Band::hit));
	}

	private void row(@Nullable String bone, @Nullable Kind kind) {
		Component name = bone != null && kind == null ? Preview.name(bone) : Component.translatable(bone == null ? "ucm.animator.all" : "ucm.animator." + kind.key());
		Label label = new Label();
		label.setText(kind == null && screen.bone().equals(bone) ? name.copy().withStyle(s -> s.withColor(EditorTheme.current().selected & 0xFFFFFF)) : name);
		label.layout(l -> l.width(NAMES).paddingLeft(kind == null ? 2 : 10));
		label.textStyle(s -> s.textWrap(TextWrap.HIDE));
		if (bone != null && screen.mob() != null) label.style(s -> s.tooltips(Component.literal(bone)));
		label.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			if (bone != null) screen.select(bone);
			if (kind != null) screen.kind(kind);
		});
		Lane lane = new Lane(bone, kind);
		if (first == null) first = lane;
		rows.addScrollViewChild(line(label, lane));
	}

	private static UIElement line(UIElement label, UIElement lane) {
		lane.layout(l -> l.flex(1).height(ROW));
		return new UIElement().layout(l -> l.widthPercent(100).height(ROW).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER)).addChildren(label, lane);
	}

	private float x(float time) {
		measure();
		return left + time / screen.length() * width;
	}

	private void measure() {
		if (screen.whole()) {
			left = getContentX() + NAMES + INSET;
			width = getContentWidth() - NAMES - INSET * 2;
			return;
		}
		if (first == null || first.getContentWidth() <= 0) return;
		left = first.getContentX() + INSET;
		width = first.getContentWidth() - INSET * 2;
	}

	private float time(float x, boolean fine) {
		measure();
		float time = Mth.clamp((x - left) / width, 0, 1) * screen.length();
		return snap(time, fine ? 0.001F : SNAP);
	}

	private static Component text(MutableComponent text) {
		return text.withStyle(s -> s.withFont(EditorTheme.current().font));
	}

	static float snap(float time, float step) {
		return Math.round(time / step) * step;
	}

	private void playhead(GUIContext context, UIElement in) {
		DrawerHelper.drawSolidRect(context.graphics, Math.round(x(screen.time())), in.getPositionY(), 1, in.getSizeHeight(), EditorTheme.current().playhead);
	}

	private void scrub(UIElement element, UIEvent event) {
		screen.scrub(time(element.getLocalMouse(event.x, event.y).x, event.isShiftDown()));
	}

	private final class Ruler extends UIElement {
		Ruler() {
			layout(l -> l.widthPercent(100).height(10));
			addEventListener(UIEvents.MOUSE_DOWN, e -> {
				if (e.button != 0 || first == null) return;
				scrub(this, e);
				startDrag(this, null);
			});
			addEventListener(UIEvents.DRAG_SOURCE_UPDATE, e -> scrub(this, e));
		}

		@Override
		public void drawBackgroundAdditional(GUIContext context) {
			if (first == null) return;
			GuiGraphics graphics = context.graphics;
			Font font = context.mc.font;
			float step = 0.05F;
			while (x(step) - x(0) < 24) step *= step < 0.1F || step > 0.4F ? 2 : 2.5F;
			for (int i = 0; i * step <= screen.length() + 0.001F; i++) {
				int x = Math.round(x(i * step));
				Component text = text(Component.literal(Clip.text(i * step)));
				graphics.drawString(font, text, Math.min(x - font.width(text) / 2, (int) (getPositionX() + getSizeWidth()) - font.width(text)), (int) getPositionY() + 1, EditorTheme.current().text, false);
			}
			graphics.drawString(font, text(Component.translatable("ucm.animator.clock", Clip.text(screen.time()))), (int) getPositionX() + 2, (int) getPositionY() + 1, EditorTheme.current().selected, false);
			playhead(context, this);
		}
	}

	private final class Phases extends UIElement {
		private record Dragged(Band band, Move move) {
		}

		Phases() {
			layout(l -> l.widthPercent(100).height(10));
			addChild(phaseNames.setText("ucm.animator.phases").layout(l -> l.width(NAMES).paddingLeft(2)));
			addEventListener(UIEvents.MOUSE_DOWN, e -> {
				if (e.button != 0 || first == null) return;
				float mouse = getLocalMouse(e.x, e.y).x, at = time(mouse, true);
				Band border = border(mouse);
				if (border != null) {
					if (!screen.onAttack()) screen.tab(AnimationScreen.Tab.HIT);
					startDrag(new Dragged(border, screen.attack().move()), null);
					return;
				}
				screen.bands().stream().filter(band -> band.at(at)).findFirst().ifPresent(screen::show);
			});
			addEventListener(UIEvents.DRAG_SOURCE_UPDATE, e -> {
				if (!(e.dragHandler.getDraggingObject() instanceof Dragged drag)) return;
				float from = drag.band.from();
				float to = Math.abs(e.x - e.dragStartX) < 3 ? drag.band.to() : time(getLocalMouse(e.x, e.y).x, true);
				screen.resizePhase(drag.move, drag.band.phase(), Math.min(Math.round((to - from) * 20), Mth.floor((screen.length() - from) * 20 + 0.01F)));
			});
		}

		@Nullable
		private Band border(float mouse) {
			if (screen.attack() == null) return null;
			return screen.bands().stream().filter(band -> band.to() <= screen.length() + 0.0005F && movable(band) && distance(band, mouse) < Math.min(4, (x(band.to()) - x(band.from())) / 3))
				.min(Comparator.comparingDouble(band -> distance(band, mouse))).orElse(null);
		}

		private float distance(Band band, float mouse) {
			return Math.abs(x(band.to()) - mouse);
		}

		private boolean movable(Band band) {
			if (screen.whole()) return band != screen.bands().getLast() && band.phase() >= 0 && !screen.attack().move().phases().get(band.phase()).land();
			return band != screen.bands().getLast() || screen.attack().move().length() == 0 && band.phase() == screen.attack().move().phases().size() - 1;
		}

		@Override
		public void drawBackgroundAdditional(GUIContext context) {
			if (first == null) return;
			Font font = context.mc.font;
			for (Band band : screen.bands()) {
				if (band.from() >= screen.length()) break;
				int from = Math.round(x(band.from())), to = Math.round(x(Math.min(band.to(), screen.length())));
				DrawerHelper.drawSolidRect(context.graphics, from, getPositionY(), to - from - 1, getSizeHeight() - 1, band.hit() ? EditorTheme.current().hitPhase : EditorTheme.current().phase);
				Component name = text(Component.literal(band.name())), full = band.full() == Float.POSITIVE_INFINITY ? name : text(Component.translatable(!screen.whole() && screen.attack() != null && screen.attack().move().phases().get(band.phase()).land() ? "ucm.animator.phase.land" : "ucm.animator.phase", band.name(), Math.round((band.to() - band.from()) * 20)));
				if (font.width(full) < to - from - 4) name = full;
				if (font.width(name) < to - from - 4) context.graphics.drawString(font, name, from + 2, (int) getPositionY() + 1, 0xFFFFFFFF, false);
				if (screen.onPhase(band)) DrawerHelper.drawSolidRect(context.graphics, from, getPositionY() + getSizeHeight() - 2, to - from - 1, 1, EditorTheme.current().selected);
			}
			playhead(context, this);
		}
	}

	private final class HitLane extends UIElement {
		private record Dragged(Band band, float[] at) {
		}

		HitLane() {
			addEventListener(UIEvents.MOUSE_DOWN, this::pressed);
			addEventListener(UIEvents.DRAG_SOURCE_UPDATE, this::dragged);
		}

		private Stream<Band> hits() {
			return screen.bands().stream().filter(Band::hit);
		}

		private void pressed(UIEvent event) {
			if (event.button > 1 || first == null) return;
			if (screen.whole()) {
				scrub(this, event);
				startDrag(this, null);
				return;
			}
			float mouse = getLocalMouse(event.x, event.y).x;
			Dragged key = hits().flatMap(band -> screen.attack().times(band.phase()).stream().map(at -> new Dragged(band, new float[] {at})))
				.min(Comparator.<Dragged>comparingDouble(near -> distance(near, mouse)).thenComparing(near -> near.band.phase() != screen.hitPhase())).filter(near -> distance(near, mouse) < 5).orElse(null);
			screen.tab(AnimationScreen.Tab.HIT);
			if (key != null) {
				screen.hitPhase(key.band.phase());
				screen.scrub(key.band.time(key.at[0]));
				if (event.button == 1) screen.hitKeys().delete();
				else startDrag(key, null);
			} else if (event.button == 0) {
				float at = time(mouse, true);
				hits().filter(band -> band.at(at)).findFirst().ifPresent(band -> screen.hitPhase(band.phase()));
				scrub(this, event);
				startDrag(this, null);
			}
		}

		private float distance(Dragged key, float mouse) {
			return Math.abs(x(key.band.time(key.at[0])) - mouse);
		}

		private void dragged(UIEvent event) {
			if (!(event.dragHandler.getDraggingObject() instanceof Dragged key)) {
				scrub(this, event);
				return;
			}
			float time = key.band.time(key.at[0]);
			if (Math.abs(event.x - event.dragStartX) < 3 && time == screen.time()) return;
			float to = key.band.progress(time(getLocalMouse(event.x, event.y).x, event.isShiftDown()));
			if (to == key.at[0] || !screen.attack().moveKey(key.band.phase(), key.at[0], to)) return;
			key.at[0] = to;
			screen.scrub(key.band.time(to));
			screen.changedAttack(() -> {
			});
		}

		@Override
		public void drawBackgroundAdditional(GUIContext context) {
			EditorTheme theme = EditorTheme.current();
			DrawerHelper.drawSolidRect(context.graphics, getPositionX(), getPositionY(), getSizeWidth(), getSizeHeight() - 1, theme.lane);
			if (first == null || screen.attack() == null) return;
			hits().filter(band -> band.from() < screen.length()).forEach(band -> {
				float from = x(band.from());
				DrawerHelper.drawSolidRect(context.graphics, from, getPositionY(), x(Math.min(band.to(), screen.length())) - from, getSizeHeight() - 1, screen.onAttack() ? theme.hitPhase : theme.pickedLane);
			});
			playhead(context, this);
			context.graphics.flush();
			hits().forEach(band -> {
				for (float at : screen.attack().times(band.phase())) {
					if (band.time(at) > Math.min(band.to(), screen.length()) + 0.0005F) continue;
					boolean picked = screen.onAttack() && band.phase() == screen.hitPhase() && Math.abs(band.time(at) - screen.time()) < 0.0005F;
					context.graphics.blitSprite(picked ? SELECTED : KEY, Math.round(x(band.time(at))) - 3, (int) getPositionY() + 1, 7, 7);
				}
			});
		}
	}

	private final class MoveLane extends UIElement {
		private record Dragged(Band band, float[] at) {
		}

		MoveLane() {
			addEventListener(UIEvents.MOUSE_DOWN, this::pressed);
			addEventListener(UIEvents.DRAG_SOURCE_UPDATE, this::dragged);
		}

		private Stream<Dragged> keys() {
			return screen.bands().stream().filter(band -> band.phase() >= 0).flatMap(band -> screen.attack().spots(band.phase()).stream()
				.filter(key -> band.time(key.at()) <= band.to() + 0.0005F).map(key -> new Dragged(band, new float[] {key.at()})));
		}

		private float distance(Dragged key, float mouse) {
			return Math.abs(x(key.band.time(key.at[0])) - mouse);
		}

		private void pressed(UIEvent event) {
			if (event.button > 1) return;
			float mouse = getLocalMouse(event.x, event.y).x;
			Dragged key = keys().min(Comparator.comparingDouble(near -> distance(near, mouse))).filter(near -> distance(near, mouse) < 5).orElse(null);
			if (key != null) {
				screen.moveKeys().go(key.band.phase(), key.at[0]);
				if (event.button == 1) screen.moveKeys().delete();
				else startDrag(key, null);
			} else if (event.button == 0) {
				scrub(this, event);
				startDrag(this, null);
			}
		}

		private void dragged(UIEvent event) {
			if (!(event.dragHandler.getDraggingObject() instanceof Dragged key)) {
				scrub(this, event);
				return;
			}
			if (Math.abs(event.x - event.dragStartX) < 3) return;
			int ticks = Math.max(1, Math.round((key.band.full() - key.band.from()) * 20));
			float to = (float) Math.round(key.band.progress(Math.min(time(getLocalMouse(event.x, event.y).x, true), key.band.to())) * ticks) / ticks;
			if (Math.abs(to - key.at[0]) > 0.0005F && screen.moveKeys().retime(key.at[0], to)) key.at[0] = to;
		}

		@Override
		public void drawBackgroundAdditional(GUIContext context) {
			EditorTheme theme = EditorTheme.current();
			DrawerHelper.drawSolidRect(context.graphics, getPositionX(), getPositionY(), getSizeWidth(), getSizeHeight() - 1, theme.lane);
			if (screen.attack() == null) return;
			for (Band band : screen.bands()) {
				Move.Movement movement = band.phase() < 0 ? null : screen.attack().move().phases().get(band.phase()).movement();
				if (movement == null || movement.keys().isEmpty() && movement.impulse().equals(Vec3.ZERO)) continue;
				int from = Math.round(x(band.from())), to = Math.round(x(band.to()));
				DrawerHelper.drawSolidRect(context.graphics, from, getPositionY(), to - from - 1, getSizeHeight() - 1, theme.pickedLane);
				if (!movement.keys().isEmpty()) continue;
				DrawerHelper.drawSolidRect(context.graphics, from, getPositionY(), 2, getSizeHeight() - 1, theme.selected);
				Vec3 push = movement.impulse();
				Component full = text(Component.translatable("ucm.animator.movement.push", Clip.text((float) push.x), Clip.text((float) push.y), Clip.text((float) push.z))), brief = text(Component.translatable("ucm.animator.movement.push.short"));
				Component shown = context.mc.font.width(full) < to - from - 6 ? full : brief;
				if (context.mc.font.width(shown) < to - from - 6) context.graphics.drawString(context.mc.font, shown, from + 4, (int) getPositionY() + 1, theme.text, false);
			}
			playhead(context, this);
			context.graphics.flush();
			Move.Spot current = screen.moveKeys().current();
			keys().forEach(key -> {
				boolean picked = current != null && key.band.phase() == screen.movePhase() && current.at() == key.at[0];
				context.graphics.blitSprite(picked ? SELECTED : KEY, Math.round(x(key.band.time(key.at[0]))) - 3, (int) getPositionY() + 1, 7, 7);
			});
		}
	}

	private final class Lane extends UIElement {
		@Nullable
		private final String bone;
		@Nullable
		private final Kind kind;

		private record Dragged(List<Clip.Track> tracks, float[] time) {
		}

		Lane(@Nullable String bone, @Nullable Kind kind) {
			this.bone = bone;
			this.kind = kind;
			addEventListener(UIEvents.MOUSE_DOWN, this::pressed);
			addEventListener(UIEvents.DRAG_SOURCE_UPDATE, this::dragged);
		}

		private void pressed(UIEvent event) {
			float key = keyNear(getLocalMouse(event.x, event.y).x);
			if (event.button == 1 && !Float.isNaN(key)) screen.deleteKeys(at(key), key);
			if (event.button != 0) return;
			if (Float.isNaN(key)) {
				scrub(this, event);
				startDrag(this, null);
			} else {
				screen.scrub(key);
				startDrag(new Dragged(at(key), new float[] {key}), null);
			}
			if (kind != null) screen.kind(kind);
			if (bone != null) screen.select(bone);
		}

		private void dragged(UIEvent event) {
			if (!(event.dragHandler.getDraggingObject() instanceof Dragged drag)) {
				scrub(this, event);
				return;
			}
			if (Math.abs(event.x - event.dragStartX) < 3 && drag.time[0] == screen.time()) return;
			float to = time(getLocalMouse(event.x, event.y).x, event.isShiftDown());
			if (screen.moveKeys(drag.tracks, drag.time[0], to)) drag.time[0] = to;
		}

		private float keyNear(float mouse) {
			float best = Float.NaN, distance = 5;
			for (float key : times()) {
				if (Math.abs(x(key) - mouse) >= distance) continue;
				distance = Math.abs(x(key) - mouse);
				best = key;
			}
			return best;
		}

		private Stream<Clip.Track> tracks() {
			return screen.clip().tracks().stream().filter(track -> (bone == null || track.bone().equals(bone)) && (kind == null || track.kind() == kind));
		}

		private List<Clip.Track> at(float key) {
			return tracks().filter(track -> screen.clip().editable(track.bone(), track.kind()) && !Float.isNaN(screen.clip().keyAt(track.bone(), track.kind(), key))).toList();
		}

		private TreeSet<Float> times() {
			TreeSet<Float> times = new TreeSet<>();
			tracks().forEach(track -> times.addAll(screen.clip().times(track.bone(), track.kind())));
			return times;
		}

		@Override
		public void drawBackgroundAdditional(GUIContext context) {
			boolean picked = screen.bone().equals(bone) && (kind == null || kind == screen.kind());
			DrawerHelper.drawSolidRect(context.graphics, getPositionX(), getPositionY(), getSizeWidth(), getSizeHeight() - 1, picked ? EditorTheme.current().pickedLane : EditorTheme.current().lane);
			if (screen.clip() == null) return;
			playhead(context, this);
			context.graphics.flush();
			for (float key : times()) {
				boolean at = picked && Math.abs(key - screen.time()) < 0.0005F;
				boolean locked = kind != null && !screen.clip().editable(bone, kind);
				context.graphics.blitSprite(locked ? LOCKED : at ? SELECTED : KEY, Math.round(x(key)) - 3, (int) getPositionY() + 1, 7, 7);
			}
		}
	}
}
