package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.neoforge.EditorClient;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Menu;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.joml.Vector2f;

final class PackMenu {
	static void open(EditorScreen screen, UIElement button) {
		String pack = EditorClient.pack;
		boolean listed = EditorClient.isListed(EditorClient.packs);
		boolean light = EditorTheme.current() == EditorTheme.LIGHT;
		ChatFormatting off = light ? ChatFormatting.GRAY : ChatFormatting.DARK_GRAY;
		ChatFormatting red = light ? ChatFormatting.DARK_RED : ChatFormatting.RED;
		Component name = PackPicker.name(pack, false);
		MutableComponent export = Component.translatable("ucm.editor.zip.export", name);
		if (!listed) export.withStyle(off);
		MutableComponent settings = Component.translatable("ucm.editor.pack.settings");
		if (!listed) settings.withStyle(off);
		Component delete = Component.translatable("ucm.editor.pack.delete", name).withStyle(listed ? red : off);
		TreeBuilder.Menu items = TreeBuilder.Menu.start()
			.leaf("ucm.editor.pack.new", () -> screen.packing.newPack(() -> {}))
			.leaf("ucm.editor.zip.import", screen.zips::choose)
			.leaf(export, listed ? () -> screen.zips.export(pack) : null)
			.leaf(settings, listed ? () -> screen.packing.packSettings(pack) : null)
			.crossLine()
			.leaf(delete, listed ? () -> StartPage.deletePack(screen, pack) : null);
		UIElement root = button.getModularUI().ui.rootElement;
		Vector2f below = new Vector2f(button.getPositionX(), button.getPositionY() + button.getSizeHeight());
		Vector2f at = root.worldToLocalLayoutOffset(button.localToWorld(below));
		int widest = Math.max(Minecraft.getInstance().font.width(export), Minecraft.getInstance().font.width(delete));
		root.addChild(new Menu<>(items.build(), TreeBuilder.Menu::uiProvider)
			.setHoverTextureProvider(item -> item.getContent() == null ? IGuiTexture.EMPTY : Themes.menuHover(item))
			.setOnNodeClicked(item -> {
				if (item.getContent() != null) BlockView.later(item.getContent());
			})
			.layout(l -> l.left(at.x).top(at.y).width(Math.clamp(widest + 20, 120, 280))));
	}

	private PackMenu() {
	}
}
