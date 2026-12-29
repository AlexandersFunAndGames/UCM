package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.editor.anim.Clip;
import com.lowdragmc.lowdraglib2.gui.texture.VanillaSpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Slider;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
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

	private static final VanillaSpriteTexture SLIDER = VanillaSpriteTexture.of(Constants.id("editor/slider"));
	private static final VanillaSpriteTexture BLOCKS = VanillaSpriteTexture.of(Constants.id("editor/blocks"));
	private static final int NARROW = 20, FIELD = 44, BUTTON = 14, POPUP = 90;

	private final Label name = new Label();
	private final Slider slider = new ValueSlider();
	private final TextField field = new TextField();
	private final Popup popup = new SliderPopup();
	private final Edit edit;
	@Nullable
	private Button blocks;
	private final float nameWidth, min, max;
	private float shown, step = 1;
	private Runnable settled;
	private Consumer<String> typed;
	@Nullable
	private String formula;
	private String written = "";

	NumberRow(Component label, float nameWidth, float min, float max, Edit edit) {
		this.nameWidth = nameWidth;
		this.edit = edit;
		this.min = min;
		this.max = max;
		layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(3));
		slider.setOnValueChanged(value -> edit.set(Math.max(min, Timeline.snap(value, step)), false));
		slider.layout(l -> l.flex(1).height(10).minWidth(0));
		field.setNumbersOnlyFloat(min, max);
		field.setTextResponder(text -> {
			if (formula != null || !Animations.isNumber(text)) return;
			float value = clamped(text);
			// clicking the field rewrites 30 as 30.0, not an edit
			if (!Clip.text(value).equals(Clip.text(shown))) edit.set(value, true);
		});
		field.layout(l -> l.width(FIELD).flexShrink(0));
		name(label);
		popup.setDisplay(false);
		addChildren(AnimationScreen.roll(name).layout(l -> l.width(nameWidth)), slider, popup, field);
	}

	NumberRow zero(Component word) {
		field.setFormatter(text -> text.equals("0") ? word : Component.literal(text));
		return this;
	}

	@Override
	public void screenTick() {
		super.screenTick();
		fit();
	}

	private void fit() {
		boolean narrow = getSizeWidth() - nameWidth - FIELD - (blocks == null ? 0 : BUTTON) - 6 < NARROW;
		if (getSizeWidth() == 0 || narrow == (slider.getParent() != this)) return;
		popup.hide();
		slider.getParent().removeChild(slider);
		if (narrow) popup.list.addChild(slider);
		else addChildAt(slider, 1);
		popup.setDisplay(narrow && formula == null);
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

	NumberRow blocks(Runnable open) {
		blocks = new Button();
		blocks.noText().addPreIcon(BLOCKS);
		blocks.setOnClick(e -> {
			commit();
			write();
			open.run();
		});
		blocks.style(s -> s.tooltips(Component.translatable("ucm.animator.formula.blocks")));
		blocks.layout(l -> l.width(11).height(11).paddingAll(2).flexShrink(0));
		addChild(blocks);
		return this;
	}

	// what the row holds
	String text() {
		return shownText();
	}

	// as if it was typed into the field
	void enter(String text) {
		settled.run();
		if (!Animations.isNumber(text)) typed.accept(text);
		else if (formula != null) typed.accept(Clip.text(clamped(text)));
		else edit.set(clamped(text), false);
	}

	void formula(@Nullable String text) {
		boolean flips = (text == null) != (formula == null);
		formula = text;
		if (flips) mode();
	}

	private void mode() {
		slider.setDisplay(formula == null);
		popup.setDisplay(formula == null && slider.getParent() != this);
		if (formula != null) popup.hide();
		field.layout(l -> {
			if (formula == null) l.width(FIELD).flexGrow(0);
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
		// setRange fires an edit if the old value is outside
		float to = Mth.clamp(value, low, high);
		slider.setRange(Math.min(low, slider.getValue()), Math.max(high, slider.getValue()));
		slider.setValue(to == low ? high : low, false);
		slider.setRange(low, high);
		slider.setValue(to, false);
		slider.setActive(editable);
		popup.button.setActive(editable);
		if (blocks != null) blocks.setActive(editable);
		field.setActive(editable);
		field.setWheelDur(3, by * 2);
		if (!field.isFocused()) write();
	}

	@Nullable
	private ScrollerView scroller() {
		for (UIElement at = getParent(); at != null; at = at.getParent()) {
			if (at instanceof ScrollerView found) return found;
		}
		return null;
	}

	// setActive alone leaves a slider working
	private static final class ValueSlider extends Slider.Horizontal {
		// LSS selectors match by element name
		@Override
		public String name() {
			return "slider-horizontal";
		}

		@Override
		protected void onDraggingHandle(UIEvent event) {
			if (isActive()) super.onDraggingHandle(event);
		}

		@Override
		protected void clickTrackContainer(UIEvent event) {
			if (isActive()) super.clickTrackContainer(event);
		}

		@Override
		protected void onScrollWheel(UIEvent event) {
			if (isActive()) super.onScrollWheel(event);
		}
	}

	private final class SliderPopup extends Popup {
		SliderPopup() {
			button.noText().addPreIcon(SLIDER);
			button.style(s -> s.tooltips(Component.translatable("ucm.animator.slider")));
			button.layout(l -> l.width(11).height(11).paddingAll(2));
			layout(l -> l.flexShrink(0)).addChild(button);
			list.layout(l -> l.flexDirection(FlexDirection.ROW).width(POPUP));
			// the button toggles itself, hiding here would reopen it
			list.setEnforceFocus(e -> {
				if (!button.isSelfOrChildHover()) hide();
			});
			list.addEventListener(UIEvents.TICK, e -> {
				for (UIElement at = NumberRow.this; at != null; at = at.getParent()) {
					if (!at.isDisplayed()) hide();
				}
				ScrollerView side = scroller();
				if (side == null) return;
				float middle = button.getPositionY() + button.getSizeHeight() / 2, top = side.viewPort.getContentY();
				if (middle < top || middle > top + side.viewPort.getContentHeight()) hide();
			});
		}

		@Override
		public void show() {
			super.show();
			list.focus();
		}

		@Override
		protected void place() {
			UIElement root = getModularUI().ui.rootElement;
			ScrollerView side = scroller();
			float edge = side == null ? getPositionX() : side.getPositionX();
			float left = edge - root.getPositionX() - POPUP - 2;
			float top = NumberRow.this.getPositionY() - root.getPositionY() + NumberRow.this.getSizeHeight() / 2 - 8;
			list.layout(l -> l.left(left).top(top));
		}
	}
}
