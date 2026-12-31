package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.neoforge.client.editor.Themes;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEventListener;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.stream.Stream;

final class TargetPanel extends Popup {
	private final AnimationScreen screen;
	private final Selector<?> ground;
	private final Button mob = new Button();
	private final TargetBrowser browser;
	private final UIEventListener outside = e -> clickedElsewhere(e.target);

	TargetPanel(AnimationScreen screen, ThirdPersonView view) {
		this.screen = screen;
		ground = view.ground.kinds;
		ground.dialog.style(s -> s.zIndex(3));
		browser = new TargetBrowser(view.dummy);
		mob.setOnClick(e -> browser.show()).style(s -> s.tooltips(Component.translatable("ucm.animator.target.tooltip")));
		mob.setId("target_mob");
		Themes.roll(mob);
		button.setText("ucm.animator.target").style(s -> s.tooltips(Component.translatable("ucm.animator.target.panel.tooltip")));
		addChildren(button, browser);
		list.addChildren(row("ucm.animator.ground", view.ground.kinds), row("ucm.animator.target", mob), view.dummy.distance, view.dummy.number);
	}

	static int nameWidth() {
		return Stream.of("ucm.animator.ground", "ucm.animator.target", "ucm.animator.target.distance", "ucm.animator.target.count")
			.mapToInt(key -> Minecraft.getInstance().font.width(Component.translatable(key))).max().orElseThrow() + 4;
	}

	private static UIElement row(String name, UIElement field) {
		return new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(3))
			.addChildren(new Label().setText(name).layout(l -> l.width(nameWidth())), field.layout(l -> l.flex(1)));
	}

	@Override
	public void show() {
		super.show();
		mob.setText(TargetPreview.picked == null ? Component.translatable("ucm.animator.target.none") : TargetPreview.picked.name());
		getModularUI().ui.rootElement.addEventListener(UIEvents.MOUSE_DOWN, outside, true);
	}

	@Override
	void clickedElsewhere(@Nullable UIElement on) {
		if (Stream.of(button, list, screen.bottom(), ground.dialog)
			.noneMatch(part -> part.isAncestorOf(on))) hide();
	}

	@Override
	void hide() {
		ground.hide();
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
