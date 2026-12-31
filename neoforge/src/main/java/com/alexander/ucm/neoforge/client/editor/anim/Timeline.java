package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.EditorKeys;
import com.alexander.ucm.neoforge.client.anim.MobPose;
import com.alexander.ucm.neoforge.client.anim.ModelAnimator;
import com.alexander.ucm.neoforge.client.editor.ButtonMenu;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.VanillaSpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Menu;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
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
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

final class Timeline extends UIElement {
	private static final ResourceLocation LOCKED = Constants.id("editor/keyframe_locked");
	static final VanillaSpriteTexture OPEN = VanillaSpriteTexture.of(Constants.id("editor/arrow_down")),
		CLOSED = VanillaSpriteTexture.of(Constants.id("editor/arrow_right"));
	private static final int NAMES = 64, WIDEST = 110;
	static final int ROW = 11;
	private static final int MANY = 20;
	private static final float SNAP = 0.025F;
	private static final int INSET = 5;

	private final AnimationScreen screen;
	private final ScrollerView rows = new ScrollerView();
	private final Label phaseNames = new Label();
	private final Phases phases = new Phases();
	@Nullable
	private UIElement firstLane;
	TimeView view = new TimeView();
	@Nullable
	private Clip viewed;
	private float followed;
	private final Button fit = new Button();
	private final CurveView curves;
	int names = NAMES;
	private List<String> bones = List.of();
	private Map<String, String> parents = Map.of();
	private Set<String> folders = Set.of();
	@Nullable
	private Clip sorted;
	private final Map<EntityType<?>, Set<String>> openedByMob = new HashMap<>();
	private Set<String> open = Set.of();
	private String shown = "";
	@Nullable
	private UIElement target;
	private final List<Lane> lanes = new ArrayList<>();
	private final RowLanes rowLanes;
	@Nullable
	private Box box;
	// what the dragged thing can stick to, and where it did
	private List<Float> targets = List.of();
	private float stuck = Float.NaN;
	@Nullable
	private Menu<?, ?> menu;

