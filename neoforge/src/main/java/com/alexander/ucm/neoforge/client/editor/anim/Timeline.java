package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.neoforge.client.anim.MobPose;
import com.alexander.ucm.neoforge.client.anim.ModelAnimator;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.VanillaSpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.util.DrawerHelper;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

final class Timeline extends UIElement {
	private static final ResourceLocation KEY = Constants.id("editor/keyframe"), SELECTED = Constants.id("editor/keyframe_selected"), LOCKED = Constants.id("editor/keyframe_locked");
	static final VanillaSpriteTexture OPEN = VanillaSpriteTexture.of(Constants.id("editor/arrow_down")), CLOSED = VanillaSpriteTexture.of(Constants.id("editor/arrow_right"));
	private static final int NAMES = 64, WIDEST = 110, ROW = 11;
	private static final int MANY = 20;
	private static final float SNAP = 0.025F;
	private static final int INSET = 5;

	private final AnimationScreen screen;
	private final ScrollerView rows = new ScrollerView();
	private final Label phaseNames = new Label(), attackName = new Label(), movementName = new Label();
	private final Phases phases = new Phases();
	private final HitLane hitLane = new HitLane(-1);
	private final UIElement hits, moves;
	@Nullable
	private UIElement first;
	private float left, width = 1;
	private int names = NAMES;
	private List<String> bones = List.of();
	private Map<String, String> parents = Map.of();
	private Set<String> folders = Set.of();
	@Nullable
	private Clip sorted;
	private final Map<EntityType<?>, Set<String>> opened = new HashMap<>();
	private Set<String> open = Set.of();
	private String shown = "";
	private List<Integer> boxes = List.of();
	private final List<Label> boxNames = new ArrayList<>();
	@Nullable
	private UIElement target;

	Timeline(AnimationScreen screen) {
		this.screen = screen;
		rows.layout(l -> l.flex(1).widthPercent(100));
		rows.viewPort.style(s -> s.backgroundTexture(IGuiTexture.EMPTY));
		rows.viewPort.layout(l -> l.paddingAll(0));
		attackName.setText("ucm.animator.tab.attack").layout(l -> l.width(NAMES).paddingLeft(2));
		attackName.addEventListener(UIEvents.MOUSE_DOWN, e -> screen.tab(AnimationScreen.Tab.HIT));
		hits = line(attackName, hitLane);
		movementName.setText("ucm.animator.movement").layout(l -> l.width(NAMES).paddingLeft(2)).style(s -> s.tooltips(Component.translatable("ucm.animator.movement.tooltip")));
		moves = line(movementName, new MoveLane());
		addChildren(new Ruler(), phases, hits, moves, rows);
	}

	void rebuild() {
		float scrolled = rows.verticalScroller.getNormalizedValue() * Math.max(0, rows.getContainerHeight() - rows.viewPort.getContentHeight());
		rows.clearAllScrollViewChildren();
		first = null;
		target = null;
		boxNames.clear();
		boxes = boxes();
		if (screen.clip() == null) return;
		sort();
		widen();
		if (screen.shownHit() != null) {
			for (int i = 0; i < boxes.get(1); i++) boxRow(i);
		} else if (!screen.onHits()) {
			row(null, null);
			boolean moved = reveal();
			for (String bone : bones) {
				if (isHidden(bone)) continue;
				UIElement row = row(bone, null);
				if (!bone.equals(screen.bone())) continue;
				if (moved) target = row;
				for (Kind kind : Kind.values()) row(bone, kind);
			}
		}
		float hidden = rows.viewContainer.getChildren().size() * ROW - rows.viewPort.getContentHeight();
		rows.verticalScroller.setNormalizedValue(hidden <= 0 ? 0 : Math.min(1, scrolled / hidden));
	}

	private void sort() {
		Set<String> doubles = screen.preview().doubles(), keyed = screen.clip().animation().bones().keySet();
		List<String> all = screen.preview().bones().stream().filter(bone -> !doubles.contains(bone) || keyed.contains(bone)).toList();
		if (screen.clip() == sorted && bones.size() == all.size() && all.containsAll(bones)) return;
		sorted = screen.clip();
		parents = new HashMap<>(screen.preview().parents());
		parents.keySet().removeAll(ModelAnimator.ITEMS);
		folders = new HashSet<>(parents.values());
		List<String> order = screen.mob() == null ? all : all.stream().sorted(Comparator.comparing(bone -> keyed.stream().noneMatch(key -> key.equals(bone) || MobPose.under(parents, key, bone)))).toList();
		bones = new ArrayList<>();
		nest(null, order);
	}

