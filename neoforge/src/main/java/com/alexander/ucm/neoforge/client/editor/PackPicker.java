package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.EditorPacks;
import com.alexander.ucm.neoforge.EditorClient;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class PackPicker extends Selector<String> {
	PackPicker(Consumer<String> picked) {
		setCandidateUIProvider(pack -> {
			Label label = new Label();
			label.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false).layout(l -> l.widthPercent(100));
			label.setText(pack == null ? Component.empty() : name(pack, true));
			return label;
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
		List<String> packs = new ArrayList<>(EditorClient.packs.stream().map(EditorPacks.Pack::id).toList());
		if (!packs.contains(EditorClient.pack)) packs.addFirst(EditorClient.pack);
		setCandidates(packs);
		setSelected(EditorClient.pack, false);
		int widest = packs.stream().mapToInt(pack -> Minecraft.getInstance().font.width(name(pack, true))).max().getAsInt();
		dialog.layout(l -> l.minWidth(Math.min(widest + 12, 280)));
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
