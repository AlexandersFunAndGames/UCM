package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.editor.anim.Clip;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Slider;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.function.Consumer;

final class NumberRow extends UIElement {
	interface Edit {
		void set(float value, boolean typed);
	}

	private final Label name = new Label();
	private final Slider slider = new Slider.Horizontal();
	private final TextField field = new TextField();
	private final float min, max;
	private float shown, step = 1;
	private Runnable settled;
	private Consumer<String> typed;
	@Nullable
	private String formula;
	private String written = "";

	NumberRow(Component label, float nameWidth, float min, float max, Edit edit) {
		this.min = min;
		this.max = max;
		layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(3));
		slider.setOnValueChanged(value -> edit.set(Math.max(min, Timeline.snap(value, step)), false));
		slider.layout(l -> l.flex(1).height(10));
		field.setNumbersOnlyFloat(min, max);
		field.setTextResponder(text -> {
			if (formula != null || !Animations.isNumber(text)) return;
			float value = clamped(text);
			if (!Clip.text(value).equals(Clip.text(shown))) edit.set(value, true);
		});
		field.layout(l -> l.width(44));
		name(label);
		addChildren(name.layout(l -> l.width(nameWidth)), slider, field);
	}

	NumberRow zero(Component word) {
		field.setFormatter(text -> text.equals("0") ? word : Component.literal(text));
		return this;
	}

	void rollName() {
		name.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false);
	}

	NumberRow formulas(Runnable settled, Consumer<String> typed) {
		this.settled = settled;
		this.typed = typed;
		field.addEventListener(UIEvents.FOCUS, e -> settled.run());
		field.addEventListener(UIEvents.KEY_DOWN, e -> {
			if (e.keyCode == GLFW.GLFW_KEY_ENTER || e.keyCode == GLFW.GLFW_KEY_KP_ENTER) commit();
		});
		field.addEventListener(UIEvents.BLUR, e -> {
			commit();
			write();
		});
		mode();
		return this;
	}

	void formula(@Nullable String text) {
		boolean flips = (text == null) != (formula == null);
		formula = text;
		if (flips) mode();
	}

	private void mode() {
		slider.setDisplay(formula == null);
		field.layout(l -> {
			if (formula == null) l.width(44).flexGrow(0);
			else l.width(0).flexGrow(1);
		});
		if (formula == null) field.setNumbersOnlyFloat(min, max);
		else field.setAnyString();
		field.setCharValidator(c -> true);
		field.setTextValidator(s -> true);
		field.style(s -> s.tooltips(new String[0]));
	}

	private String shownText() {
		return formula != null ? formula : Clip.text(shown);
	}

	private float clamped(String text) {
		return Mth.clamp(Float.parseFloat(text), min, max);
	}

	void commit() {
		String text = field.getRawText();
		if (text.equals(written)) return;
		written = text;
		if (!Animations.isNumber(text)) typed.accept(text);
		else if (formula != null) typed.accept(Clip.text(clamped(text)));
		else settled.run();
	}

	private void write() {
		field.setText(shownText(), false);
		written = field.getRawText();
		if (formula != null) field.setCursor(0);
	}

	float shown() {
		return shown;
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
		if (!field.isFocused()) write();
	}
}
