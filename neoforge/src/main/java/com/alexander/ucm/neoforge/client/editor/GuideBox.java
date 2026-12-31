package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.neoforge.client.EditorKeys;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.lowdragmc.lowdraglib2.gui.texture.DynamicTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.EntityType;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.ToIntFunction;
import java.util.stream.Stream;

class GuideBox extends UIElement {
	private static final int GAP = 6, WIDTH = 210;
	private static boolean folded;

	private final FittedScreen screen;
	private final Label where = new Label(), title = new Label(), text = new Label(), todo = new Label();
	private final UIElement body = new UIElement(), frame = new UIElement(), well = new UIElement();
	private final Button previous = new Button(), link = new Button(), spawn = new Button(), skip = new Button(), stop = new Button(), next = new Button(), finish = new Button();
	// folds toward the edge it's anchored to
	private boolean atBottom = true;
	private final Button fold = Themes.windowButton(DynamicTexture.of(() -> folded == atBottom ? Themes.UP : Themes.DOWN), () -> folded = !folded);
	private final Button goOn = new Button(), close = Themes.windowButton(Themes.REMOVE, this::dismiss);
	private boolean stopped;
	@Nullable
	private EditorTheme theme;
	@Nullable
	private Dialog asked;
	@Nullable
	private ScreenRectangle framed;
	@Nullable
	private ScreenRectangle placed;
	@Nullable
	private GuideStep last;
	private boolean scrolled;
	private boolean cramped;
	private float rootWidth, rootHeight;

