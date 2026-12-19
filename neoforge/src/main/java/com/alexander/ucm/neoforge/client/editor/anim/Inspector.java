package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.editor.anim.Clip;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Slider;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

final class Inspector extends UIElement {
	private static final String[] AXES = {"X", "Y", "Z"};
	private static final int[] COLORS = {0xFF6060, 0x60E060, 0x7090FF};

	private final AnimationScreen screen;
	private final Label title = new Label(), state = new Label();
	private final Map<Kind, Button> kinds = new EnumMap<>(Kind.class);
	private final Slider[] sliders = new Slider[3];
	private final TextField[] fields = new TextField[3];
	private final Selector<Easing> easing = new Selector<>();
	private final Button key = new Button();
	private final float[] shown = new float[3];
	private boolean hasKey;

	Inspector(AnimationScreen screen) {
		this.screen = screen;
		layout(l -> l.widthPercent(100).gapAll(3));
		UIElement tabs = row();
		for (Kind kind : Kind.values()) {
			Button tab = new Button();
			tab.setText("ucm.animator." + kind.key()).setOnClick(e -> screen.kind(kind));
			tab.layout(l -> l.flex(1));
			kinds.put(kind, tab);
			tabs.addChild(tab);
		}
		addChildren(title, tabs);
		for (int i = 0; i < 3; i++) addChild(axis(i));
		state.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
		state.layout(l -> l.widthPercent(100));
		easing.setCandidates(List.of(Easing.values()));
		easing.setCandidateUIProvider(e -> new Label().setText(Component.literal(Clip.name(e == null ? Easing.LINEAR : e))));
		easing.setOnValueChanged(e -> {
			if (hasKey) screen.changed(() -> screen.clip().easing(screen.bone(), screen.kind(), screen.time(), e));
		});
		easing.style(s -> s.tooltips(Component.translatable("ucm.animator.easing.tooltip")));
		easing.layout(l -> l.flex(1));
		key.setOnClick(e -> {
			if (hasKey) screen.deleteKey();
			else screen.setValue(screen.kind(), shown[0], shown[1], shown[2]);
		});
		key.layout(l -> l.widthPercent(100));
		addChildren(state, row().addChildren(new Label().textStyle(s -> s.adaptiveWidth(true)).setText("ucm.animator.easing"), easing), key,
			row().addChildren(new Label().textStyle(s -> s.adaptiveWidth(true)).setText("ucm.animator.pose"),
				pose("copy", "Ctrl+C", screen::copyPose), pose("paste", "Ctrl+V", screen::pastePose), pose("key", "K", screen::keyPose)));
	}

	private static UIElement row() {
		return new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(3));
	}

	private static UIElement pose(String name, String shortcut, Runnable action) {
		Button button = new Button();
		button.setText("ucm.animator.pose." + name).setOnClick(e -> action.run());
		button.style(s -> s.tooltips(Component.translatable("ucm.animator.pose." + name + ".tooltip", shortcut)));
		return button.layout(l -> l.flex(1));
	}

	private UIElement axis(int axis) {
		Slider slider = new Slider.Horizontal();
		slider.setOnValueChanged(value -> set(axis, Timeline.snap(value, screen.kind() == Kind.ROTATION ? 0.5F : 0.05F)));
		slider.layout(l -> l.flex(1).height(10));
		sliders[axis] = slider;
		TextField field = new TextField().setNumbersOnlyFloat(-3600, 3600);
		field.setTextResponder(text -> {
			if (!Clip.text(Float.parseFloat(text)).equals(Clip.text(shown[axis]))) screen.typed(() -> set(axis, Float.parseFloat(text)));
		});
		field.layout(l -> l.width(44));
		fields[axis] = field;
		Label name = new Label();
		name.textStyle(s -> s.adaptiveWidth(true));
		name.setText(Component.literal(AXES[axis]).withStyle(s -> s.withColor(COLORS[axis])));
		return row().addChildren(name, slider, field);
	}

	private void set(int axis, float value) {
		float[] values = shown.clone();
		values[axis] = value;
		screen.setValue(screen.kind(), values[0], values[1], values[2]);
	}

	void refresh() {
		Kind kind = screen.kind();
		Clip clip = screen.clip();
		boolean editable = screen.canEdit();
		title.setText(Component.translatable("ucm.animator.bone." + screen.bone()));
		kinds.forEach((k, tab) -> tab.setActive(k != kind));
		hasKey = clip != null && !Float.isNaN(clip.keyAt(screen.bone(), kind, screen.time()));
		float[] values = clip == null ? new float[3] : clip.value(screen.bone(), kind, screen.time());
		float range = kind == Kind.ROTATION ? 180 : kind == Kind.POSITION ? 16 : 4;
		for (int i = 0; i < 3; i++) {
			shown[i] = values[i];
			float low = kind == Kind.SCALE ? 0 : -range;
			sliders[i].setValue(0F, false);
			sliders[i].setRange(low, range);
			sliders[i].setValue(Mth.clamp(values[i], low, range), false);
			sliders[i].setActive(editable);
			fields[i].setActive(editable);
			fields[i].setWheelDur(2, kind == Kind.ROTATION ? 1 : 0.1F);
			if (!fields[i].isFocused()) fields[i].setText(Clip.text(values[i]), false);
		}
		state.setText(clip != null && !editable ? "ucm.animator.formula" : hasKey ? "ucm.animator.key" : "ucm.animator.no_key");
		easing.setActive(hasKey && editable && clip.times(screen.bone(), kind).getFirst() < screen.time());
		easing.setSelected(hasKey ? clip.easing(screen.bone(), kind, screen.time()) : Easing.LINEAR, false);
		key.setText(hasKey ? "ucm.animator.key.delete" : "ucm.animator.key.add");
		key.setActive(editable);
	}
}
