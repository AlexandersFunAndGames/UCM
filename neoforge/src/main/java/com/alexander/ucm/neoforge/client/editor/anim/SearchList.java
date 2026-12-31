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
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;

public abstract class SearchList extends SearchPopup {
	protected final ScrollerView rows = new ScrollerView();
	protected float listWidth = 190;
	@Nullable
	private Runnable firstPick;

	protected SearchList() {
		rows.layout(l -> l.widthPercent(100).flex(1));
		list.addChild(rows);
	}

	protected UIElement anchor() {
		return this;
	}

	protected abstract void fill();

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

	@Override
	protected void refill() {
		rows.clearAllScrollViewChildren();
		firstPick = null;
		split();
		fill();
		if (firstPick == null) note("ucm.animator.search.nothing");
	}

	protected void note(String text) {
		Label note = new Label();
		note.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
		note.setText(text);
		rows.addScrollViewChild(note.layout(l -> l.widthPercent(100)));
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
