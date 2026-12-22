package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.Clip;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Slider;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

final class NumberRow extends UIElement {
	interface Edit {
		void set(float value, boolean typed);
	}

	private final Label name = new Label();
	private final Slider slider = new Slider.Horizontal();
	private final TextField field = new TextField();
	private float shown, step = 1;

	NumberRow(Component label, float nameWidth, float min, float max, Edit edit) {
		layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(3));
		slider.setOnValueChanged(value -> edit.set(Math.max(min, Timeline.snap(value, step)), false));
		slider.layout(l -> l.flex(1).height(10));
		field.setNumbersOnlyFloat(min, max);
		field.setTextResponder(text -> {
			if (!Clip.text(Float.parseFloat(text)).equals(Clip.text(shown))) edit.set(Float.parseFloat(text), true);
		});
		field.layout(l -> l.width(44));
		name(label);
		addChildren(name.layout(l -> l.width(nameWidth)), slider, field);
	}

	NumberRow zero(Component word) {
		field.setFormatter(text -> text.equals("0") ? word : Component.literal(text));
		return this;
	}

	void name(Component text) {
		name.setText(text);
	}

	void show(float value, float low, float high, float by, boolean editable) {
		shown = value;
		step = by;
		float to = Mth.clamp(value, low, high);
		slider.setRange(Math.min(low, slider.getValue()), Math.max(high, slider.getValue()));
		slider.setValue(to == low ? high : low, false);
		slider.setRange(low, high);
		slider.setValue(to, false);
		slider.setActive(editable);
		field.setActive(editable);
		field.setWheelDur(3, by * 2);
		if (!field.isFocused()) field.setText(Clip.text(value), false);
	}
}
