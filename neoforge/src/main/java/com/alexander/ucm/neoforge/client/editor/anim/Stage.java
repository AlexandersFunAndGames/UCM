package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.neoforge.client.EditorKeys;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.editor.BackdropKind;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.lowdragmc.lowdraglib2.gui.texture.DynamicTexture;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Menu;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEventListener;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import com.mojang.blaze3d.platform.Lighting;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Tuple;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.joml.Vector2f;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

final class Stage extends UIElement {
	private static boolean throughEyes;

	private final AnimationScreen screen;
	final ThirdPersonView thirdPerson;
	private final FirstPersonView firstPerson;
	final HeldItem item;
	private final WornArmor armor;
	private final MiniView mini;
	private final UIElement tools = new UIElement(), corner = new UIElement(), column = new UIElement();
	private final AxisGizmo axes;
	private final Button view, space, trail, blade, backdrop;
	private final TargetPanel target;
	private final Label problem = new Label(), status;
	@Nullable
	private StageWindow window;
	private UIElement home;
	private boolean moving, row;
	private float toolsWide;

	Stage(AnimationScreen screen, PreviewPlayer player, Label status) {
		this.screen = screen;
		this.status = status;
		thirdPerson = new ThirdPersonView(screen, player);
		firstPerson = new FirstPersonView(screen, player, thirdPerson.dummy);
		item = new HeldItem(screen);
		armor = new WornArmor(screen);
		mini = new MiniView(screen, this::refresh);
		space = thirdPerson.spaceButton();
		trail = thirdPerson.trailButton();
		target = new TargetPanel(screen, thirdPerson);
		view = iconButton(icon(() -> "view_" + (inset() ? "mini" : viewName()), () -> false), e -> viewMenu());
		view.setId("view_mode");
		view.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> {
			if (thirdPerson.views.menuOpen()) e.hoverTooltips = HoverTooltips.empty();
		});
		blade = iconButton(icon(() -> "blade", () -> thirdPerson.aim.isOn()), e -> {
			thirdPerson.aim.flip();
			thirdPerson.aim.refresh((Button) e.currentElement);
		});
		backdrop = iconButton(icon(() -> "backdrop", () -> UCMClientConfig.EDITOR_BACKDROP.get() != BackdropKind.NONE), e -> {
			UCMClientConfig.EDITOR_BACKDROP.set(nextBackdrop());
			UCMClientConfig.EDITOR_BACKDROP.save();
			Popup.close();
			backdropState((Button) e.currentElement);
		});
		backdrop.setId("backdrop");
		backdropState(backdrop);
		axes = new AxisGizmo(thirdPerson.views);
		thirdPerson.layout(l -> l.heightPercent(100).flex(1));
		firstPerson.layout(l -> l.heightPercent(100).flex(1));
		tools.setAllowHitTest(false).layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(3).top(3)
			.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignItems(AlignItems.CENTER).gapAll(4))
			.style(s -> s.zIndex(1))
			.addChildren(item, armor, target);
		column.setAllowHitTest(false).layout(l -> l.flexDirection(FlexDirection.COLUMN).gapAll(1));
		column.addChildren(view, space, trail, blade, backdrop);
		corner.setAllowHitTest(false).style(s -> s.zIndex(1))
			.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).top(3).right(3).flexDirection(FlexDirection.COLUMN)
				.alignItems(AlignItems.CENTER).gapAll(2));
		corner.addChildren(axes, column);
		status.textStyle(s -> s.textWrap(TextWrap.HIDE)).setOverflowVisible(false);
		status.setAllowHitTest(false).style(s -> s.zIndex(1)).layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(3).bottom(1).widthPercent(95));
		problem.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true))
			.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(3).topPercent(45).widthPercent(95));
		// removing a scene drops its renderer, keep both and hide one
		layout(l -> l.flex(1).widthPercent(100).flexDirection(FlexDirection.ROW))
			.addChildren(mini.back, thirdPerson, firstPerson, mini, problem, status, screen.combo.name, tools, corner);
	}

	private static BackdropKind nextBackdrop() {
		BackdropKind[] kinds = BackdropKind.values();
		return kinds[(UCMClientConfig.EDITOR_BACKDROP.get().ordinal() + 1) % kinds.length];
	}

	private static void backdropState(Button button) {
		BackdropKind kind = UCMClientConfig.EDITOR_BACKDROP.get();
		Themes.mark(button, kind != BackdropKind.NONE);
		button.style(s -> s.tooltips(Component.translatable("ucm.animator.backdrop", kind.getTranslatedName()),
			Component.translatable("ucm.animator.backdrop.tooltip", nextBackdrop().getTranslatedName())));
	}

	static IGuiTexture icon(Supplier<String> name, BooleanSupplier on) {
		// marked buttons are dark enough for white in the light theme too
		return DynamicTexture.of(() -> Themes.shade(name.get(), EditorTheme.current() == EditorTheme.LIGHT && !on.getAsBoolean()));
	}

	static Button iconButton(IGuiTexture icon, UIEventListener click) {
		Button button = new Button();
		button.noText().addPreIcon(icon).setOnClick(click).layout(l -> l.width(14).height(14));
		return button;
	}

	private String viewName() {
		return screen.inFirstPerson() ? "first" : "third";
	}

	private boolean inset() {
		return screen.mob() == null && UCMClientConfig.EDITOR_MINI_VIEW.get()
			&& !(UCMClientConfig.EDITOR_MINI_VIEW_THIRD.get() && screen.inFirstPerson());
	}

	private void viewMenu() {
		boolean eyes = screen.inFirstPerson(), small = UCMClientConfig.EDITOR_MINI_VIEW.get();
		IGuiTexture thirdOnly = UCMClientConfig.EDITOR_MINI_VIEW_THIRD.get() ? Themes.CHECK : IGuiTexture.EMPTY;
		Component third = Component.translatable("ucm.animator.view.third"), first = Component.translatable("ucm.animator.view.first");
		Component mini = Component.translatable("ucm.animator.view.mini");
		// a disabled leaf looks like any other
		Component miniThird = Component.translatable("ucm.animator.view.mini_third").withStyle(small ? ChatFormatting.RESET : ChatFormatting.GRAY);
		Map<Component, String> names = Map.of(third, "third", first, "first", mini, "mini", miniThird, "mini_third");
		TreeBuilder.Menu items = TreeBuilder.Menu.start()
			.leaf(eyes ? IGuiTexture.EMPTY : Themes.CHECK, third, () -> look(false))
			.leaf(eyes ? Themes.CHECK : IGuiTexture.EMPTY, first, () -> look(true))
			.crossLine()
			.leaf(small ? Themes.CHECK : IGuiTexture.EMPTY, mini, this::flipMini);
		if (small) items.leaf(thirdOnly, miniThird, () -> flip(UCMClientConfig.EDITOR_MINI_VIEW_THIRD));
		else items.disabledLeaf(thirdOnly, miniThird);
		int wide = names.keySet().stream().mapToInt(Minecraft.getInstance().font::width).max().orElseThrow() + 30;
		Vector2f left = new Vector2f(view.getPositionX() + view.getSizeWidth() - wide, view.getPositionY() + view.getSizeHeight());
		Menu<Tuple<IGuiTexture, Component>, Runnable> menu = thirdPerson.views.open(items, view.localToWorld(left));
		menu.layout(l -> l.width(wide));
		menu.getNodeUIs().forEach((node, item) -> {
			String picked = names.get(node.getKey().getB());
			if (picked == null) return;
			item.setId("view_" + picked);
			item.style(s -> s.tooltips(Component.translatable("ucm.animator.view." + picked + ".tooltip",
				EditorKeys.name(EditorKeys.MINI_VIEW), EditorKeys.name(EditorKeys.VIEW))));
		});
	}

	@Override
	public void screenTick() {
		super.screenTick();
		float room = getContentWidth();
		float high = AxisGizmo.SIZE + 3;
		for (UIElement child : column.getChildren()) {
			if (child.isDisplayed()) high += 15;
		}
		float below = getContentHeight() - 3;
		// the mini view starts in the bottom right, stay above it
		if (mini.isDisplayed() && mini.getPositionX() + mini.getSizeWidth() > getContentX() + room - AxisGizmo.SIZE - 1)
			below = Math.min(below, mini.getPositionY() - getContentY() - 1);
		boolean sideways = axes.isDisplayed() && high > below;
		if (sideways != row) {
			row = sideways;
			corner.layout(l -> l.flexDirection(row ? FlexDirection.ROW_REVERSE : FlexDirection.COLUMN));
			column.layout(l -> l.flexDirection(row ? FlexDirection.ROW : FlexDirection.COLUMN));
		}
		float wide = room - corner.getSizeWidth() - 10;
		if (wide != toolsWide) {
			toolsWide = wide;
			// only a set width makes it wrap
			tools.layout(l -> l.width(toolsWide));
		}
	}

	void flipWindow() {
		if (window != null) {
			window.close();
			return;
		}
		StageWindow next = new StageWindow();
		if (next.create(0.5F)) goInto(next);
	}

	void goInto(StageWindow next) {
		window = next;
		home = getParent();
		next.attach(screen, this);
		next.root.clearAllChildren();
		moveTo(next.root);
		status.layout(l -> l.positionType(TaffyPosition.RELATIVE));
		home.addChildAt(status, 0);
		screen.arrange();
	}

	void comeBack() {
		window = null;
		status.layout(l -> l.positionType(TaffyPosition.ABSOLUTE));
		addChildAt(status, tools.getSiblingIndex());
		moveTo(home);
		screen.arrange();
	}

	// removing a scene leaks buffers in ldlib, so skip onRemoved
	private void moveTo(UIElement parent) {
		Popup.close();
		if (getModularUI() != null) getModularUI().clearFocus();
		moving = true;
		parent.addChildAt(this, 0);
		moving = false;
	}

	@Override
	protected void onRemoved() {
		if (!moving) super.onRemoved();
	}

	boolean isAway() {
		return window != null;
	}

	void closeWindow() {
		if (window != null) window.close();
	}

	@Nullable
	StageWindow leaveWindow() {
		StageWindow left = window;
		window = null;
		return left;
	}

	boolean throughEyes() {
		return throughEyes;
	}

	void flipMini() {
		flip(UCMClientConfig.EDITOR_MINI_VIEW);
	}

	private void flip(ModConfigSpec.BooleanValue option) {
		option.set(!option.get());
		option.save();
		Popup.close();
		refresh();
	}

	void look(boolean eyes) {
		Popup.close();
		throughEyes = eyes;
		screen.openClip();
		refresh();
	}

	void refresh() {
		boolean eyes = screen.inFirstPerson(), player = screen.mob() == null;
		boolean inset = inset();
		view.setDisplay(player);
		String shown = "ucm.animator.view." + viewName();
		view.style(s -> s.tooltips(Component.translatable("ucm.animator.view.mode", Component.translatable(shown)),
			Component.translatable(shown + ".tooltip")));
		thirdPerson.setDisplay(inset || !eyes);
		firstPerson.setDisplay(inset || eyes);
		mini.hold(!inset ? null : eyes ? thirdPerson : firstPerson);
		firstPerson.info(!inset || eyes, inset ? MiniView.room() - 2 : 95);
		refreshItem();
		axes.setDisplay(!eyes);
		space.setDisplay(!eyes);
		refreshTarget();
		trail.setDisplay(!eyes && player);
	}

	Component status(boolean unsaved) {
		return unsaved ? Component.translatable("ucm.animator.unsaved") : Component.empty();
	}

	void refreshTarget() {
		Rows rows = screen.rowPreview.rows();
		boolean shown = rows != null && !rows.hitboxes().isEmpty();
		target.setDisplay(shown);
		if (!shown && target.isOpen()) target.hide();
	}

	void refreshItem() {
		item.refresh();
		armor.refresh();
		thirdPerson.aim.refresh(blade);
	}

	@Override
	protected void drawChildren(GUIContext context) {
		Lighting.setupLevel();
		super.drawChildren(context);
		Lighting.setupFor3DItems();
	}

	void refreshNote() {
		firstPerson.refresh();
		Component why = screen.preview().problem();
		problem.setText(why == null ? Component.empty() : why);
	}
}
