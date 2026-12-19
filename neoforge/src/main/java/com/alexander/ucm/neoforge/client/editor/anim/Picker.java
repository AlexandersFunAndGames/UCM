package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.Icons;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;

final class Picker extends UIElement {
	private final AnimationScreen screen;
	private final Button button = new Button(), previous = new Button(), next = new Button();
	private final UIElement list = new UIElement();
	private final TextField search = new TextField();
	private final ScrollerView rows = new ScrollerView();
	private List<Entry> entries = List.of();
	@Nullable
	private Entry first;

	Picker(AnimationScreen screen) {
		this.screen = screen;
		button.setOnClick(e -> {
			if (isOpen()) hide();
			else show();
		});
		button.layout(l -> l.flex(1).maxWidth(260));
		previous.noText().addPreIcon(Icons.LEFT).setOnClick(e -> step(-1)).style(s -> s.tooltips(Component.translatable("ucm.animator.previous")));
		next.noText().addPreIcon(Icons.RIGHT).setOnClick(e -> step(1)).style(s -> s.tooltips(Component.translatable("ucm.animator.next")));
		layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(2)).addChildren(button, previous, next);
		button.style(s -> s.tooltips(Component.translatable("ucm.animator.search.tooltip")));
		search.textFieldStyle(s -> s.placeholder(Component.translatable("ucm.animator.search")));
		search.setTextResponder(text -> fill());
		search.layout(l -> l.widthPercent(100).height(16));
		rows.layout(l -> l.widthPercent(100).flex(1));
		list.addClass("__selector_dialog__");
		list.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).gapAll(3).paddingAll(3)).style(s -> s.zIndex(1));
		list.addChildren(search, rows);
		list.setEnforceFocus(e -> {
			if (!button.isSelfOrChildHover()) hide();
		});
		list.stopInteractionEventsPropagation();
	}

	void name(Component name) {
		button.setText(name);
	}

	void entries(List<Entry> found) {
		entries = found;
		if (isOpen()) fill();
	}

	List<Entry> entries() {
		return entries;
	}

	void step(int by) {
		Entry open = screen.entry();
		int i = entries.indexOf(open) + by;
		while (i >= 0 && i < entries.size() && entries.get(i).samePart(open)) i += by;
		if (i >= 0 && i < entries.size()) pick(entries.get(i));
	}

	boolean isOpen() {
		return list.getParent() != null;
	}

	void show() {
		UIElement root = getModularUI().ui.rootElement;
		float top = getPositionY() + getSizeHeight() + 1 - root.getPositionY();
		list.layout(l -> l.left(getPositionX() - root.getPositionX()).top(top).width(Math.max(button.getSizeWidth(), 190)).height(root.getSizeHeight() - top - 6));
		root.addChild(list);
		search.setText("", false);
		fill();
		search.focus();
	}

	void hide() {
		if (!isOpen()) return;
		getModularUI().clearFocus();
		if (isOpen()) list.getParent().removeChild(list);
	}

	void pickFirst() {
		if (first != null) pick(first);
	}

	private void pick(Entry entry) {
		hide();
		screen.open(entry);
	}

	private void fill() {
		rows.clearAllScrollViewChildren();
		first = null;
		String group = null;
		for (Entry entry : entries) {
			String text = entry.group().getString() + " " + entry.title().getString() + " " + entry.id() + " " + entry.move();
			if (!List.of(search.getText().toLowerCase(Locale.ROOT).split(" ")).stream().allMatch(text.toLowerCase(Locale.ROOT)::contains)) continue;
			if (first == null) first = entry;
			if (!entry.group().getString().equals(group)) {
				group = entry.group().getString();
				Label header = new Label();
				header.setText(entry.group().copy().withStyle(s -> s.withColor(EditorTheme.current().selected & 0xFFFFFF)));
				rows.addScrollViewChild(header.layout(l -> l.widthPercent(100).height(12).paddingLeft(2)));
			}
			rows.addScrollViewChild(row(entry));
		}
		if (first == null) rows.addScrollViewChild(new Label().setText("ucm.animator.search.nothing"));
	}

	private UIElement row(Entry entry) {
		Label label = new Label();
		label.setText(screen.unsaved(entry) ? Component.translatable("ucm.animator.unsaved.mark", entry.label()) : entry.label());
		IGuiTexture plain = entry.equals(screen.entry()) ? new ColorRectTexture(EditorTheme.current().pickedLane) : IGuiTexture.EMPTY;
		label.style(s -> s.backgroundTexture(plain).tooltips(Component.literal(entry.id().toString())));
		label.addEventListener(UIEvents.MOUSE_ENTER, e -> label.style(s -> s.backgroundTexture(new ColorRectTexture(EditorTheme.current().lane))));
		label.addEventListener(UIEvents.MOUSE_LEAVE, e -> label.style(s -> s.backgroundTexture(plain)));
		label.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			if (e.button == 0) pick(entry);
		});
		return label.layout(l -> l.widthPercent(100).height(12).paddingLeft(entry.phase() == null ? 8 : 18));
	}
}
