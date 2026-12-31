package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.client.EditorKeys;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Menu;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector2f;

public final class FileMenu {
	static boolean changes(EditorFiles.File file) {
		return file.editable() && EditorFiles.isScript(ResourceLocation.parse(file.id()));
	}

	static boolean deletes(EditorFiles.File file) {
		return changes(file) || file.editable() && ResourceLocation.parse(file.id()).getPath().startsWith("animations/");
	}

	static void file(EditorScreen screen, UIEvent e, EditorFiles.File file) {
		String id = file.id();
		TreeBuilder.Menu menu = TreeBuilder.Menu.start();
		if (EditorFiles.isScript(ResourceLocation.parse(id))) {
			if (changes(file)) {
				menu.leaf(Component.translatable("ucm.editor.file.rename", EditorKeys.name(EditorKeys.RENAME)), () -> screen.fileOps.rename(id));
				Component duplicate = file.pack().equals(EditorClient.pack) ? Component.translatable("ucm.editor.file.duplicate")
					: Component.translatable("ucm.editor.file.duplicate.to", PackPicker.name(EditorClient.pack, false));
				menu.leaf(duplicate, () -> screen.fileOps.duplicate(id));
			} else {
				Component copy = Component.translatable("ucm.editor.copy_to_pack", PackPicker.name(EditorClient.pack, false));
				menu.leaf(copy, () -> screen.copyToPack(id));
			}
		}
		if (deletes(file)) menu.leaf("ucm.editor.file.delete", () -> screen.fileOps.delete(id));
		menu.leaf("ucm.editor.file.copy_id", () -> {
			Minecraft.getInstance().keyboardHandler.setClipboard(id);
			screen.say(Component.translatable("ucm.editor.sounds.copied", id));
		});
		open(screen.getModularUI(), e, menu);
	}

	static void folder(EditorScreen screen, UIEvent e, String folder) {
		if (!NewKinds.FOLDERS.contains(folder)) return;
		open(screen.getModularUI(), e, TreeBuilder.Menu.start().leaf("ucm.editor.new", () -> screen.newFile(folder)));
	}

	public static void open(ModularUI ui, UIEvent e, TreeBuilder.Menu menu) {
		UIElement root = ui.ui.rootElement;
		Vector2f at = root.worldToLocalLayoutOffset(new Vector2f(e.x, e.y));
		root.addChild(new Menu<>(menu.build(), TreeBuilder.Menu::uiProvider)
			.setHoverTextureProvider(Themes::menuHover)
			.setOnNodeClicked(node -> {
				if (node.isLeaf() && node.getContent() != null) BlockView.later(node.getContent());
			})
			.layout(l -> l.left(at.x).top(at.y)));
	}

	private FileMenu() {
	}
}
