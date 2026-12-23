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
import com.lowdragmc.lowdraglib2.gui.ui.elements.Menu;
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
import org.joml.Vector2f;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

final class Timeline extends UIElement {
	private static final ResourceLocation LOCKED = Constants.id("editor/keyframe_locked");
	static final VanillaSpriteTexture OPEN = VanillaSpriteTexture.of(Constants.id("editor/arrow_down")), CLOSED = VanillaSpriteTexture.of(Constants.id("editor/arrow_right"));
	private static final int NAMES = 64, WIDEST = 110;
	static final int ROW = 11;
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
	int names = NAMES;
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
	private final List<Lane> lanes = new ArrayList<>();
	private final RowLanes rowLanes;
	@Nullable
	private Box box;
	@Nullable
	private Menu<?, ?> menu;

	Timeline(AnimationScreen screen) {
		this.screen = screen;
		rowLanes = new RowLanes(screen, this);
		rows.layout(l -> l.flex(1).widthPercent(100));
		rows.viewPort.style(s -> s.backgroundTexture(IGuiTexture.EMPTY));
		rows.viewPort.layout(l -> l.paddingAll(0));
		attackName.setText("ucm.animator.tab.attack").layout(l -> l.width(NAMES).paddingLeft(2));
		attackName.addEventListener(UIEvents.MOUSE_DOWN, e -> screen.tab(Tab.HIT));
		hits = line(attackName, hitLane);
		movementName.setText("ucm.animator.movement").layout(l -> l.width(NAMES).paddingLeft(2)).style(s -> s.tooltips(Component.translatable("ucm.animator.movement.tooltip")));
		moves = line(movementName, new MoveLane());
		addChildren(new Ruler(), phases, hits, moves, rows);
	}

	void rebuild() {
		float scrolled = rows.verticalScroller.getNormalizedValue() * Math.max(0, rows.getContainerHeight() - rows.viewPort.getContentHeight());
		rows.clearAllScrollViewChildren();
		if (menu != null) menu.close();
		first = null;
		target = null;
		boxNames.clear();
		lanes.clear();
		rowLanes.clear();
		boxes = boxes();
		if (screen.clip() == null) return;
		sort();
		widen();
		if (screen.shownHit() != null) {
			for (int i = 0; i < boxes.get(1); i++) boxRow(i);
		} else if (!screen.onHits()) {
			rowLanes.build(rows);
			row(null, null);
			boolean moved = reveal();
			for (String bone : bones) {
				if (isHidden(bone)) continue;
				UIElement row = row(bone, null);
				if (!bone.equals(screen.bone())) continue;
				row.setId("bone_row");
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
		int widest = rowLanes.widest();
		if (screen.mob() != null && !folders.isEmpty()) {
			Minecraft mc = Minecraft.getInstance();
			widest = Math.max(widest, bones.stream().mapToInt(bone -> indent(bone) + mc.font.width(text(Preview.name(bone).copy())) + 3).max().orElse(0));
		}
		names = Mth.clamp(widest, NAMES, Math.max(NAMES, Math.min(WIDEST, screen.width / 4)));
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
		rowLanes.refresh();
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
		if (!boxes().equals(boxes) || rowLanes.outdated()) rebuild();
		rowLanes.refresh();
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
		if (bone == null) label.style(s -> s.tooltips(pickingHelp()));
		label.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			screen.boneKeys().row(kind == null ? bone : null);
			if (bone != null) screen.select(bone);
			if (kind != null) screen.kind(kind);
		});
		Lane lane = new Lane(bone, kind);
		lanes.add(lane);
		if (first == null) first = lane;
		UIElement row = line(label, lane);
		rows.addScrollViewChild(row);
		return row;
	}

	static Component[] pickingHelp() {
		return Stream.of("click", "box", "stretch", "copy", "menu").map(line -> Component.translatable("ucm.animator.keys.help." + line)).toArray(Component[]::new);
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

	static UIElement line(UIElement label, UIElement lane) {
		lane.layout(l -> l.flex(1).height(ROW));
		return new UIElement().layout(l -> l.widthPercent(100).height(ROW).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER)).addChildren(label, lane);
	}

