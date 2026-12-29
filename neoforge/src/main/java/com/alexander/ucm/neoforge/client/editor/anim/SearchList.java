package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.data.Vertical;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;

public abstract class SearchList extends Popup {
	protected static final int MOST = 60;
	protected final TextField search = new TextField();
	private final ScrollerView rows = new ScrollerView();
	protected float listWidth = 190;
	@Nullable
	private Runnable firstPick;
	private List<String> words = List.of();

	protected SearchList() {
		AnimationScreen.roll(button);
		search.textFieldStyle(s -> s.placeholder(Component.translatable("ucm.animator.search")));
		search.setTextResponder(text -> refill());
		search.layout(l -> l.widthPercent(100).height(16));
		rows.layout(l -> l.widthPercent(100).flex(1));
		list.addChildren(search, rows);
		// the opener toggles by itself, hiding first would reopen it
		list.setEnforceFocus(e -> {
			if (!onOpener()) hide();
		});
	}

	protected boolean onOpener() {
		return button.isSelfOrChildHover();
	}

	protected UIElement anchor() {
		return this;
	}

	protected int hover() {
		return EditorTheme.current().lane;
	}

	protected abstract void fill();

	void name(Component name) {
		button.setText(name);
	}

	@Override
	public void show() {
		super.show();
		search.setText("", false);
		refill();
		search.focus();
	}

	@Override
	protected void place() {
		UIElement root = getModularUI().ui.rootElement;
		UIElement at = anchor();
		float y = at.getPositionY() - root.getPositionY(), below = y + at.getSizeHeight() + 1;
		float width = Math.min(Math.max(button.getSizeWidth(), listWidth), root.getSizeWidth() - 12);
		boolean up = root.getSizeHeight() - below < 100 && y > root.getSizeHeight() - below;
		float top = up ? 6 : below, bottom = up ? root.getSizeHeight() - y + 1 : 6;
		float left = Math.min(at.getPositionX() - root.getPositionX(), root.getSizeWidth() - width - 6);
		list.layout(l -> l.left(left).top(top).bottom(bottom).width(width));
	}

	@Override
	public boolean pressed(int key) {
		if (key != GLFW.GLFW_KEY_ENTER) return super.pressed(key);
		if (firstPick != null) {
			hide();
			firstPick.run();
		}
		return true;
	}

	protected void refill() {
		rows.clearAllScrollViewChildren();
		firstPick = null;
		words = List.of(search.getText().toLowerCase(Locale.ROOT).split(" "));
		fill();
		if (firstPick == null) note("ucm.animator.search.nothing");
	}

	protected void note(String text) {
		Label note = new Label();
		note.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
		note.setText(text);
		rows.addScrollViewChild(note.layout(l -> l.widthPercent(100)));
	}

	protected boolean matches(String text) {
		return matchesLower(text.toLowerCase(Locale.ROOT));
	}

	protected boolean matchesLower(String text) {
		return words.stream().allMatch(text::contains);
	}

	protected void header(Component name) {
		Label header = new Label();
		header.setText(name.copy().withStyle(s -> s.withColor(EditorTheme.current().selected & 0xFFFFFF)));
		rows.addScrollViewChild(header.layout(l -> l.widthPercent(100).height(12).paddingLeft(2).marginTop(firstPick == null ? 0 : 5)));
	}

	protected UIElement row(Component name, String id, boolean open, int indent, Runnable pick) {
		if (firstPick == null) firstPick = pick;
		Label label = new Label();
		label.setText(name);
		label.textStyle(s -> s.textAlignVertical(Vertical.CENTER).textWrap(TextWrap.HOVER_ROLL));
		label.setOverflowVisible(false);
		label.style(s -> s.backgroundTexture(open ? Themes.picked() : IGuiTexture.EMPTY).tooltips(Component.literal(id)));
		if (!open) {
			label.addEventListener(UIEvents.MOUSE_ENTER, e -> label.style(s -> s.backgroundTexture(new ColorRectTexture(hover()))));
			label.addEventListener(UIEvents.MOUSE_LEAVE, e -> label.style(s -> s.backgroundTexture(IGuiTexture.EMPTY)));
		}
		label.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			if (e.button != 0) return;
			hide();
			pick.run();
		});
		UIElement row = new UIElement().layout(l -> l.widthPercent(100).height(12).flexDirection(FlexDirection.ROW))
			.addChildren(label.layout(l -> l.flex(1).heightPercent(100).paddingLeft(indent)));
		rows.addScrollViewChild(row);
		return row;
	}
}
