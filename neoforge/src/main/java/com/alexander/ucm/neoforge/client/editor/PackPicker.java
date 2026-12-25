package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.EditorPacks;
import com.alexander.ucm.neoforge.EditorClient;
import com.lowdragmc.lowdraglib2.gui.texture.DynamicTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class PackPicker extends Selector<String> {
	private final PackIcons icons;

	PackPicker(PackIcons icons, Consumer<String> picked) {
		this.icons = icons;
		setCandidateUIProvider(pack -> {
			Label label = new Label();
			label.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false).layout(l -> l.widthPercent(100));
			label.setText(pack == null ? Component.empty() : name(pack, true));
			EditorPacks.Pack listed = EditorClient.packs.stream().filter(each -> each.id().equals(pack)).findFirst().orElse(null);
			if (listed == null || listed.icon() == 0) return label;
			UIElement icon = new UIElement().layout(l -> l.width(10).height(10).flexShrink(0)).style(s -> s.backgroundTexture(DynamicTexture.of(() -> icons.of(listed))));
			return new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(3)).addChildren(icon, label.layout(l -> l.flex(1)));
		});
		setOnValueChanged(pack -> {
			setSelected(EditorClient.pack, false);
			picked.accept(pack);
		});
		selectorStyle(s -> s.maxItemCount(10));
		layout(l -> l.width(160).flexShrink(0));
	}

	@Override
	public String name() {
		return "selector";
	}

	void refresh() {
		icons.refresh();
		List<String> packs = new ArrayList<>(EditorClient.packs.stream().map(EditorPacks.Pack::id).toList());
		if (!packs.contains(EditorClient.pack)) packs.addFirst(EditorClient.pack);
		setCandidates(packs);
		setSelected(EditorClient.pack, false);
		int widest = packs.stream().mapToInt(pack -> Minecraft.getInstance().font.width(name(pack, true))).max().getAsInt();
		int around = EditorClient.packs.stream().anyMatch(pack -> pack.icon() != 0) ? 25 : 12;
		dialog.layout(l -> l.minWidth(Math.min(widest + around, 280)));
	}

	public static Component name(String pack, boolean withFolder) {
		String folder = pack.substring(pack.indexOf('/') + 1);
		String name = EditorClient.packs.stream().filter(listed -> listed.id().equals(pack))
			.map(listed -> plain(listed.name()))
			.filter(listed -> !listed.isEmpty()).findFirst().orElse(folder);
		if (!withFolder || folder.equals(name) || folder.equals(EditorPacks.folder(name))) return Component.literal(name);
		return Component.translatable("ucm.editor.pack.folder", name, folder);
	}

	static String plain(String name) {
		return ChatFormatting.stripFormatting(name).replaceAll("\\s+", " ").trim();
	}

	static boolean isListed(String pack) {
		return EditorClient.packs.stream().anyMatch(listed -> listed.id().equals(pack));
	}

	public static Component message(String key) {
		if (!EditorClient.packGone || !key.equals("ucm.editor.saved") && !key.equals("ucm.editor.pack.gone")) return Component.translatable(key);
		EditorClient.packGone = false;
		return Component.translatable("ucm.editor.pack.gone.now", name(EditorClient.pack, false));
	}

	public static String namespace() {
		return EditorClient.packs.stream().filter(listed -> listed.id().equals(EditorClient.pack))
			.map(EditorPacks.Pack::namespace).findFirst().orElse(EditorFiles.PACK.substring(EditorFiles.PACK.indexOf('/') + 1));
	}
}
