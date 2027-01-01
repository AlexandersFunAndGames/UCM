package com.alexander.ucm.neoforge.client.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Map;

class LangForm {
	private final BlockView view;

	LangForm(BlockView view) {
		this.view = view;
	}

	UIElement form() {
		UIElement form = new UIElement().layout(l -> l.gapAll(2).paddingVertical(2))
			.addChildren(Themes.wrapped(Component.translatable("ucm.editor.lang.about")), Assets.note());
		Map<String, JsonElement> texts = view.file.header();
		int index = 0;
		for (Map.Entry<String, JsonElement> text : texts.entrySet()) form.addChild(row(index++, text.getKey(), text.getValue()));
		if (!view.editable()) {
			if (texts.isEmpty()) form.addChild(BlockView.plain(Component.translatable("ucm.editor.lang.none")));
			return form;
		}
		Button add = new Button().setText("ucm.editor.lang.add").addPreIcon(Themes.ADD);
		add.setId("lang_add");
		add.setOnClick(e -> {
			view.flush();
			BlockView.later(this::add);
		});
		return form.addChild(BlockView.row().layout(l -> l.marginTop(4)).addChild(add));
	}

	private void add() {
		String base = view.schema.file().getNamespace() + ".text", free = base;
		for (int i = 2; view.file.header().containsKey(free); i++) free = base + "_" + i;
		String key = free;
		view.file.setHeader(key, new JsonPrimitive(""));
		view.edited(true);
		BlockView.later(() -> {
			if (!(view.fields.get("key " + key) instanceof TextField field)) return;
			field.focus();
			field.setSelection(0, field.getRawText().length());
		});
	}

	private String keyAt(int index) {
		return List.copyOf(view.file.header().keySet()).get(index);
	}

	private UIElement row(int index, String key, JsonElement text) {
		TextField name = new TextField();
		name.textFieldStyle(s -> s.placeholder(Component.translatable("ucm.editor.lang.key")));
		name.layout(l -> l.flex(1).minWidth(100));
		view.commitOn(name, key, typed -> {
			if (!rename(index, typed)) name.setText(keyAt(index), false);
		});
		view.fields.put("key " + key, name);
		UIElement row = BlockView.row().addChildren(name, text(index, key, text));
		if (view.editable()) row.addChild(view.button(Themes.REMOVE, "ucm.editor.lang.remove", () -> {
			view.file.clearHeader(keyAt(index));
			view.edited(true);
		}));
		return row;
	}

	private UIElement text(int index, String key, JsonElement text) {
		if (!(text instanceof JsonPrimitive p && p.isString())) {
			view.removers.put(key, () -> view.file.clearHeader(key));
			UIElement raw = view.raw(key, text);
			view.fields.put(key, raw);
			return raw;
		}
		TextField field = new TextField();
		field.textFieldStyle(s -> s.placeholder(Component.translatable("ucm.editor.lang.text")));
		field.layout(l -> l.flex(2).minWidth(140));
		view.commitOn(field, p.getAsString(), typed -> view.file.setHeader(keyAt(index), new JsonPrimitive(typed)));
		view.fields.put(key, field);
		return field;
	}

	private boolean rename(int index, String to) {
		String from = keyAt(index);
		if (to.equals(from)) return true;
		if (to.isEmpty()) return false;
		if (view.file.header().containsKey(to)) {
			view.say(Component.translatable("ucm.editor.lang.taken", to));
			return false;
		}
		view.file.renameHeader(from, to);
		view.renamed(from, to);
		return true;
	}
}
