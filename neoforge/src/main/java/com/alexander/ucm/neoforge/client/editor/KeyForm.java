package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.neoforge.client.PackKeys;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.Map;

class KeyForm {
	private final BlockView view;
	private final Header header;
	private final Map<String, JsonElement> values;

	KeyForm(BlockView view) {
		this.view = view;
		header = new Header(view);
		values = view.file.header();
	}

	UIElement form() {
		UIElement form = new UIElement().layout(l -> l.gapAll(4).paddingVertical(2));
		form.addChild(Header.row("keys", "name", header.field("name", values.get("name"), ".*")));
		form.addChild(Header.row("keys", "default", button(values.get("default"))));
		return form;
	}

	private UIElement button(@Nullable JsonElement value) {
		if (value != null && !(value instanceof JsonPrimitive)) return view.raw("default", value);
		InputConstants.Key bound = value == null ? InputConstants.UNKNOWN : PackKeys.button(value.getAsString());
		Component shown = bound.equals(InputConstants.UNKNOWN) ? Component.translatable("ucm.editor.keys.unbound") : bound.getDisplayName();
		Button pick = new Button();
		pick.setText(shown).layout(l -> l.width(110));
		pick.setActive(view.editable());
		pick.setOnClick(e -> {
			view.flush();
			pick.setText(Component.translatable("ucm.editor.keys.press"));
			view.listening = key -> {
				if (key == null) pick.setText(shown);
				else {
					view.file.setHeader("default", new JsonPrimitive(key.getName()));
					view.edited(true);
				}
			};
		});
		view.fields.put("default", pick);
		Button unbind = new Button().setText("ucm.editor.keys.unbind");
		unbind.setActive(view.editable() && value != null);
		unbind.setOnClick(e -> {
			view.flush();
			view.file.clear("default");
			view.edited(true);
		});
		return BlockView.row().layout(l -> l.gapAll(4)).addChildren(pick, unbind);
	}
}
