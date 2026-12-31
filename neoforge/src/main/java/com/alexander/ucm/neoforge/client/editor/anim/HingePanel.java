package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.neoforge.client.editor.Themes;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import com.lowdragmc.lowdraglib2.gui.ui.utils.KeyState;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

final class HingePanel extends UIElement {
	private final AnimationScreen screen;
	private final Hinges hinges;
	private final Toggle on = new Toggle();
	private final UIElement settings = new UIElement();
	private final Points points = new Points();
	private final Along along = new Along();
	private final Still still = new Still();
	private final Button move = new Button(), bake = new Button();
	private final Label pose = new Label();

	HingePanel(AnimationScreen screen) {
		this.screen = screen;
		hinges = screen.hinges;
		on.setText("ucm.animator.hinge").setOnToggleChanged(hinges::on).layout(l -> l.widthPercent(100));
		move.setText("ucm.animator.hinge.move").setOnClick(e -> hinges.moving(!hinges.isMoving()));
		move.style(s -> s.tooltips(Component.translatable("ucm.animator.hinge.move.tooltip"))).layout(l -> l.width(34));
		bake.setText("ucm.animator.hinge.bake").setOnClick(e -> hinges.bake(KeyState.isShiftDown())).layout(l -> l.widthPercent(100));
		AnimationScreen.wrap(on);
		AnimationScreen.roll(move);
		AnimationScreen.roll(bake);
		pose.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
		pose.setText("ucm.animator.hinge.pose").layout(l -> l.widthPercent(100));
		settings.layout(l -> l.widthPercent(100).gapAll(3)).addChildren(row("point", 36, points, move), row("along", 72, along), row("still", 72, still), bake, pose);
		layout(l -> l.widthPercent(100).gapAll(3).marginTop(4)).addChildren(on, settings);
	}

	private static UIElement row(String name, int width, UIElement... parts) {
		UIElement label = AnimationScreen.roll(new Label()).setText("ucm.animator.hinge." + name).layout(l -> l.width(width));
		return new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(3))
			.addChild(label).addChildren(parts);
	}

	void refresh() {
		setDisplay(hinges.canShow());
		if (!hinges.canShow()) return;
		boolean keyable = hinges.keyable(screen.bone());
		on.setOn(hinges.isOn(), false).setActive(keyable && screen.canEdit()).style(s -> s.tooltips(Component.translatable(keyable ? "ucm.animator.hinge.tooltip" : "ucm.animator.hinge.formula")));
		boolean open = hinges.isOn() && screen.canEdit();
		settings.setDisplay(open);
		if (!open) return;
		points.name(hinges.name());
		along.name(listed(hinges.picked(), "ucm.animator.hinge.along.none"));
		still.name(listed(hinges.pickedStill(), "ucm.animator.hinge.still.none"));
		Themes.mark(move, hinges.isMoving());
		boolean can = hinges.canBake();
		bake.setActive(can).style(s -> s.tooltips(Component.translatable(can ? "ucm.animator.hinge.bake.tooltip" : "ucm.animator.hinge.bake.none")));
		boolean adds = Stream.of(List.of(screen.bone()), hinges.along(), hinges.still()).flatMap(List::stream)
			.anyMatch(bone -> !screen.animation().overrides(bone));
		pose.setDisplay(screen.mob() != null && adds && screen.animation().copyOf() == null);
	}

	private static Component listed(Set<String> bones, String none) {
		if (bones.isEmpty()) return Component.translatable(none);
		return ComponentUtils.formatList(bones.stream().map(Preview::name).toList(), Component.literal(", "));
	}

	private final class Points extends SearchList {
		Points() {
			button.style(s -> s.tooltips(Component.translatable("ucm.animator.hinge.point.tooltip")));
			button.layout(l -> l.widthPercent(100));
			layout(l -> l.flex(1).minWidth(0)).addChild(button);
		}

		@Override
		protected void fill() {
			// the spots come from the pose on screen
			if (screen.combo.active()) {
				screen.editing();
				screen.poseAlone(screen.time());
			}
			for (Hinges.Spot spot : hinges.spots()) {
				if (!matches(spot.name().getString())) continue;
				row(spot.name(), spot.name().getString(), spot.name().equals(hinges.name()), 2, () -> hinges.point(spot));
			}
		}
	}

	private final class Along extends SearchList {
		Along() {
			button.style(s -> s.tooltips(Component.translatable("ucm.animator.hinge.along.tooltip")));
			button.layout(l -> l.widthPercent(100));
			layout(l -> l.flex(1).minWidth(0)).addChild(button);
		}

		@Override
		protected void fill() {
			for (String bone : hinges.attachable()) {
				Component name = Preview.name(bone);
				if (!matches(name.getString() + " " + bone)) continue;
				row(name, bone, hinges.picked().contains(bone), 2, () -> {
					hinges.attach(bone);
					show();
				});
			}
		}
	}

	private final class Still extends SearchList {
		Still() {
			button.style(s -> s.tooltips(Component.translatable("ucm.animator.hinge.still.tooltip")));
			button.layout(l -> l.widthPercent(100));
			layout(l -> l.flex(1).minWidth(0)).addChild(button);
		}

		@Override
		protected void fill() {
			for (String bone : hinges.holdable()) {
				Component name = Preview.name(bone);
				if (!matches(name.getString() + " " + bone)) continue;
				row(name, bone, hinges.pickedStill().contains(bone), 2, () -> {
					hinges.hold(bone);
					show();
				});
			}
		}
	}
}
