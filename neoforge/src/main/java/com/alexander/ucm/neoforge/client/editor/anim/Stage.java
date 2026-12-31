package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.lowdragmc.lowdraglib2.gui.texture.ColorBorderTexture;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.mojang.blaze3d.platform.Lighting;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;

final class Stage extends UIElement {
	private static Mode mode = Mode.ONE;
	private static boolean throughEyes;

	private enum Mode {
		ONE, BOTH, MINI
	}

	private final AnimationScreen screen;
	final ThirdPersonView thirdPerson;
	private final FirstPersonView firstPerson;
	final HeldItem item;
	private final MiniView mini;
	private final Button third = new Button(), first = new Button(), split = new Button(), small = new Button();
	private final UIElement tools = new UIElement(), views = new UIElement(), space, trail, flat;
	private final TargetPanel target;
	private final Toggle blade = new Toggle();
	private final Label problem = new Label(), status;
	@Nullable
	private StageWindow window;
	private UIElement home;
	private boolean moving;
	private float flatWide;

	Stage(AnimationScreen screen, PreviewPlayer player, Label status) {
		this.screen = screen;
		this.status = status;
		thirdPerson = new ThirdPersonView(screen, player);
		firstPerson = new FirstPersonView(screen, player);
		item = new HeldItem(screen);
		mini = new MiniView(screen, this::refresh);
		space = thirdPerson.spaceButton();
		trail = thirdPerson.trailToggle();
		flat = thirdPerson.views.buttons();
		target = new TargetPanel(screen, thirdPerson);
		blade.setText("ucm.animator.blade").setOn(false, false).setOnToggleChanged(thirdPerson.aim::on).layout(l -> l.width(46));
		third.setText("ucm.animator.view.third").setOnClick(e -> look(Mode.ONE, false))
			.style(s -> s.tooltips(Component.translatable("ucm.animator.view.third.tooltip")));
		first.setText("ucm.animator.view.first").setOnClick(e -> look(Mode.ONE, true))
			.style(s -> s.tooltips(Component.translatable("ucm.animator.view.first.tooltip")));
		split.setText("ucm.animator.view.both").setOnClick(e -> look(Mode.BOTH, throughEyes))
			.style(s -> s.tooltips(Component.translatable("ucm.animator.view.both.tooltip")));
		small.setText("ucm.animator.view.mini").setOnClick(e -> look(Mode.MINI, throughEyes))
			.style(s -> s.tooltips(Component.translatable("ucm.animator.view.mini.tooltip")));
		thirdPerson.layout(l -> l.heightPercent(100).flex(1));
		firstPerson.layout(l -> l.heightPercent(100).flex(1));
		views.layout(l -> l.flexDirection(FlexDirection.ROW)).addChildren(third, first, split, small);
		tools.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(1).top(1)
			.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignItems(AlignItems.CENTER).gapAll(4))
			.style(s -> s.zIndex(1))
			.addChildren(views, flat, space, trail, blade, item, target);
		status.textStyle(s -> s.textWrap(TextWrap.HIDE)).setOverflowVisible(false);
		status.setAllowHitTest(false).style(s -> s.zIndex(1)).layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(3).bottom(1).widthPercent(95));
		problem.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true))
			.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(3).topPercent(45).widthPercent(95));
		// removing a scene drops its renderer, keep both and hide one
		layout(l -> l.flex(1).widthPercent(100).flexDirection(FlexDirection.ROW))
			.addChildren(mini.back, thirdPerson, firstPerson, mini, problem, status, screen.combo.name, tools);
	}

	@Override
	public void screenTick() {
		super.screenTick();
		// the flat views make way first, they have keys and a menu too
		boolean eyes = screen.inFirstPerson(), both = screen.mob() == null && mode == Mode.BOTH;
		if (flat.getSizeWidth() > 0) flatWide = flat.getSizeWidth();
		float needed = flatWide;
		for (UIElement tool : tools.getChildren()) {
			if (tool != flat && tool.isDisplayed()) needed += tool.getSizeWidth() + 4;
		}
		float room = both ? getContentWidth() / 2 : getContentWidth() - 1;
		flat.setDisplay((both || !eyes) && needed <= room);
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

	void look(boolean eyes) {
		look(mode, eyes);
	}

	void flipBoth() {
		look(mode == Mode.BOTH ? Mode.ONE : Mode.BOTH, screen.inFirstPerson());
	}

	private void look(Mode picked, boolean eyes) {
		Popup.close();
		mode = picked;
		throughEyes = eyes;
		screen.openClip();
		refresh();
	}

	void refresh() {
		boolean eyes = screen.inFirstPerson(), player = screen.mob() == null;
		boolean both = player && mode == Mode.BOTH, inset = player && mode == Mode.MINI;
		views.setDisplay(player);
		Themes.mark(third, !both && !inset && !eyes);
		Themes.mark(first, !both && !inset && eyes);
		Themes.mark(split, both);
		Themes.mark(small, inset);
		thirdPerson.setDisplay(both || inset || !eyes);
		firstPerson.setDisplay(both || inset || eyes);
		mini.hold(!inset ? null : eyes ? thirdPerson : firstPerson);
		firstPerson.info(!inset || eyes, inset ? MiniView.room() - 2 : 95);
		refreshItem();
		space.setDisplay(both || !eyes);
		flat.setDisplay(both || !eyes);
		refreshTarget();
		trail.setDisplay((both || inset || !eyes) && player);
		tools.layout(l -> {
			if (both) l.widthPercent(50);
			else l.widthAuto();
		});
		IGuiTexture edited = new ColorBorderTexture(-1, EditorTheme.current().selected);
		thirdPerson.style(s -> s.overlayTexture(both && !eyes ? edited : IGuiTexture.EMPTY));
		firstPerson.style(s -> s.overlayTexture(both && eyes ? edited : IGuiTexture.EMPTY));
	}

	Component status(boolean unsaved) {
		return unsaved ? Component.translatable("ucm.animator.unsaved") : Component.empty();
	}

	void refreshTarget() {
		boolean shown = (mode != Mode.ONE || !screen.inFirstPerson()) && screen.rowPreview.isOnHitbox() && screen.rowPreview.rows() != null;
		target.setDisplay(shown);
		if (!shown && target.isOpen()) target.hide();
	}

	void refreshItem() {
		item.refresh();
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