	private void widen() {
		names = NAMES;
		if (screen.mob() != null && !folders.isEmpty()) {
			Minecraft mc = Minecraft.getInstance();
			int widest = bones.stream().mapToInt(bone -> indent(bone) + mc.font.width(text(Preview.name(bone).copy())) + 3).max().orElse(0);
			names = Mth.clamp(widest, NAMES, Math.max(NAMES, Math.min(WIDEST, mc.getWindow().getGuiScaledWidth() / 4)));
		}
		Stream.of(phaseNames, attackName, movementName).forEach(label -> label.layout(l -> l.width(names)));
	}

	private void nest(@Nullable String parent, List<String> order) {
		for (String bone : order) {
			if (!Objects.equals(parents.get(bone), parent)) continue;
			bones.add(bone);
			nest(bone, order);
		}
	}

	private boolean reveal() {
		Set<String> before = open;
		List<String> roots = bones.stream().filter(bone -> !parents.containsKey(bone)).toList();
		open = opened.computeIfAbsent(screen.mob(), mob -> new HashSet<>(bones.size() <= MANY ? folders : roots.size() == 1 ? roots : List.of()));
		if (open == before && shown.equals(screen.bone())) return false;
		shown = screen.bone();
		for (String at = parents.get(shown); at != null; at = parents.get(at)) open.add(at);
		return true;
	}

	private boolean isHidden(String bone) {
		for (String at = parents.get(bone); at != null; at = parents.get(at)) if (!open.contains(at)) return true;
		return false;
	}

	@Override
	public void screenTick() {
		super.screenTick();
		if (target == null || target.getSizeHeight() <= 0) return;
		rows.scrollToChild(target);
		target = null;
	}

	void showPhases() {
		rows.setDisplay(!screen.whole());
		phases.setDisplay(!screen.bands().isEmpty());
		phaseNames.style(s -> s.tooltips(Component.translatable("ucm.animator.phases.words"), Component.translatable(screen.mob() == null ? "ucm.animator.phases.tooltip" : "ucm.animator.phases.mob")));
		moves.setDisplay(screen.whole());
		hits.setDisplay(screen.bands().stream().anyMatch(Band::hit));
		if (!boxes().equals(boxes)) rebuild();
		for (int i = 0; i < boxNames.size(); i++) boxNames.get(i).setText(boxName(i));
	}

	private Component boxName(int box) {
		Component name = Component.translatable("ucm.animator.hitbox", box + 1);
		return screen.hitKeys().box() == box ? name.copy().withStyle(s -> s.withColor(EditorTheme.current().selected & 0xFFFFFF)) : name;
	}

	private List<Integer> boxes() {
		return screen.shownHit() == null ? List.of() : List.of(screen.hitPhase(), screen.attack().move().phases().get(screen.hitPhase()).hits().size());
	}

	private void boxRow(int box) {
		Label label = new Label();
		label.setText(boxName(box));
		boxNames.add(label);
		label.layout(l -> l.width(names).paddingLeft(2));
		label.textStyle(s -> s.textWrap(TextWrap.HIDE));
		label.addEventListener(UIEvents.MOUSE_DOWN, e -> screen.hitKeys().pick(box));
		HitLane lane = new HitLane(box);
		if (first == null) first = lane;
		rows.addScrollViewChild(line(label, lane));
	}

