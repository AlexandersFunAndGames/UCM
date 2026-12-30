package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorPacks;
import com.alexander.ucm.neoforge.EditorMakePackPayload;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

class NewPack extends Dialog {
	private final Label folder = new Label(), refused = new Label();
	private final Button create = new Button();

	NewPack() {
		setTitle("ucm.editor.pack.new");
		overlay.layout(l -> l.width(220));
		TextField name = new TextField().setTextRegexValidator(".{0,64}");
		name.textFieldStyle(s -> s.placeholder(Component.translatable("ucm.editor.pack.name_hint")));
		name.setTextResponder(text -> {
			showFolder(text);
			refused.setDisplay(false);
			create.setActive(!text.isBlank());
		});
		showFolder("");
		folder.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false).layout(l -> l.widthPercent(100));
		refused.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true)).layout(l -> l.widthPercent(100));
		refused.setDisplay(false);
		Runnable done = () -> {
			create.setActive(false);
			PacketDistributor.sendToServer(new EditorMakePackPayload(name.getValue()));
		};
		create.setText("ucm.editor.pack.create").setOnClick(e -> done.run());
		Asks.enter(name, create, done);
		create.setActive(false);
		setId("new_pack");
		name.setId("pack_name");
		create.setId("pack_create");
		addContent(EditorScreen.field("ucm.editor.new.name", name));
		addContent(folder);
		addContent(refused);
		addButton(create);
		addButton(new Button().setText("ucm.editor.cancel").setOnClick(e -> close()));
	}

	private void showFolder(String name) {
		String folderName = EditorPacks.folder(name);
		folder.setText(folderName.isEmpty() ? Component.empty() : Component.translatable("ucm.editor.pack.folder_preview", folderName));
	}

	void refuse(String message) {
		refused.setText(Component.translatable(message));
		refused.setDisplay(true);
	}
}