	float x(float time) {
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

	float at(float x) {
		measure();
		return (x - left) / width * screen.length();
	}

	private float time(float x, boolean fine) {
		return snap(Mth.clamp(at(x), 0, screen.length()), fine ? 0.001F : SNAP);
	}

	static Component text(MutableComponent text) {
		return text.withStyle(s -> s.withFont(EditorTheme.current().font));
	}

	static float snap(float time, float step) {
		return Math.round(time / step) * step;
	}

	void playhead(GUIContext context, UIElement in) {
		DrawerHelper.drawSolidRect(context.graphics, Math.round(x(screen.time())), in.getPositionY(), 1, in.getSizeHeight(), EditorTheme.current().playhead);
	}

	void scrub(UIElement element, UIEvent event) {
		screen.scrub(time(element.getLocalMouse(event.x, event.y).x, event.isShiftDown()));
	}

	void open(KeyMenu items, UIEvent event) {
		if (items.isEmpty()) return;
		UIElement root = getModularUI().ui.rootElement;
		Vector2f at = root.worldToLocalLayoutOffset(new Vector2f(event.x, event.y));
		menu = items.build().setOnClose(() -> menu = null);
		root.addChild(menu.layout(l -> l.left(at.x).top(at.y)));
	}

	boolean pressed(int key) {
		if (menu == null) return false;
		menu.close();
		return key == GLFW.GLFW_KEY_ESCAPE;
	}

	boolean isDragging() {
		return getModularUI().getDragHandler().isDragging();
	}

	private final class Ruler extends UIElement {
		Ruler() {
			setId("ruler").layout(l -> l.widthPercent(100).height(10));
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
					if (!screen.onAttack()) screen.tab(Tab.HIT);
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
			if (event.button > 1 || first == null || isDragging()) return;
			if (screen.whole()) {
				scrub(this, event);
				startDrag(this, null);
				return;
			}
			float mouse = getLocalMouse(event.x, event.y).x;
			Dragged key = hits().flatMap(band -> screen.attack().times(band.phase(), box(band)).stream().map(at -> new Dragged(band, new float[] {at})))
				.min(Comparator.<Dragged>comparingDouble(near -> distance(near, mouse)).thenComparing(near -> near.band.phase() != screen.hitPhase())).filter(near -> distance(near, mouse) < 5).orElse(null);
			screen.tab(Tab.HIT);
			if (key != null) {
				screen.hitPhase(key.band.phase());
				screen.scrub(key.band.time(key.at[0]));
				if (event.button == 0) startDrag(key, null);
				if (box >= 0) screen.hitKeys().pick(box);
			} else {
				float at = time(mouse, true);
				hits().filter(band -> band.at(at)).findFirst().ifPresent(band -> screen.hitPhase(band.phase()));
				scrub(this, event);
				if (event.button == 0) startDrag(this, null);
				if (box >= 0) screen.hitKeys().pick(box);
			}
			if (event.button == 1) open(new KeyMenu(screen).hit(), event);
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
					context.graphics.blitSprite(now ? KeyIcon.LINEAR.picked : KeyIcon.LINEAR.sprite, Math.round(x(band.time(at))) - 3, (int) getPositionY() + 1, 7, 7);
				}
			});
		}
	}

	private final class MoveLane extends UIElement {
		private record Dragged(Band band, KeyIcon icon, float[] at) {
		}

		MoveLane() {
			addEventListener(UIEvents.MOUSE_DOWN, this::pressed);
			addEventListener(UIEvents.DRAG_SOURCE_UPDATE, this::dragged);
		}

		private Stream<Dragged> keys() {
			return screen.bands().stream().filter(band -> band.phase() >= 0).flatMap(band -> screen.attack().spots(band.phase()).stream()
				.filter(key -> band.time(key.at()) <= band.to() + 0.0005F).map(key -> new Dragged(band, KeyIcon.of(key.easing()), new float[] {key.at()})));
		}

		private float distance(Dragged key, float mouse) {
			return Math.abs(x(key.band.time(key.at[0])) - mouse);
		}

		private void pressed(UIEvent event) {
			if (event.button > 1 || isDragging()) return;
			float mouse = getLocalMouse(event.x, event.y).x;
			Dragged key = keys().min(Comparator.comparingDouble(near -> distance(near, mouse))).filter(near -> distance(near, mouse) < 5).orElse(null);
			if (key != null) {
				screen.moveKeys().go(key.band.phase(), key.at[0]);
				if (event.button == 0) startDrag(key, null);
			} else {
				scrub(this, event);
				if (event.button == 0) startDrag(this, null);
			}
			if (event.button == 1) open(new KeyMenu(screen).movement(), event);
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
				context.graphics.blitSprite(picked ? key.icon.picked : key.icon.sprite, Math.round(x(key.band.time(key.at[0]))) - 3, (int) getPositionY() + 1, 7, 7);
			});
		}
	}

	private final class Box {
		private final Set<Clip.Key> before;
		private final float x, y;
		private float toX, toY;

		private Box(Set<Clip.Key> before, Vector2f mouse) {
			this.before = before;
			x = toX = mouse.x;
			y = toY = mouse.y - rows.viewContainer.getPositionY();
		}

		private void drag(Vector2f mouse) {
			toX = mouse.x;
			toY = mouse.y - rows.viewContainer.getPositionY();
			Set<Clip.Key> inside = new HashSet<>(before);
			for (Lane lane : lanes) {
				float top = lane.getPositionY() - rows.viewContainer.getPositionY();
				if (top > Math.max(y, toY) || top + ROW < Math.min(y, toY)) continue;
				for (Lane.Marker marker : lane.markers()) {
					if (x(marker.time) > Math.min(x, toX) - 3 && x(marker.time) < Math.max(x, toX) + 3) inside.addAll(marker.keys);
				}
			}
			screen.boneKeys().set(inside);
		}

		private void draw(GUIContext context) {
			float above = rows.viewContainer.getPositionY(), port = rows.viewPort.getPositionY();
			float left = Math.max(Math.min(x, toX), first.getPositionX()), right = Math.min(Math.max(x, toX), first.getPositionX() + first.getSizeWidth());
			float top = Math.max(Math.min(y, toY) + above, port), bottom = Math.min(Math.max(y, toY) + above, port + rows.viewPort.getSizeHeight());
			if (right - left < 1 || bottom - top < 1) return;
			int color = EditorTheme.current().selected;
			DrawerHelper.drawSolidRect(context.graphics, left, top, right - left, bottom - top, color & 0xFFFFFF | 0x30000000);
			DrawerHelper.drawSolidRect(context.graphics, left, top, right - left, 1, color);
			DrawerHelper.drawSolidRect(context.graphics, left, bottom - 1, right - left, 1, color);
			DrawerHelper.drawSolidRect(context.graphics, left, top, 1, bottom - top, color);
			DrawerHelper.drawSolidRect(context.graphics, right - 1, top, 1, bottom - top, color);
		}
	}

	@Override
	protected void drawChildren(GUIContext context) {
		super.drawChildren(context);
		if (box != null) box.draw(context);
	}

	private final class Lane extends UIElement {
		@Nullable
		private final String bone;
		@Nullable
		private final Kind kind;
		private List<Marker> markers = List.of();
		private int read;
		@Nullable
		private Marker clicked;

		private record Marker(float time, List<Clip.Key> keys, KeyIcon icon) {
		}

		Lane(@Nullable String bone, @Nullable Kind kind) {
			this.bone = bone;
			this.kind = kind;
			addEventListener(UIEvents.MOUSE_DOWN, this::pressed);
			addEventListener(UIEvents.DRAG_SOURCE_UPDATE, this::dragged);
			addEventListener(UIEvents.DRAG_END, this::dropped);
		}

		private void pressed(UIEvent event) {
			if (event.button == 1 && !isDragging()) rightClicked(event);
			if (event.button != 0) return;
			Vector2f mouse = getLocalMouse(event.x, event.y);
			Marker near = near(mouse.x);
			BoneKeys keys = screen.boneKeys();
			clicked = null;
			if (event.isShiftDown() || event.isCtrlDown()) {
				if (near == null) {
					box = new Box(event.isCtrlDown() ? Set.copyOf(keys.picked()) : Set.of(), mouse);
					startDrag(box, null);
				} else if (keys.toggle(near.keys)) {
					startDrag(keys.new Drag(keys.picked(), near.time), null);
				}
				return;
			}
			if (near == null) {
				scrub(this, event);
				startDrag(this, null);
				pick(null);
				return;
			}
			screen.scrub(near.time);
			if (keys.several() && isPicked(near)) clicked = near;
			startDrag(keys.new Drag(clicked == null ? keys.together(near.keys) : keys.picked(), near.time), null);
			if (clicked == null) pick(near);
		}

		private void rightClicked(UIEvent event) {
			screen.tab(Tab.BONES);
			BoneKeys keys = screen.boneKeys();
			Marker near = near(getLocalMouse(event.x, event.y).x);
			if (near == null) {
				scrub(this, event);
				near = near(x(screen.time()));
			}
			if (near != null && near.keys.isEmpty()) return;
			boolean along = !keys.several() && !screen.bone().equals(bone), picked = near != null && !along && isPicked(near);
			if (near != null) screen.scrub(near.time);
			if (!picked) pick(near);
			List<Clip.Key> row = markers().stream().flatMap(marker -> keys.together(marker.keys).stream()).distinct().toList();
			KeyMenu items = new KeyMenu(screen);
			open(near == null ? items.spot(bone, kind, row) : items.key(bone, row), event);
		}

		private void pick(@Nullable Marker marker) {
			screen.boneKeys().row(kind == null ? bone : null);
			if (kind != null) screen.kind(kind);
			if (bone != null) screen.select(bone);
			else if (marker != null) screen.boneKeys().set(marker.keys);
		}

		private void dragged(UIEvent event) {
			Vector2f mouse = getLocalMouse(event.x, event.y);
			switch (event.dragHandler.getDraggingObject()) {
				case Box drawn -> drawn.drag(mouse);
				case BoneKeys.Drag drag -> {
					if (!drag.moved() && Math.abs(event.x - event.dragStartX) < 3) return;
					clicked = null;
					float to = time(mouse.x, event.isShiftDown());
					if (event.isAltDown()) drag.stretch(to);
					else drag.move(to);
				}
				default -> scrub(this, event);
			}
		}

		private void dropped(UIEvent event) {
			box = null;
			if (clicked != null) pick(clicked);
			clicked = null;
		}

		@Nullable
		private Marker near(float mouse) {
			return markers().stream().min(Comparator.comparingDouble(marker -> Math.abs(x(marker.time) - mouse))).filter(marker -> Math.abs(x(marker.time) - mouse) < 5).orElse(null);
		}

		private boolean isPicked(Marker marker) {
			return !marker.keys.isEmpty() && marker.keys.stream().allMatch(screen.boneKeys()::has);
		}

		private List<Marker> markers() {
			Clip clip = screen.clip();
			if (clip == null || read == clip.changed()) return markers;
			read = clip.changed();
			TreeMap<Float, List<Clip.Key>> times = new TreeMap<>();
			for (Clip.Track track : clip.tracks()) {
				if (bone != null && !track.bone().equals(bone) || kind != null && track.kind() != kind) continue;
				for (float time : clip.times(track.bone(), track.kind())) {
					Float before = times.floorKey(time);
					List<Clip.Key> keys = times.computeIfAbsent(before != null && time - before < Clip.SAME_TIME ? before : time, at -> new ArrayList<>());
					if (clip.editable(track.bone(), track.kind())) keys.add(new Clip.Key(track, time));
				}
			}
			markers = new ArrayList<>();
			times.forEach((time, keys) -> {
				List<KeyIcon> icons = keys.stream().map(this::icon).distinct().toList();
				markers.add(new Marker(time, keys, icons.size() == 1 ? icons.getFirst() : KeyIcon.LINEAR));
			});
			return markers;
		}

		private KeyIcon icon(Clip.Key key) {
			Clip.Track track = key.track();
			return screen.clip().holds(track.bone(), track.kind(), key.time()) ? KeyIcon.STEP : KeyIcon.of(screen.clip().easing(track.bone(), track.kind(), key.time()));
		}

		@Override
		public void drawBackgroundAdditional(GUIContext context) {
			boolean picked = screen.bone().equals(bone) && (kind == null || kind == screen.kind());
			DrawerHelper.drawSolidRect(context.graphics, getPositionX(), getPositionY(), getSizeWidth(), getSizeHeight() - 1, picked ? EditorTheme.current().pickedLane : EditorTheme.current().lane);
			if (screen.clip() == null) return;
			playhead(context, this);
			context.graphics.flush();
			if (bone != null && kind == null && folders.contains(bone) && !open.contains(bone)) drawInside(context.graphics);
			for (Marker marker : markers()) {
				ResourceLocation sprite = marker.keys.isEmpty() ? LOCKED : isPicked(marker) ? marker.icon.picked : marker.icon.sprite;
				context.graphics.blitSprite(sprite, Math.round(x(marker.time)) - 3, (int) getPositionY() + 1, 7, 7);
			}
		}

		private void drawInside(GuiGraphics graphics) {
			RenderSystem.enableBlend();
			graphics.setColor(1, 1, 1, 0.4F);
			screen.clip().tracks().stream().filter(track -> MobPose.under(parents, track.bone(), bone)).flatMap(track -> screen.clip().times(track.bone(), track.kind()).stream()).distinct()
				.forEach(key -> graphics.blitSprite(KeyIcon.LINEAR.sprite, Math.round(x(key)) - 3, (int) getPositionY() + 1, 7, 7));
			graphics.setColor(1, 1, 1, 1);
		}
	}
}
