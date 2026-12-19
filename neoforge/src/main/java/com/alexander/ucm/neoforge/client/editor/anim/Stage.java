package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.lowdragmc.lowdraglib2.gui.texture.ColorBorderTexture;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.network.chat.Component;

final class Stage extends UIElement {
	private static boolean both, throughEyes;

	private final AnimationScreen screen;
	final ThirdPersonView thirdPerson;
	private final FirstPersonView firstPerson;
	private final Button third = new Button(), first = new Button(), split = new Button();
	private final UIElement tools = new UIElement(), space, trail;

	Stage(AnimationScreen screen, PreviewPlayer player, Label status) {
		this.screen = screen;
		thirdPerson = new ThirdPersonView(screen, player);
		firstPerson = new FirstPersonView(screen, player);
		space = thirdPerson.spaceButton();
		trail = thirdPerson.trailToggle();
		third.setText("ucm.animator.view.third").setOnClick(e -> look(false, false)).style(s -> s.tooltips(Component.translatable("ucm.animator.view.third.tooltip")));
		first.setText("ucm.animator.view.first").setOnClick(e -> look(false, true)).style(s -> s.tooltips(Component.translatable("ucm.animator.view.first.tooltip")));
		split.setText("ucm.animator.view.both").setOnClick(e -> look(true, throughEyes)).style(s -> s.tooltips(Component.translatable("ucm.animator.view.both.tooltip")));
		thirdPerson.layout(l -> l.heightPercent(100).flex(1));
		firstPerson.layout(l -> l.heightPercent(100).flex(1));
		UIElement views = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW)).addChildren(third, first, split);
		tools.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(1).top(1).flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignItems(AlignItems.CENTER).gapAll(4))
			.addChildren(views, space, trail);
		status.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(3).bottom(1).widthPercent(95));
		layout(l -> l.flex(1).widthPercent(100).flexDirection(FlexDirection.ROW)).addChildren(thirdPerson, firstPerson, status, tools);
	}

	boolean both() {
		return both;
	}

	boolean throughEyes() {
		return throughEyes;
	}

	void look(boolean atBoth, boolean eyes) {
		both = atBoth;
		throughEyes = eyes;
		screen.openVersion();
		refresh();
	}

	void refresh() {
		boolean eyes = screen.inFirstPerson();
		third.setActive(!screen.onlyHands());
		Themes.mark(third, !both && !eyes);
		Themes.mark(first, !both && eyes);
		Themes.mark(split, both);
		thirdPerson.setDisplay(both || !eyes);
		firstPerson.setDisplay(both || eyes);
		space.setDisplay(both || !eyes);
		trail.setDisplay((both || !eyes) && !screen.whole());
		tools.layout(l -> {
			if (both) l.widthPercent(50);
			else l.widthAuto();
		});
		IGuiTexture edited = new ColorBorderTexture(-1, EditorTheme.current().selected);
		thirdPerson.style(s -> s.overlayTexture(both && !eyes ? edited : IGuiTexture.EMPTY));
		firstPerson.style(s -> s.overlayTexture(both && eyes ? edited : IGuiTexture.EMPTY));
	}

	void refreshNote() {
		firstPerson.refresh();
	}
}
