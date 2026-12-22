package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.data.Vertical;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;

abstract class SearchList extends UIElement {
	protected static final int MOST = 60;
	@Nullable
	private static SearchList open;

	protected final Button button = new Button();
	protected final UIElement list = new UIElement();
	protected final TextField search = new TextField();
	private final ScrollerView rows = new ScrollerView();
	@Nullable
	private Runnable first;

	SearchList() {
		open = null;
		button.setOnClick(e -> {
			if (isOpen()) hide();
			else show();
		});
		button.textStyle(s -> s.adaptiveWidth(false).textWrap(TextWrap.HOVER_ROLL));
		button.text.layout(l -> l.flex(1)).setOverflowVisible(false);
		search.textFieldStyle(s -> s.placeholder(Component.translatable("ucm.animator.search")));
		search.setTextResponder(text -> refill());
		search.layout(l -> l.widthPercent(100).height(16));
		rows.layout(l -> l.widthPercent(100).flex(1));
		list.addClass("__selector_dialog__");
		list.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).gapAll(3).paddingAll(3)).style(s -> s.zIndex(2));
		list.addChildren(search, rows);
		list.setEnforceFocus(e -> {
			if (!button.isSelfOrChildHover()) hide();
		});
		list.stopInteractionEventsPropagation();
	}

	protected abstract void fill();

	void name(Component name) {
		button.setText(name);
	}

	boolean isOpen() {
		return list.getParent() != null;
	}

	@Nullable
	static SearchList open() {
		return open;
	}

	void show() {
		open = this;
		place();
		getModularUI().ui.rootElement.addChild(list);
		search.setText("", false);
		refill();
		search.focus();
	}

	private void place() {
		UIElement root = getModularUI().ui.rootElement;
		float y = getPositionY() - root.getPositionY(), below = y + getSizeHeight() + 1, width = Math.max(button.getSizeWidth(), 190);
		boolean up = root.getSizeHeight() - below < 100 && y > root.getSizeHeight() - below;
		float top = up ? 6 : below, bottom = up ? root.getSizeHeight() - y + 1 : 6;
		float left = Math.min(getPositionX() - root.getPositionX(), root.getSizeWidth() - width - 6);
		list.layout(l -> l.left(left).top(top).bottom(bottom).width(width));
	}

	@Override
	public void screenTick() {
		super.screenTick();
		if (isOpen()) place();
	}

	void hide() {
		if (!isOpen()) return;
		getModularUI().clearFocus();
		if (isOpen()) list.getParent().removeChild(list);
		if (open == this) open = null;
	}

	void pickFirst() {
		if (first == null) return;
		hide();
		first.run();
	}

	protected void refill() {
		rows.clearAllScrollViewChildren();
		first = null;
		fill();
		if (first == null) note("ucm.animator.search.nothing");
	}

	protected void note(String text) {
		Label note = new Label();
		note.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
		note.setText(text);
		rows.addScrollViewChild(note.layout(l -> l.widthPercent(100)));
	}

	protected boolean matches(String text) {
		return List.of(search.getText().toLowerCase(Locale.ROOT).split(" ")).stream().allMatch(text.toLowerCase(Locale.ROOT)::contains);
	}

	protected void header(Component name) {
		Label header = new Label();
		header.setText(name.copy().withStyle(s -> s.withColor(EditorTheme.current().selected & 0xFFFFFF)));
		rows.addScrollViewChild(header.layout(l -> l.widthPercent(100).height(12).paddingLeft(2).marginTop(first == null ? 0 : 5)));
	}

	protected void row(Component name, String id, boolean open, int indent, Runnable pick) {
		if (first == null) first = pick;
		Label label = new Label();
		label.setText(name);
		label.textStyle(s -> s.textAlignVertical(Vertical.CENTER));
		label.style(s -> s.backgroundTexture(open ? Themes.picked() : IGuiTexture.EMPTY).tooltips(Component.literal(id)));
		if (!open) {
			label.addEventListener(UIEvents.MOUSE_ENTER, e -> label.style(s -> s.backgroundTexture(new ColorRectTexture(EditorTheme.current().lane))));
			label.addEventListener(UIEvents.MOUSE_LEAVE, e -> label.style(s -> s.backgroundTexture(IGuiTexture.EMPTY)));
		}
		label.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			if (e.button != 0) return;
			hide();
			pick.run();
		});
		rows.addScrollViewChild(label.layout(l -> l.widthPercent(100).height(12).paddingLeft(indent)));
	}
}