	GuideBox(FittedScreen screen) {
		this.screen = screen;
		addClasses("panel_bg", "ucm_guide").style(s -> s.zIndex(50)).layout(l -> l.positionType(TaffyPosition.ABSOLUTE).width(WIDTH));
		where.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false).layout(l -> l.flex(1));
		fold.style(s -> s.tooltips(Component.translatable("ucm.tutorial.fold")));
		close.style(s -> s.tooltips(Component.translatable("ucm.tutorial.close")));
		goOn.setText("ucm.tutorial.go_on").setOnClick(e -> Guide.go(last.chapter()));
		for (Label label : List.of(title, text, todo)) label.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true)).layout(l -> l.widthPercent(100));
		well.addClass("__scroller_view_view-port__").layout(l -> l.widthPercent(100)).addChild(todo);
		link.setOnClick(e -> GuideDialogs.link(screen, last.link())).layout(l -> l.alignSelf(AlignItems.FLEX_START));
		spawn.setText("ucm.tutorial.spawn").setOnClick(e -> spawn());
		previous.setText("ucm.tutorial.previous").setOnClick(e -> Guide.back());
		skip.setText("ucm.tutorial.skip").setOnClick(e -> Guide.skip());
		fold.setId("tutorial_fold");
		previous.setId("tutorial_back");
		skip.setId("tutorial_skip");
		next.setId("tutorial_next");
		stop.setText("ucm.tutorial.stop").setOnClick(e -> {
			stopped = true;
			Guide.stop();
		});
		next.setOnClick(e -> Guide.skip());
		finish.setOnClick(e -> {
			Guide.skip();
			Guide.stop();
		});
		UIElement buttons = new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).justifyContent(AlignContent.FLEX_END)
			.gapAll(4))
			.addChildren(spawn, previous, skip, stop, next, finish);
		body.layout(l -> l.widthPercent(100).gapAll(5)).addChildren(title, text, link, well, buttons);
		UIElement top = new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(4))
			.addChildren(where, fold, close, goOn);
		addChildren(top, body);

		UIElement inner = new UIElement().setAllowHitTest(false).layout(l -> l.widthPercent(100).heightPercent(100));
		frame.setAllowHitTest(false).style(s -> s.zIndex(40)).layout(l -> l.positionType(TaffyPosition.ABSOLUTE).paddingAll(1)).addChild(inner);
	}

	void tick() {
		boolean offer = UCMClientConfig.TUTORIAL_BUTTON.get() && !Guide.SAVED.offered;
		if (offer && !screen.asking() && screen.showing().script()) GuideDialogs.offer(screen);
		Showing now = Guide.isRunning() ? screen.showing() : null;
		GuideStep step = now == null ? null : Guide.tick(now);
		if (step != null) stopped = false;
		else if (!stopped) {
			removeSelf();
			frame.removeSelf();
			last = null;
			return;
		}
		UIElement root = screen.getModularUI().ui.rootElement;
		if (getParent() == null) root.addChild(this);
		// or a click in the box closes the open dialog
		if (screen.asking() && screen.dialog != asked) {
			asked = screen.dialog;
			asked.addExternalElement(this);
		}
		fold.setDisplay(!stopped);
		goOn.setDisplay(stopped);
		close.setDisplay(stopped);
		if (stopped) {
			frame.removeSelf();
			where.setText("ucm.tutorial.line");
			body.setDisplay(false);
			return;
		}
		if (frame.getParent() == null) root.addChild(frame);
		if (step != last) scrolled = false;
		// the box size is stale right after a step change
		boolean fresh = step != last || root.getSizeWidth() > rootWidth || root.getSizeHeight() > rootHeight;
		if (fresh) cramped = false;
		last = step;
		rootWidth = root.getSizeWidth();
		rootHeight = root.getSizeHeight();
		boolean reading = now.asking().equals("link") || now.asking().equals("sounds");
		GuideStep.Back back = reading ? null : step.needs().back(now);
		boolean beside = step.needs().isOutside() && EditorWindow.hosts(screen);
		if (!reading || fresh || !body.isDisplayed()) say(step, back, beside ? ".window" : "");
		List<String> outline = reading || beside && back == null ? List.of() : back == null ? step.outline(now) : back.outline();
		UIElement about = target(screen.asking() ? screen.dialog : root, outline, getModularUI().getDragHandler().isDragging());
		if (back == null && !scrolled && about != null && about.getSizeHeight() > 0) {
			scrolled = true;
			for (String id : outline) root.selectId(id).filter(GuideBox::isShown).findFirst().ifPresent(GuideBox::reveal);
		}
		ScreenRectangle target = about == null ? null : visibleArea(about);
		frame(target);
		for (UIElement list : root.getChildren()) {
			boolean dropdown = list.hasClass("__selector_dialog__") || list.hasClass("__search-component_dialog__");
			// open lists and the block search go over the box
			if (dropdown && list.getStyle().zIndex() < 55) list.style(s -> s.zIndex(55));
		}
		boolean covers = place(root, target, outline);
		if (!fresh && covers) cramped = true;
		int z = now.asking().equals("sounds") && (root.getSizeWidth() - screen.dialog.overlay.getSizeWidth()) / 2 < getSizeWidth() + GAP ? 0 : 50;
		if (getStyle().zIndex() != z) style(s -> s.zIndex(z));
	}

	private void dismiss() {
		stopped = false;
		if (UCMClientConfig.TUTORIAL_BUTTON.get()) screen.say(Component.translatable("ucm.tutorial.offer.later"));
	}

	private void say(GuideStep step, @Nullable GuideStep.Back back, String suffix) {
		if (theme != EditorTheme.current()) {
			theme = EditorTheme.current();
			frame.style(s -> s.background(BlockView.sprite(32, 1, theme.selected)));
			frame.getChildren().getFirst().style(s -> s.background(BlockView.sprite(32, 1, theme.selected)));
		}
		boolean end = step.isEnd(), taken = back == null && step.needs().isOutside() && Guide.isTaken();
		Component name = Component.translatable("ucm.tutorial." + step.chapter());
		List<GuideStep> steps = GuideStep.chapter(step.chapter());
		MutableComponent progress = end ? name.copy() : Component.translatable("ucm.tutorial.step", name, steps.indexOf(step) + 1, steps.size() - 1);
		where.setText(progress.withColor(theme.faded));
		title.setText(Component.translatable(step.lang("title")).withStyle(ChatFormatting.BOLD));
		text.setText(step.lang("text" + suffix));
		if (!end) {
			MutableComponent task = taken ? taken() : Component.translatable(back == null ? step.lang("do" + suffix) : back.lang(),
				EditorKeys.name(EditorKeys.SAVE), EditorKeys.name(EditorKeys.PLAY));
			todo.setText(task.withColor(theme.selected & 0xFFFFFF));
		}
		text.setDisplay(back == null && !cramped);
		well.setDisplay(!end);
		if (step.link() != null) link.setText(step.link().lang());
		link.setDisplay(step.link() != null && back == null && !cramped);
		spawn.setDisplay(step.needs().isOutside() && step.needs().hasMob() && Guide.mob() != null && Minecraft.getInstance().player.hasPermissions(2));
		spawn.setActive(!taken);
		previous.setDisplay(step.previous() != null);
		boolean waiting = step.isRead() || Guide.isHeld() && !end;
		skip.setDisplay(!end && !waiting);
		stop.setDisplay(!end);
		GuideStep after = end ? step.next() : null;
		if (after != null) next.setText(Component.translatable("ucm.tutorial.next", Component.translatable("ucm.tutorial." + after.chapter())));
		if (waiting) next.setText(step.isRead() ? "ucm.tutorial.continue" : "ucm.tutorial.forward");
		next.setDisplay(after != null || waiting);
		finish.setText(after == null ? "ucm.tutorial.done" : "ucm.tutorial.finish");
		finish.setDisplay(end);
		body.setDisplay(!folded);
	}

	private static MutableComponent taken() {
		EntityType<?> mob = Guide.mob();
		return mob == null || mob == EntityType.ZOMBIE
			? Component.translatable("ucm.tutorial.peaceful")
			: Component.translatable("ucm.tutorial.peaceful.other", mob.getDescription());
	}

	private static void spawn() {
		EntityType<?> mob = Guide.mob();
		ClientPacketListener connection = Minecraft.getInstance().player.connection;
		// villagers panic next to the zombie of an older chapter
		if (mob != EntityType.ZOMBIE) connection.sendCommand("execute as @e[type=zombie,tag=ucm_tutorial] run kill @s");
		String cap = mob == EntityType.ZOMBIE
			? " {Tags:[\"ucm_tutorial\"],ArmorItems:[{},{},{},{id:\"minecraft:leather_helmet\",count:1,components:{\"minecraft:unbreakable\":{}}}]}"
			: "";
		// rotated ~ 0 or it spawns underground when looking down
		connection.sendCommand("execute rotated ~ 0 run summon " + EntityType.getKey(mob) + " ^ ^ ^3" + cap);
	}

	@Nullable
	private static UIElement target(UIElement root, List<String> ids, boolean dragging) {
		for (String id : ids) {
			if (dragging && id.startsWith("block_")) continue;
			UIElement found = root.selectId(id).filter(element -> element.isActive() && isShown(element)).findFirst().orElse(null);
			if (found != null) return found;
		}
		return null;
	}

	private static boolean isShown(UIElement element) {
		for (UIElement in = element; in != null; in = in.getParent()) {
			if (!in.isDisplayed()) return false;
		}
		return true;
	}

	private static void reveal(UIElement element) {
		ScreenRectangle visible = visibleArea(element);
		ScrollerView list = element.getFirstAncestorOfType(ScrollerView.class);
		if (list == null || visible != null && visible.height() >= (int) element.getSizeHeight()) return;
		// scrollToChild only works for direct children
		float range = list.viewContainer.getSizeHeight() - list.viewPort.getContentHeight();
		if (range > 0) list.verticalScroller.setValue(Math.clamp((element.getPositionY() - list.viewContainer.getPositionY() - 20) / range, 0, 1), true);
	}

	@Nullable
	private static ScreenRectangle visibleArea(UIElement element) {
		ScreenRectangle visible = area(element);
		for (UIElement in = element; in != null && visible != null; in = in.getParent()) {
			if (!in.isDisplayed()) return null;
			if (in != element && !in.getStyle().overflowVisible()) visible = visible.intersection(area(in));
		}
		return visible;
	}

	private static ScreenRectangle area(UIElement element) {
		return new ScreenRectangle((int) element.getPositionX(), (int) element.getPositionY(), (int) element.getSizeWidth(), (int) element.getSizeHeight());
	}

	private void frame(@Nullable ScreenRectangle target) {
		if (target != null && target.equals(framed)) return;
		framed = target;
		frame.setDisplay(target != null);
		if (target != null) frame.layout(l -> l.left(target.left() - 2).top(target.top() - 2).width(target.width() + 4).height(target.height() + 4));
	}

	private boolean place(UIElement root, @Nullable ScreenRectangle target, List<String> outline) {
		ScreenRectangle blocks = root.selectId("palette").map(GuideBox::visibleArea).filter(area -> area != null && area.width() > 0)
			.min(Comparator.comparingInt(ScreenRectangle::left)).orElse(null);
		// small windows have less than a full box beside the palette
		int width = blocks == null ? WIDTH : Math.clamp(blocks.left() - 2 * GAP, 150, WIDTH);
		if ((int) getSizeWidth() != width) layout(l -> l.width(width));
		int height = (int) getSizeHeight();
		int right = (int) root.getSizeWidth() - width - GAP, bottom = (int) root.getSizeHeight() - height - GAP;
		int low = Math.max(GAP, bottom);
		if (blocks != null) right = Math.max(GAP, blocks.left() - width - GAP);
		int edge = right;
		ScreenRectangle dialog = screen.asking() ? area(screen.dialog.overlay) : null;
		List<ScreenRectangle> avoid = keepClear(root, outline);
		ToIntFunction<ScreenRectangle> cost = spot -> covered(spot, target) * 100 + covered(spot, dialog)
			+ avoid.stream().mapToInt(area -> covered(spot, area)).sum();
		List<Integer> tops = new ArrayList<>(List.of(low, GAP));
		Stream.concat(Stream.of(target, dialog), avoid.stream()).filter(Objects::nonNull).forEach(area -> {
			tops.add(Math.clamp(area.top() - height - GAP, GAP, low));
			tops.add(Math.clamp(area.bottom() + GAP, GAP, low));
		});
		Comparator<ScreenRectangle> better = Comparator.<ScreenRectangle>comparingInt(spot -> covered(spot, target) > 0 ? 1 : 0).thenComparingInt(cost);
		ScreenRectangle best = tops.stream().map(top -> new ScreenRectangle(edge, top, width, height)).min(better).orElseThrow();
		if (covered(best, target) > 0) best = tops.stream().map(top -> new ScreenRectangle(GAP, top, width, height))
			.filter(spot -> covered(spot, target) == 0).min(better).orElse(best);
		boolean covers = covered(best, target) > 0;
		if (best.equals(placed)) return covers;
		placed = best;
		atBottom = best.top() == bottom;
		int left = best.left(), top = best.top();
		layout(l -> {
			l.rightAuto().left(left);
			if (atBottom) l.topAuto().bottom(GAP);
			else l.bottomAuto().top(top);
		});
		return covers;
	}

	private static List<ScreenRectangle> keepClear(UIElement root, List<String> outline) {
		Stream<ScreenRectangle> mob = root.selectId("stage").map(GuideBox::area)
			.map(area -> new ScreenRectangle(area.left() + area.width() * 3 / 8, area.top(), area.width() / 4, area.height()));
		Stream<ScreenRectangle> rest = Stream.concat(Stream.of("bone_row"), outline.stream()).flatMap(root::selectId)
			.map(GuideBox::visibleArea).filter(Objects::nonNull);
		return Stream.concat(mob, rest).toList();
	}

	private static int covered(ScreenRectangle spot, @Nullable ScreenRectangle by) {
		ScreenRectangle both = by == null ? null : spot.intersection(by);
		return both == null ? 0 : both.width() * both.height();
	}
}
