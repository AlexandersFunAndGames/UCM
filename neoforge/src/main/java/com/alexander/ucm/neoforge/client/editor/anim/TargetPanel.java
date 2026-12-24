package com.alexander.ucm.neoforge.client.editor.anim;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEventListener;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.List;
import java.util.stream.Stream;

final class TargetPanel extends Popup {
	private final AnimationScreen screen;
	private final List<Selector<?>> selectors;
	private final UIElement ground;
	private final UIEventListener outside = e -> clickedElsewhere(e.target);

	TargetPanel(AnimationScreen screen, ThirdPersonView view) {
		this.screen = screen;
		selectors = List.of(view.ground.kinds, view.dummy.all);
		selectors.forEach(selector -> selector.dialog.style(s -> s.zIndex(3)));
		button.setText("ucm.animator.target").style(s -> s.tooltips(Component.translatable("ucm.animator.target.panel.tooltip")));
		addChild(button);
		ground = row("ucm.animator.ground", view.ground.kinds);
		list.addChildren(ground, row("ucm.animator.target", view.dummy.all), view.dummy.distance);
	}

	static int nameWidth() {
		return Stream.of("ucm.animator.ground", "ucm.animator.target", "ucm.animator.target.distance").mapToInt(key -> Minecraft.getInstance().font.width(Component.translatable(key))).max().orElseThrow() + 4;
	}

	private static UIElement row(String name, UIElement field) {
		return new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(3))
			.addChildren(new Label().setText(name).layout(l -> l.width(nameWidth())), field.layout(l -> l.flex(1)));
	}

	@Override
	void show() {
		ground.setDisplay(screen.onAttack());
		super.show();
		getModularUI().ui.rootElement.addEventListener(UIEvents.MOUSE_DOWN, outside, true);
	}

	@Override
	void clickedElsewhere(@Nullable UIElement on) {
		if (Stream.concat(Stream.of(button, list, screen.bottom()), selectors.stream().map(selector -> selector.dialog)).noneMatch(part -> part.isAncestorOf(on))) hide();
	}

	@Override
	void hide() {
		selectors.forEach(Selector::hide);
		getModularUI().ui.rootElement.removeEventListener(UIEvents.MOUSE_DOWN, outside, true);
		super.hide();
	}

	@Override
	protected void place() {
		UIElement root = getModularUI().ui.rootElement;
		float width = 190, left = Math.min(getPositionX() - root.getPositionX(), root.getSizeWidth() - width - 6);
		list.layout(l -> l.left(left).top(getPositionY() - root.getPositionY() + getSizeHeight() + 1).width(width));
	}
}
