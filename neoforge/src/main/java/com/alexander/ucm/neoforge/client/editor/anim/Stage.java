package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.lowdragmc.lowdraglib2.gui.texture.ColorBorderTexture;
import com.lowdragmc.lowdraglib2.gui.texture.DynamicTexture;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.VanillaSpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Menu;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEventListener;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import com.mojang.blaze3d.platform.Lighting;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Tuple;
import org.joml.Vector2f;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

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
	private final UIElement tools = new UIElement(), corner = new UIElement(), column = new UIElement();
	private final AxisGizmo axes;
	private final Button view, space, trail, blade;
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
		firstPerson = new FirstPersonView(screen, player);
		item = new HeldItem(screen);
		mini = new MiniView(screen, this::refresh);
		space = thirdPerson.spaceButton();
		trail = thirdPerson.trailButton();
		target = new TargetPanel(screen, thirdPerson);
		view = iconButton(icon(() -> "view_" + viewName(), () -> false), e -> viewMenu());
		view.setId("view_mode");
		blade = iconButton(icon(() -> "blade", () -> thirdPerson.aim.isOn()), e -> {
			thirdPerson.aim.flip();
			thirdPerson.aim.refresh((Button) e.currentElement);
		});
		axes = new AxisGizmo(thirdPerson.views);
		thirdPerson.layout(l -> l.heightPercent(100).flex(1));
		firstPerson.layout(l -> l.heightPercent(100).flex(1));
		tools.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(1).top(1)
			.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignItems(AlignItems.CENTER).gapAll(4))
			.style(s -> s.zIndex(1))
			.addChildren(item, target);
		column.setAllowHitTest(false).layout(l -> l.flexDirection(FlexDirection.COLUMN).gapAll(1));
		column.addChildren(view, space, trail, blade);
		corner.setAllowHitTest(false).style(s -> s.zIndex(1))
			.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).top(1).marginRight(1).flexDirection(FlexDirection.COLUMN)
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

	static IGuiTexture icon(Supplier<String> name, BooleanSupplier on) {
		return DynamicTexture.of(() -> {
			VanillaSpriteTexture sprite = VanillaSpriteTexture.of(Constants.id("editor/" + name.get()));
			// marked buttons are dark enough for white in the light theme too
			return EditorTheme.current() == EditorTheme.LIGHT && !on.getAsBoolean() ? sprite.setColor(EditorTheme.LIGHT.text) : sprite;
		});
	}

	static Button iconButton(IGuiTexture icon, UIEventListener click) {
		Button button = new Button();
		button.noText().addPreIcon(icon).setOnClick(click).layout(l -> l.width(14).height(14));
		return button;
	}

	private String viewName() {
		boolean player = screen.mob() == null;
		if (player && mode == Mode.BOTH) return "both";
		if (player && mode == Mode.MINI) return "mini";
		return screen.inFirstPerson() ? "first" : "third";
	}

	private void viewMenu() {
		boolean eyes = screen.inFirstPerson();
		Map<String, Runnable> picks = new LinkedHashMap<>();
		picks.put("third", () -> look(Mode.ONE, false));
		picks.put("first", () -> look(Mode.ONE, true));
		picks.put("both", () -> look(Mode.BOTH, throughEyes));
		picks.put("mini", () -> look(Mode.MINI, throughEyes));
		String now = viewName();
		TreeBuilder.Menu items = TreeBuilder.Menu.start();
		Map<Component, String> names = new HashMap<>();
		int widest = 0;
		for (Map.Entry<String, Runnable> pick : picks.entrySet()) {
			Component name = Component.translatable("ucm.animator.view." + pick.getKey());
			items.leaf(pick.getKey().equals(now) ? Themes.CHECK : IGuiTexture.EMPTY, name, pick.getValue());
			names.put(name, pick.getKey());
			widest = Math.max(widest, Minecraft.getInstance().font.width(name));
		}
		int wide = widest + 30;
		Vector2f left = new Vector2f(view.getPositionX() + view.getSizeWidth() - wide, view.getPositionY() + view.getSizeHeight());
		Menu<Tuple<IGuiTexture, Component>, Runnable> menu = thirdPerson.views.open(items, view.localToWorld(left));
		menu.layout(l -> l.width(wide));
		menu.getNodeUIs().forEach((node, item) -> {
			String picked = names.get(node.getKey().getB());
			item.setId("view_" + picked);
			item.style(s -> s.tooltips(Component.translatable("ucm.animator.view." + picked + ".tooltip")));
		});
	}

	@Override
	public void screenTick() {
		super.screenTick();
		boolean both = screen.mob() == null && mode == Mode.BOTH;
		float room = both ? getContentWidth() / 2 : getContentWidth();
		float high = column.getChildren().stream().filter(UIElement::isDisplayed).count() * 15 + AxisGizmo.SIZE + 1;
		float below = getContentHeight() - 1;
		// the mini view starts in the bottom right, stay above it
		if (screen.mob() == null && mode == Mode.MINI && mini.getPositionX() + mini.getSizeWidth() > getContentX() + room - AxisGizmo.SIZE - 1)
			below = Math.min(below, mini.getPositionY() - getContentY() - 1);
		boolean sideways = axes.isDisplayed() && high > below;
		if (sideways != row) {
			row = sideways;
			corner.layout(l -> l.flexDirection(row ? FlexDirection.ROW_REVERSE : FlexDirection.COLUMN));
			column.layout(l -> l.flexDirection(row ? FlexDirection.ROW : FlexDirection.COLUMN));
		}
		float wide = room - corner.getSizeWidth() - 4;
		if (wide != toolsWide) {
			toolsWide = wide;
			tools.layout(l -> l.maxWidth(toolsWide));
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
		view.setDisplay(player);
		String shown = "ucm.animator.view." + viewName();
		view.style(s -> s.tooltips(Component.translatable("ucm.animator.view.mode", Component.translatable(shown)),
			Component.translatable(shown + ".tooltip")));
		thirdPerson.setDisplay(both || inset || !eyes);
		firstPerson.setDisplay(both || inset || eyes);
		mini.hold(!inset ? null : eyes ? thirdPerson : firstPerson);
		firstPerson.info(!inset || eyes, inset ? MiniView.room() - 2 : 95);
		refreshItem();
		axes.setDisplay(both || !eyes);
		space.setDisplay(both || !eyes);
		corner.layout(l -> l.rightPercent(both ? 50 : 0));
		refreshTarget();
		trail.setDisplay((both || !eyes) && player);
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
