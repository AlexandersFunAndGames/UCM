package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorPacks;
import com.alexander.ucm.neoforge.EditorClient;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.function.Consumer;
import java.util.function.Function;

class NewThing extends Dialog {
	private final TextField typed;
	private final Label file = new Label();
	private final Button create = new Button();
	private final Function<String, Component> refused;

	NewThing(String title, String hint, Function<String, Component> refused, Consumer<String> onCreate, UIElement... fields) {
		this(new TextField(), title, hint, refused, onCreate, fields);
	}

	NewThing(TextField typed, String title, String hint, Function<String, Component> refused, Consumer<String> onCreate, UIElement... fields) {
		this.typed = typed.setTextRegexValidator(".{0,64}");
		this.refused = refused;
		setTitle(title);
		overlay.layout(l -> l.width(270));
		Label pack = new Label();
		pack.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false).layout(l -> l.widthPercent(100));
		pack.setText(Component.translatable("ucm.editor.new.pack", PackPicker.name(EditorClient.pack, false)));
		typed.textFieldStyle(s -> s.placeholder(Component.translatable(hint)));
		typed.setTextResponder(text -> check());
		file.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true)).layout(l -> l.widthPercent(100));
		Runnable done = () -> {
			close();
			onCreate.accept(name(typed.getValue()));
		};
		typed.addEventListener(UIEvents.KEY_DOWN, e -> {
			if (e.keyCode == GLFW.GLFW_KEY_ENTER && create.isActive()) done.run();
		});
		create.setText("ucm.editor.new.create").setOnClick(e -> done.run());
		typed.setId("new_name");
		create.setId("new_create");
		addContent(pack);
		for (UIElement field : fields) addContent(field);
		addContent(EditorScreen.field("ucm.editor.new.name", typed));
		addContent(file);
		addButton(create);
		addButton(new Button().setText("ucm.editor.cancel").setOnClick(e -> close()));
		check();
	}

	void suggest(String name) {
		typed.setText(name, true);
	}

	boolean isReady() {
		return create.isActive();
	}

	String name(String typed) {
		return EditorPacks.folder(typed);
	}

	void check() {
		String name = name(typed.getValue());
		Component error = typed.getValue().isBlank() ? Component.empty()
			: name.isEmpty() ? Component.translatable("ucm.editor.pack.bad_name")
			: refused.apply(name);
		file.setText(error != null ? error : Component.translatable("ucm.editor.new.saved_as", name));
		create.setActive(error == null);
	}
}