	private UIElement row(@Nullable String bone, @Nullable Kind kind) {
		Component name = bone != null && kind == null ? Preview.name(bone) : Component.translatable(bone == null ? "ucm.animator.all" : "ucm.animator." + kind.key());
		Label label = new Label();
		label.setText(kind == null && screen.bone().equals(bone) ? name.copy().withStyle(s -> s.withColor(EditorTheme.current().selected & 0xFFFFFF)) : name);
		int indent = bone == null ? 2 : indent(bone);
		label.layout(l -> l.width(names).paddingLeft(kind == null ? indent : Math.min(indent + 8, 30)));
		if (bone != null && kind == null && folders.contains(bone)) label.addChild(arrow(bone, indent - 8));
		label.textStyle(s -> s.textWrap(TextWrap.HIDE));
		if (bone != null && screen.mob() != null) label.style(s -> s.tooltips(Component.literal(bone)));
		label.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			if (bone != null) screen.select(bone);
			if (kind != null) screen.kind(kind);
		});
		Lane lane = new Lane(bone, kind);
		if (first == null) first = lane;
		UIElement row = line(label, lane);
		rows.addScrollViewChild(row);
		return row;
	}

	private int indent(String bone) {
		if (parents.isEmpty()) return 2;
		int depth = 0;
		for (String at = parents.get(bone); at != null && depth < 8; at = parents.get(at)) depth++;
		return 9 + depth * 2;
	}

	private UIElement arrow(String bone, int left) {
		UIElement arrow = new UIElement().layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(left).top(2).width(7).height(7));
		arrow.style(s -> s.backgroundTexture((open.contains(bone) ? OPEN : CLOSED).copy().setColor(EditorTheme.current().text)));
		arrow.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			e.stopPropagation();
			if (!open.remove(bone)) open.add(bone);
			rebuild();
		});
		return arrow;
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
			left = getContentX() + names + INSET;
			width = getContentWidth() - names - INSET * 2;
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
		private final int box;

		private record Dragged(Band band, float[] at) {
		}

		HitLane(int box) {
			this.box = box;
			addEventListener(UIEvents.MOUSE_DOWN, this::pressed);
			addEventListener(UIEvents.DRAG_SOURCE_UPDATE, this::dragged);
		}

		private Stream<Band> hits() {
			return screen.bands().stream().filter(band -> band.hit() && (box < 0 || band.phase() == screen.hitPhase()));
		}

		private int box(Band band) {
			return box >= 0 ? box : band.phase() == screen.hitPhase() ? screen.hitKeys().box() : 0;
		}

		private void pressed(UIEvent event) {
			if (event.button > 1 || first == null) return;
			if (screen.whole()) {
				scrub(this, event);
				startDrag(this, null);
				return;
			}
			float mouse = getLocalMouse(event.x, event.y).x;
			Dragged key = hits().flatMap(band -> screen.attack().times(band.phase(), box(band)).stream().map(at -> new Dragged(band, new float[] {at})))
				.min(Comparator.<Dragged>comparingDouble(near -> distance(near, mouse)).thenComparing(near -> near.band.phase() != screen.hitPhase())).filter(near -> distance(near, mouse) < 5).orElse(null);
			screen.tab(AnimationScreen.Tab.HIT);
			if (key != null) {
				screen.hitPhase(key.band.phase());
				screen.scrub(key.band.time(key.at[0]));
				if (event.button == 0) startDrag(key, null);
				if (box >= 0) screen.hitKeys().pick(box);
				if (event.button == 1) screen.hitKeys().delete();
			} else if (event.button == 0) {
				float at = time(mouse, true);
				hits().filter(band -> band.at(at)).findFirst().ifPresent(band -> screen.hitPhase(band.phase()));
				scrub(this, event);
				startDrag(this, null);
				if (box >= 0) screen.hitKeys().pick(box);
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
			if (to == key.at[0] || !screen.attack().moveKey(key.band.phase(), box(key.band), key.at[0], to)) return;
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
			boolean picked = screen.onAttack() && (box < 0 || screen.hitKeys().box() == box);
			hits().filter(band -> band.from() < screen.length()).forEach(band -> {
				float from = x(band.from());
				DrawerHelper.drawSolidRect(context.graphics, from, getPositionY(), x(Math.min(band.to(), screen.length())) - from, getSizeHeight() - 1, picked ? theme.hitPhase : theme.pickedLane);
			});
			playhead(context, this);
			context.graphics.flush();
			hits().forEach(band -> {
				for (float at : screen.attack().times(band.phase(), box(band))) {
					if (band.time(at) > Math.min(band.to(), screen.length()) + 0.0005F) continue;
					boolean now = picked && band.phase() == screen.hitPhase() && Math.abs(band.time(at) - screen.time()) < 0.0005F;
					context.graphics.blitSprite(now ? SELECTED : KEY, Math.round(x(band.time(at))) - 3, (int) getPositionY() + 1, 7, 7);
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
			if (bone != null && kind == null && folders.contains(bone) && !open.contains(bone)) drawInside(context.graphics);
			for (float key : times()) {
				boolean at = picked && Math.abs(key - screen.time()) < 0.0005F;
				boolean locked = kind != null && !screen.clip().editable(bone, kind);
				context.graphics.blitSprite(locked ? LOCKED : at ? SELECTED : KEY, Math.round(x(key)) - 3, (int) getPositionY() + 1, 7, 7);
			}
		}

		private void drawInside(GuiGraphics graphics) {
			RenderSystem.enableBlend();
			graphics.setColor(1, 1, 1, 0.4F);
			screen.clip().tracks().stream().filter(track -> MobPose.under(parents, track.bone(), bone)).flatMap(track -> screen.clip().times(track.bone(), track.kind()).stream()).distinct()
				.forEach(key -> graphics.blitSprite(KEY, Math.round(x(key)) - 3, (int) getPositionY() + 1, 7, 7));
			graphics.setColor(1, 1, 1, 1);
		}
	}
}
