package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.model.Completion;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

class Suggestions extends ScrollerView {
	static final int WIDTH = 190;
	private static final int ROW = 12, ROWS = 8;

	private final Function<Completion, Component> type;
	private final Consumer<Completion> accept;
	private final List<UIElement> rows = new ArrayList<>();
	private List<Completion> shown = List.of();
	private int picked;
	int listed = 50;

	Suggestions(Function<Completion, Component> type, Consumer<Completion> accept) {
		this.type = type;
		this.accept = accept;
		addClass("__selector_dialog__");
		layout(l -> l.positionType(TaffyPosition.ABSOLUTE).width(WIDTH).paddingAll(2));
		stopInteractionEventsPropagation();
	}

	@Override
	public String name() {
		return "scroller-view";
	}

	void fill(List<Completion> completions) {
		shown = completions;
		clearAllScrollViewChildren();
		rows.clear();
		int dim = EditorTheme.current().syntax.punctuation();
		for (Completion completion : shown.subList(0, Math.min(shown.size(), listed))) {
			MutableComponent text = Component.literal(completion.name());
			String label = completion.label().getString();
			if (!label.equalsIgnoreCase(completion.name().replace('_', ' '))) {
				text.append(Component.literal(" " + label).withStyle(s -> s.withColor(dim)));
			}
			Label name = new Label();
			name.setText(text);
			name.textStyle(s -> s.adaptiveWidth(false).textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false);
			Label typeLabel = new Label();
			typeLabel.setText(type.apply(completion).copy().withStyle(s -> s.withColor(dim)));
			typeLabel.textStyle(s -> s.adaptiveWidth(true));
			UIElement row = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).widthPercent(100).height(ROW).paddingHorizontal(2).gapAll(6))
				.addChildren(name.layout(l -> l.flex(1)), typeLabel);
			int index = rows.size();
			row.addEventListener(UIEvents.MOUSE_DOWN, e -> {
				if (e.button != 0) return;
				picked = index;
				accept.accept(shown.get(index));
			});
			rows.add(row);
			addScrollViewChild(row);
		}
		if (!rows.isEmpty()) pick(0);
	}

	List<Completion> shown() {
		return shown;
	}

	void unpick() {
		picked = -1;
		highlight();
	}

	Completion picked() {
		return shown.get(picked);
	}

	float fullHeight() {
		return Math.min(rows.size(), ROWS) * ROW + 10;
	}

	void hide() {
		if (getParent() != null) getParent().removeChild(this);
		shown = List.of();
	}

	boolean takes(int key) {
		if (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN) return true;
		return picked >= 0 && (key == GLFW.GLFW_KEY_TAB || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER);
	}

	boolean key(int key) {
		if (!takes(key)) return false;
		switch (key) {
			case GLFW.GLFW_KEY_UP -> pick(picked < 0 ? rows.size() - 1 : picked - 1);
			case GLFW.GLFW_KEY_DOWN -> pick(picked + 1);
			default -> accept.accept(picked());
		}
		return true;
	}

	private void pick(int index) {
		picked = Math.floorMod(index, rows.size());
		highlight();
		scrollToChildDelayed(rows.get(picked));
	}

	private void highlight() {
		for (int i = 0; i < rows.size(); i++) {
			IGuiTexture background = i == picked ? Themes.picked() : IGuiTexture.EMPTY;
			rows.get(i).style(s -> s.backgroundTexture(background));
		}
	}
}
