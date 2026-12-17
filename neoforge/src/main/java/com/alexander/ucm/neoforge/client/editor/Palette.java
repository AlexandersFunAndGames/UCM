package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.model.Block;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.utils.UIElementProvider;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Locale;
import java.util.Map;

class Palette extends UIElement {
	private final BlockView view;
	private final Map<String, List<ResourceLocation>> groups = Block.palette();
	private final ScrollerView entries = new ScrollerView();
	private String category;
	private String search = "";

	Palette(BlockView view) {
		this.view = view;
		category = groups.keySet().iterator().next();

		Selector<String> categories = new Selector<String>().setCandidates(List.copyOf(groups.keySet())).setSelected(category, false);
		categories.setCandidateUIProvider(UIElementProvider.text(c -> Component.translatableWithFallback("ucm.editor.category." + c, c)));
		categories.setOnValueChanged(picked -> {
			category = picked;
			fill();
		});
		TextField find = new TextField();
		find.textFieldStyle(s -> s.placeholder(Component.translatable("ucm.editor.palette.search")));
		find.setTextResponder(text -> {
			search = text.toLowerCase(Locale.ROOT);
			fill();
		});
		entries.layout(l -> l.flex(1));
		layout(l -> l.width(120).gapAll(2)).addChildren(categories, find, entries);

		addEventListener(UIEvents.DRAG_PERFORM, e -> {
			if (e.dragHandler.draggingObject instanceof BlockView.Drag drag && drag.from() != null) view.remove(drag.from());
		});
		fill();
	}

	private void fill() {
		entries.clearAllScrollViewChildren();
		for (Map.Entry<String, List<ResourceLocation>> group : groups.entrySet()) {
			if (search.isEmpty() && !group.getKey().equals(category)) continue;
			for (ResourceLocation id : group.getValue()) {
				Component name = BlockView.name(id);
				if (search.isEmpty() || name.getString().toLowerCase(Locale.ROOT).contains(search)) entries.addScrollViewChild(entry(id, name, group.getKey()));
			}
		}
	}

	private UIElement entry(ResourceLocation id, Component name, String group) {
		Label label = BlockView.white(name);
		label.textStyle(s -> s.adaptiveWidth(false));
		label.layout(l -> l.paddingHorizontal(4).paddingVertical(3));
		label.style(s -> s.background(BlockView.sprite(0, 2, BlockView.color(group))));
		String desc = "ucm.node." + id.getNamespace() + "." + id.getPath() + ".desc";
		if (Language.getInstance().has(desc)) label.style(s -> s.tooltips(Component.translatable(desc)));
		label.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			if (e.button != 0 || !view.editable()) return;
			Block block = Block.create(id);
			label.startDrag(new BlockView.Drag(block, null), view.dragTexture(block)).setDragTexture(4, 4, 90, 14);
		});
		return label;
	}
}
