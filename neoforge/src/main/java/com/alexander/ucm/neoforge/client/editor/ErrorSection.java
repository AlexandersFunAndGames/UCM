package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.script.compile.LoadError;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.texture.DynamicTexture;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollerMode;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.AlignItems;
import net.minecraft.network.chat.Component;

import java.util.List;

class ErrorSection extends UIElement {
	private final EditorScreen screen;
	private final UIElement arrow = new UIElement();
	private final Label count = new Label();
	private final ScrollerView list = new ScrollerView();
	private boolean open, any;

	ErrorSection(EditorScreen screen) {
		this.screen = screen;
		IGuiTexture tint = new ColorRectTexture(0x30FFFFFF);
		Button header = new Button().noText().buttonStyle(s -> s.baseTexture(IGuiTexture.EMPTY).hoverTexture(tint).pressedTexture(tint));
		header.setOnClick(e -> {
			if (!any) return;
			open = !open;
			list.setDisplay(open);
		});
		header.setId("errors");
		arrow.layout(l -> l.width(10).height(10)).style(s -> s.backgroundTexture(DynamicTexture.of(() -> open ? Themes.UP : Themes.DOWN)));
		count.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false).layout(l -> l.flex(1));
		header.layout(l -> l.widthPercent(100).paddingHorizontal(3).gapAll(4).alignItems(AlignItems.CENTER)).addChildren(arrow, count);

		list.scrollerStyle(s -> s.adaptiveHeight(true).mode(ScrollerMode.VERTICAL)).layout(l -> l.widthPercent(100).flexShrink(1).minHeight(0));
		list.viewContainer.layout(l -> l.gapAll(3));
		list.setDisplay(false);
		layout(l -> l.widthPercent(100).maxHeightPercent(40).flexShrink(0).gapAll(2));
		addChildren(header, list);
	}

	void show(List<LoadError> errors, List<LoadError> failures) {
		int total = errors.size() + failures.size();
		any = total > 0;
		arrow.setVisible(any);
		count.setText(any ? Component.translatable("ucm.editor.errors.count", total).withColor(EditorTheme.current().errorText())
			: Component.translatable("ucm.editor.errors.none"));
		list.setDisplay(open && any);
		list.clearAllScrollViewChildren();
		for (LoadError error : errors) addRow(error, screen.describe(error));
		for (LoadError failure : failures) addRow(failure, Component.translatable("ucm.editor.errors.running", screen.describe(failure)));
	}

	private void addRow(LoadError error, Component text) {
		Label row = new Label();
		row.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true)).layout(l -> l.widthPercent(100));
		row.setText(text);
		row.addEventListener(UIEvents.CLICK, e -> screen.goTo(error));
		list.addScrollViewChild(row);
	}
}