	Timeline(AnimationScreen screen) {
		this.screen = screen;
		fit.setText("ucm.animator.fit").setId("timeline_fit");
		fit.style(s -> s.tooltips(Component.translatable("ucm.animator.fit.tooltip")));
		curves = new CurveView(screen, this);
		fit.setOnClick(e -> {
			view.fit();
			curves.fit();
		});
		UIElement curved = new Toggle().setText("ucm.animator.curves").setOn(UCMClientConfig.CURVE_VIEW.get(), false).setOnToggleChanged(on -> {
			UCMClientConfig.CURVE_VIEW.set(on);
			UCMClientConfig.CURVE_VIEW.save();
			showCurves(on);
		}).layout(l -> l.width(60)).style(s -> s.tooltips(Component.translatable("ucm.animator.curves.tooltip")));
		curved.setId("curves");
		screen.playback.row.addChildren(curved, fit);
		addEventListener(UIEvents.MOUSE_WHEEL, this::wheeled, true);
		rowLanes = new RowLanes(screen, this);
		rows.layout(l -> l.flex(1).widthPercent(100));
		rows.viewPort.style(s -> s.backgroundTexture(IGuiTexture.EMPTY));
		rows.viewPort.layout(l -> l.paddingAll(0));
		curves.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0).widthPercent(100).heightPercent(100));
		showCurves(UCMClientConfig.CURVE_VIEW.get());
		UIElement under = new UIElement().layout(l -> l.flex(1).widthPercent(100)).addChildren(rows, curves);
		addChildren(new Ruler(), phases, under);
	}

	// the lanes stay laid out under the curves, the time axis is measured on them
	private void showCurves(boolean on) {
		rows.setVisible(!on);
		curves.setDisplay(on);
	}

	void rebuild() {
		float scrolled = rows.verticalScroller.getNormalizedValue() * Math.max(0, rows.getContainerHeight() - rows.viewPort.getContentHeight());
		rows.clearAllScrollViewChildren();
		if (menu != null) menu.close();
		firstLane = null;
		target = null;
		lanes.clear();
		rowLanes.clear();
		if (screen.clip() == null) return;
		sort();
		widen();
		screen.along.build(rows, this);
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
		// the scroller stores a percentage, restore pixels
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
		Predicate<String> still = bone -> keyed.stream().noneMatch(key -> key.equals(bone) || MobPose.under(parents, key, bone));
		List<String> order = screen.mob() == null ? all : all.stream().sorted(Comparator.comparing(still::test)).toList();
		bones = new ArrayList<>();
		nest(null, order);
	}

	private void widen() {
		int widest = Math.max(rowLanes.widest(), screen.along.widest());
		if (screen.mob() != null && !folders.isEmpty()) {
			Minecraft mc = Minecraft.getInstance();
			widest = Math.max(widest, bones.stream().mapToInt(bone -> indent(bone) + mc.font.width(text(Preview.name(bone).copy())) + 3)
				.max().orElse(0));
		}
		names = Mth.clamp(widest, NAMES, Math.max(NAMES, Math.min(WIDEST, screen.width / 4)));
		phaseNames.layout(l -> l.width(names));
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
		open = openedByMob.computeIfAbsent(screen.mob(), mob -> new HashSet<>(bones.size() <= MANY ? folders : roots.size() == 1 ? roots : List.of()));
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
		phases.setDisplay(!screen.bands().isEmpty());
		phaseNames.style(s -> s.tooltips(Component.translatable("ucm.animator.phases.words"), Component.translatable("ucm.animator.phases.mob")));
		if (screen.along.outdated() || rowLanes.outdated()) rebuild();
		rowLanes.refresh();
		curves.stale();
	}

	@Nullable
	UIElement firstLane() {
		return firstLane;
	}

	private UIElement row(@Nullable String bone, @Nullable Kind kind) {
		Component name = bone != null && kind == null ? Preview.name(bone)
			: Component.translatable(bone == null ? "ucm.animator.all" : "ucm.animator." + kind.key());
		Label label = new Label();
		label.setText(kind == null && screen.bone().equals(bone)
			? name.copy().withStyle(s -> s.withColor(EditorTheme.current().selected & 0xFFFFFF)) : name);
		int indent = bone == null ? 2 : indent(bone);
		label.layout(l -> l.width(names).paddingLeft(kind == null ? indent : Math.min(indent + 8, 30)));
		if (bone != null && kind == null && folders.contains(bone)) label.addChild(arrow(bone, indent - 8));
		label.textStyle(s -> s.textWrap(TextWrap.HIDE));
		if (bone != null && screen.mob() != null) label.style(s -> s.tooltips(Component.literal(bone)));
		if (bone == null) label.style(s -> s.tooltips(pickingHelp()));
		label.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			screen.boneKeys.row(kind == null ? bone : null);
			if (bone != null) screen.select(bone);
			if (kind != null) screen.kind(kind);
		});
		Lane lane = new Lane(bone, kind);
		lanes.add(lane);
		if (firstLane == null) firstLane = lane;
		UIElement row = line(label, lane);
		rows.addScrollViewChild(row);
		return row;
	}

	static Component[] pickingHelp() {
		Object[] keys = {EditorKeys.name(EditorKeys.SELECT_ALL), EditorKeys.name(EditorKeys.COPY), EditorKeys.name(EditorKeys.PASTE)};
		return Stream.of("click", "box", "stretch", "copy", "menu").map(line -> Component.translatable("ucm.animator.keys.help." + line, keys))
			.toArray(Component[]::new);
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
		return new UIElement().layout(l -> l.widthPercent(100).height(ROW).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER))
			.addChildren(label, lane);
	}

	float x(float time) {
		measure();
		return view.x(time);
	}

	private void measure() {
		if (firstLane == null || firstLane.getContentWidth() <= INSET * 2) return;
		if (screen.clip() != viewed) {
			// another animation of the same length keeps the zoom
			if (screen.length() != view.length()) view.fit();
			viewed = screen.clip();
		}
		view.span(firstLane.getContentX() + INSET, firstLane.getContentWidth() - INSET * 2, screen.length());
	}

	float at(float x) {
		measure();
		return view.at(x);
	}

	private void wheeled(UIEvent event) {
		Vector2f mouse = getLocalMouse(event.x, event.y);
		boolean sideways = event.isShiftDown() && view.zoomed();
		// the wheel over the rows still scrolls them
		boolean zooms = event.isCtrlDown() || event.isAltDown() && curves.isDisplayed();
		if (!zooms && !sideways && mouse.y >= rows.getPositionY()) return;
		boolean values = event.isAltDown() && curves.isDisplayed() && mouse.y >= rows.getPositionY();
		event.stopPropagation();
		if (firstLane == null || isDragging()) return;
		float notches = event.deltaY != 0 ? event.deltaY : event.deltaX;
		measure();
		if (values) curves.zoom(event.y, notches);
		else if (event.isCtrlDown()) view.zoom(mouse.x, notches);
		else view.scroll(-notches * 40 / view.scale());
	}

	float time(float x, boolean fine) {
		return snap(Mth.clamp(at(x), 0, screen.length()), fine ? 0.001F : SNAP);
	}

	static Component text(MutableComponent text) {
		return text.withStyle(s -> s.withFont(EditorTheme.current().font));
	}

	void targets(float playhead, float grabbed, List<Clip.Key> moving, @Nullable Rows.Spot row, float key) {
		Set<Clip.Key> skipped = new HashSet<>(moving);
		Set<Clip.Track> tracks = moving.stream().map(Clip.Key::track).collect(Collectors.toSet());
		targets = new ArrayList<>(List.of(0F, screen.length()));
		// a key on the playhead couldn't move one step off it
		if (Math.abs(playhead - grabbed) >= Clip.SAME_TIME) targets.add(playhead);
		List<Float> taken = new ArrayList<>();
		for (Clip.Key other : screen.clip().keys()) {
			if (!skipped.contains(other)) (tracks.contains(other.track()) ? taken : targets).add(other.time());
		}
		boolean apart = row != null && (row.kind() == Rows.Kind.EVENTS || row.kind() == Rows.Kind.CAMERA);
		for (Rows.Row other : screen.rows.all()) {
			if (other.spot().equals(row)) {
				if (!Float.isNaN(key)) other.keys().stream().filter(at -> at != key).forEach(taken::add);
				continue;
			}
			if (apart && other.spot().kind() == row.kind()) {
				taken.add(other.from());
				continue;
			}
			targets.add(other.from());
			targets.add(other.to());
			targets.addAll(other.keys());
		}
		targets.removeIf(time -> !Float.isNaN(Clip.stick(time, Clip.SAME_TIME, taken)));
		stuck = Float.NaN;
	}

	// where the dragged time lands, width is for a row that can stick with either end
	float stick(float time, float width, boolean free) {
		float within = 4 / view.scale();
		float from = free ? Float.NaN : Clip.stick(time, within, targets);
		float to = free || width <= 0 ? Float.NaN : Clip.stick(time + width, within, targets);
		boolean end = !Float.isNaN(to) && (Float.isNaN(from) || Math.abs(to - width - time) < Math.abs(from - time));
		stuck = end ? to : from;
		return end ? to - width : from;
	}

	// drops the line if a neighbor or an end stopped it short, rows round to 1 ms
	void landed(float from, float to) {
		if (Math.abs(from - stuck) > 0.0006F && Math.abs(to - stuck) > 0.0006F) stuck = Float.NaN;
	}

	static float snap(float time, float step) {
		return Math.round(time / step) * step;
	}

	void playhead(GUIContext context, UIElement in) {
		if (!view.shows(screen.time())) return;
		DrawerHelper.drawSolidRect(context.graphics, Math.round(x(screen.time())), in.getPositionY(), 1, in.getSizeHeight(), EditorTheme.current().playhead);
	}

	void scrub(UIElement element, UIEvent event) {
		screen.scrub(time(element.getLocalMouse(event.x, event.y).x, event.isShiftDown()));
	}

	void open(KeyMenu items, UIEvent event) {
		if (items.isEmpty()) return;
		Vector2f at = getModularUI().ui.rootElement.worldToLocalLayoutOffset(new Vector2f(event.x, event.y));
		open(items, at.x, at.y);
	}

	private void open(KeyMenu items, float left, float top) {
		ButtonMenu built = items.build(ButtonMenu.pressed(getModularUI()));
		built.setOnClose(() -> menu = null).layout(l -> l.left(left).top(top));
		if (built.show(getModularUI().ui.rootElement)) menu = built;
	}

	void openAt(UIElement button, KeyMenu items) {
		open(items, 0, 0);
		if (menu != null) menu.addEventListener(UIEvents.LAYOUT_CHANGED, e -> place(e.currentElement, button));
	}

	private void place(UIElement opened, UIElement button) {
		UIElement root = getModularUI().ui.rootElement;
		Vector2f corner = root.worldToLocalLayoutOffset(button.localToWorld(new Vector2f(button.getPositionX(), button.getPositionY())));
		float wide = opened.getSizeWidth(), high = opened.getSizeHeight(), under = corner.y + button.getSizeHeight();
		boolean below = under + high <= root.getSizeHeight();
		boolean beside = !below && corner.y < high;
		float left = Math.min(beside ? corner.x + button.getSizeWidth() : corner.x, root.getSizeWidth() - wide);
		opened.layout(l -> l.left(left).top(below ? under : beside ? root.getSizeHeight() - high : corner.y - high));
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
				if (e.button != 0 || firstLane == null || getLocalMouse(e.x, e.y).x < firstLane.getPositionX()) return;
				scrub(this, e);
				startDrag(this, null);
			});
			addEventListener(UIEvents.DRAG_SOURCE_UPDATE, e -> scrub(this, e));
		}

		@Override
		public void drawBackgroundAdditional(GUIContext context) {
			if (firstLane == null) return;
			GuiGraphics graphics = context.graphics;
			Font font = context.mc.font;
			measure();
			float step = view.step(30);
			for (int i = Mth.ceil(view.start() / step - 0.001F); i * step <= screen.length() + 0.001F && view.shows(i * step); i++) {
				int x = Math.round(x(i * step));
				Component text = text(Component.literal(Clip.text(i * step)));
				graphics.drawString(font, text, Math.min(x - font.width(text) / 2, (int) (getPositionX() + getSizeWidth()) - font.width(text)),
					(int) getPositionY() + 1, EditorTheme.current().text, false);
			}
			graphics.drawString(font, text(Component.translatable("ucm.animator.clock", Clip.text(screen.time()))),
				(int) getPositionX() + 2, (int) getPositionY() + 1, EditorTheme.current().selected, false);
			playhead(context, this);
		}
	}

	private final class Phases extends UIElement {
		Phases() {
			layout(l -> l.widthPercent(100).height(10));
			addChild(phaseNames.setText("ucm.animator.phases").layout(l -> l.width(NAMES).paddingLeft(2)));
			addEventListener(UIEvents.MOUSE_DOWN, e -> {
				if (e.button != 0 || firstLane == null || getLocalMouse(e.x, e.y).x < firstLane.getPositionX()) return;
				float at = time(getLocalMouse(e.x, e.y).x, true);
				screen.bands().stream().filter(band -> band.at(at)).findFirst().ifPresent(screen::show);
			});
		}

		@Override
		public void drawBackgroundAdditional(GUIContext context) {
			if (firstLane == null) return;
			Font font = context.mc.font;
			for (Band band : screen.bands()) {
				if (band.from() >= screen.length()) break;
				int from = Math.round(x(Math.max(band.from(), view.start()))),
					to = Math.round(x(Math.min(band.to(), Math.min(view.end(), screen.length()))));
				if (to - from < 2) continue;
				DrawerHelper.drawSolidRect(context.graphics, from, getPositionY(), to - from - 1, getSizeHeight() - 1, EditorTheme.current().phase);
				Component name = text(Component.literal(band.name())),
					full = band.full() == Float.POSITIVE_INFINITY ? name
						: text(Component.translatable("ucm.animator.phase", band.name(), Math.round((band.to() - band.from()) * 20)));
				if (font.width(full) < to - from - 4) name = full;
				if (font.width(name) < to - from - 4) context.graphics.drawString(font, name, from + 2, (int) getPositionY() + 1, 0xFFFFFFFF, false);
			}
			playhead(context, this);
		}
	}

	private final class Box {
		private final Set<Clip.Key> before;
		private final float x, y;
		private float toX, toY;
		private boolean moved;

		private Box(Set<Clip.Key> before, Vector2f mouse) {
			this.before = before;
			x = toX = mouse.x;
			y = toY = mouse.y - rows.viewContainer.getPositionY();
		}

		private void drag(Vector2f mouse) {
			moved = true;
			// no picking keys scrolled out of view
			toX = Mth.clamp(mouse.x, firstLane.getPositionX(), firstLane.getPositionX() + firstLane.getSizeWidth());
			toY = mouse.y - rows.viewContainer.getPositionY();
			Set<Clip.Key> inside = new HashSet<>(before);
			for (Lane lane : lanes) {
				float top = lane.getPositionY() - rows.viewContainer.getPositionY();
				if (top > Math.max(y, toY) || top + ROW < Math.min(y, toY)) continue;
				for (Lane.Marker marker : lane.markers()) {
					if (x(marker.time) > Math.min(x, toX) - 3 && x(marker.time) < Math.max(x, toX) + 3) inside.addAll(marker.keys);
				}
			}
			screen.boneKeys.set(inside);
		}

		private void draw(GUIContext context) {
			float above = rows.viewContainer.getPositionY(), port = rows.viewPort.getPositionY();
			float left = Math.max(Math.min(x, toX), firstLane.getPositionX()),
				right = Math.min(Math.max(x, toX), firstLane.getPositionX() + firstLane.getSizeWidth());
			float top = Math.max(Math.min(y, toY) + above, port), bottom = Math.min(Math.max(y, toY) + above, port + rows.viewPort.getSizeHeight());
			if (right - left < 1 || bottom - top < 1) return;
			int color = EditorTheme.current().selected;
			DrawerHelper.drawSolidRect(context.graphics, left, top, right - left, bottom - top, color & 0xFFFFFF | 0x30000000);
			frame(context, left, top, right - left, bottom - top, color);
		}
	}

	static void frame(GUIContext context, float left, float top, float width, float height, int color) {
		DrawerHelper.drawSolidRect(context.graphics, left, top, width, 1, color);
		DrawerHelper.drawSolidRect(context.graphics, left, top + height - 1, width, 1, color);
		DrawerHelper.drawSolidRect(context.graphics, left, top, 1, height, color);
		DrawerHelper.drawSolidRect(context.graphics, left + width - 1, top, 1, height, color);
	}

	@Override
	public void drawBackgroundAdditional(GUIContext context) {
		if (firstLane == null) return;
		measure();
		float time = screen.time();
		// a box keeps its corner in pixels, the view has to hold still
		if (box == null && time != followed) {
			// pages while playing and leaves a view you scrolled away alone
			if (!screen.isPlaying()) view.reveal(time);
			else if (time < followed || followed <= view.end() && time > view.end()) view.scroll(time - view.start());
			followed = time;
		}
		fit.setActive(view.zoomed() || curves.isDisplayed() && curves.zoomed());
		playhead(context, rows);
	}

	@Override
	protected void drawChildren(GUIContext context) {
		super.drawChildren(context);
		if (box != null) box.draw(context);
		if (!isDragging()) stuck = Float.NaN;
		if (!Float.isNaN(stuck) && view.shows(stuck)) {
			DrawerHelper.drawSolidRect(context.graphics, Math.round(x(stuck)), rows.getPositionY(), 1, rows.getSizeHeight(), EditorTheme.current().selected);
		}
	}

	private final class Lane extends UIElement {
		@Nullable
		private final String bone;
		@Nullable
		private final Kind kind;
		private List<Marker> markers = List.of();
		private int readChange;
		@Nullable
		private Marker clicked;
		@Nullable
		private Marker unpick;

		private record Marker(float time, List<Clip.Key> keys, KeyIcon icon) {
		}

		Lane(@Nullable String bone, @Nullable Kind kind) {
			this.bone = bone;
			this.kind = kind;
			setOverflowVisible(false);
			addEventListener(UIEvents.MOUSE_DOWN, this::pressed);
			addEventListener(UIEvents.DRAG_SOURCE_UPDATE, this::dragged);
			addEventListener(UIEvents.DRAG_END, this::dropped);
		}

		private void pressed(UIEvent event) {
			if (event.button == 1 && !isDragging()) rightClicked(event);
			if (event.button != 0) return;
			Vector2f mouse = getLocalMouse(event.x, event.y);
			Marker near = near(mouse.x);
			BoneKeys keys = screen.boneKeys;
			float playhead = screen.time();
			clicked = null;
			unpick = null;
			if (near == null) {
				box = new Box(event.isShiftDown() || event.isCtrlDown() ? Set.copyOf(keys.picked()) : Set.of(), mouse);
				startDrag(box, null);
				return;
			}
			if (event.isCtrlDown() && isPicked(near)) {
				unpick = near;
				grab(keys.picked(), near.time, playhead);
				return;
			}
			if (event.isShiftDown() || event.isCtrlDown()) {
				if (keys.toggle(near.keys)) grab(keys.picked(), near.time, playhead);
				return;
			}
			screen.scrub(near.time);
			if (keys.several() && isPicked(near)) clicked = near;
			grab(clicked == null ? keys.together(near.keys) : keys.picked(), near.time, playhead);
			if (clicked == null) pick(near);
		}

		private void grab(List<Clip.Key> keys, float time, float playhead) {
			targets(playhead, time, keys, null, Float.NaN);
			startDrag(screen.boneKeys.new Drag(keys, time), null);
		}

		private void rightClicked(UIEvent event) {
			BoneKeys keys = screen.boneKeys;
			Marker near = near(getLocalMouse(event.x, event.y).x);
			if (near == null) {
				scrub(this, event);
				near = near(x(screen.time()));
			}
			boolean along = !keys.several() && !screen.bone().equals(bone), picked = near != null && !along && isPicked(near);
			if (near != null) screen.scrub(near.time);
			if (!picked) pick(near);
			List<Clip.Key> row = markers().stream().flatMap(marker -> keys.together(marker.keys).stream()).distinct().toList();
			KeyMenu items = new KeyMenu(screen);
			open(near == null ? items.spot(bone, kind, row) : items.key(bone, row), event);
		}

		private void pick(@Nullable Marker marker) {
			screen.boneKeys.row(kind == null ? bone : null);
			if (kind != null) screen.kind(kind);
			if (bone != null) screen.select(bone);
			else if (marker != null) screen.boneKeys.set(marker.keys);
		}

		private void dragged(UIEvent event) {
			Vector2f mouse = getLocalMouse(event.x, event.y);
			switch (event.dragHandler.getDraggingObject()) {
				case Box drawn -> {
					if (drawn.moved || Math.abs(event.x - event.dragStartX) >= 3 || Math.abs(event.y - event.dragStartY) >= 3) drawn.drag(mouse);
				}
				case BoneKeys.Drag drag -> {
					if (!drag.moved() && Math.abs(event.x - event.dragStartX) < 3) return;
					clicked = null;
					unpick = null;
					float to = stick(at(mouse.x), 0, event.isShiftDown() || event.isCtrlDown());
					if (Float.isNaN(to)) to = time(mouse.x, event.isShiftDown());
					if (event.isCtrlDown()) drag.stretch(to);
					else drag.move(to);
					landed(drag.at(), drag.at());
				}
				default -> {
				}
			}
		}

		private void dropped(UIEvent event) {
			if (box != null && box.before.isEmpty() && !box.moved) {
				screen.scrub(time(box.x, false));
				pick(null);
			}
			box = null;
			if (clicked != null) pick(clicked);
			if (unpick != null) screen.boneKeys.toggle(unpick.keys);
			clicked = null;
			unpick = null;
		}

		@Nullable
		private Marker near(float mouse) {
			return markers().stream().min(Comparator.comparingDouble(marker -> Math.abs(x(marker.time) - mouse)))
				.filter(marker -> Math.abs(x(marker.time) - mouse) < 5).orElse(null);
		}

		private boolean isPicked(Marker marker) {
			return !marker.keys.isEmpty() && marker.keys.stream().allMatch(screen.boneKeys::has);
		}

		private List<Marker> markers() {
			Clip clip = screen.clip();
			if (clip == null || readChange == clip.changed()) return markers;
			readChange = clip.changed();
			TreeMap<Float, List<Clip.Key>> times = new TreeMap<>();
			for (Clip.Track track : clip.tracks()) {
				if (bone != null && !track.bone().equals(bone) || kind != null && track.kind() != kind) continue;
				for (float time : clip.times(track.bone(), track.kind())) {
					Float before = times.floorKey(time);
					List<Clip.Key> keys = times.computeIfAbsent(before != null && time - before < Clip.SAME_TIME ? before : time,
						at -> new ArrayList<>());
					keys.add(new Clip.Key(track, time));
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
			return screen.clip().holds(track.bone(), track.kind(), key.time()) ? KeyIcon.STEP
				: KeyIcon.of(screen.clip().easing(track.bone(), track.kind(), key.time()));
		}

		@Override
		public void drawBackgroundAdditional(GUIContext context) {
			boolean picked = screen.bone().equals(bone) && (kind == null || kind == screen.kind());
			DrawerHelper.drawSolidRect(context.graphics, getPositionX(), getPositionY(), getSizeWidth(), getSizeHeight() - 1,
				picked ? EditorTheme.current().pickedLane : EditorTheme.current().lane);
			if (screen.clip() == null) return;
			playhead(context, this);
			// flush or the rects draw on top of the sprites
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
			screen.clip().tracks().stream().filter(track -> MobPose.under(parents, track.bone(), bone))
				.flatMap(track -> screen.clip().times(track.bone(), track.kind()).stream()).distinct()
				.forEach(key -> graphics.blitSprite(KeyIcon.LINEAR.sprite, Math.round(x(key)) - 3, (int) getPositionY() + 1, 7, 7));
			graphics.setColor(1, 1, 1, 1);
		}
	}
}
