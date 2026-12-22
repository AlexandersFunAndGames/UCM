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
	private static final String NEW = "new", IMPORT = "import", EXPORT = "export";

	PackPicker(Consumer<String> picked, Runnable make, PackZips zips) {
		setCandidateUIProvider(pack -> {
			Label label = new Label();
			label.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false).layout(l -> l.widthPercent(100));
			label.setText(switch (pack == null ? NEW : pack) {
				case NEW -> Component.translatable("ucm.editor.pack.add");
				case IMPORT -> Component.translatable("ucm.editor.zip.import");
				case EXPORT -> Component.translatable("ucm.editor.zip.export", name(EditorClient.pack, false));
				default -> name(pack, true);
			});
			if (NEW.equals(pack)) label.layout(l -> l.marginTop(5));
			return label;
		});
		setOnValueChanged(pack -> {
			setSelected(EditorClient.pack, false);
			switch (pack) {
				case NEW -> make.run();
				case IMPORT -> Minecraft.getInstance().execute(zips::choose);
				case EXPORT -> zips.export(EditorClient.pack);
				default -> picked.accept(pack);
			}
		});
		selectorStyle(s -> s.maxItemCount(10));
		layout(l -> l.width(160).flexShrink(0));
	}

	void refresh() {
		List<String> packs = new ArrayList<>(EditorClient.packs.stream().map(EditorPacks.Pack::id).toList());
		boolean listed = packs.contains(EditorClient.pack);
		if (!listed) packs.addFirst(EditorClient.pack);
		packs.add(NEW);
		packs.add(IMPORT);
		if (listed) packs.add(EXPORT);
		setCandidates(packs);
		setSelected(EditorClient.pack, false);
	}

	public static Component name(String pack, boolean withFolder) {
		String folder = pack.substring(pack.indexOf('/') + 1);
		String name = EditorClient.packs.stream().filter(listed -> listed.id().equals(pack))
			.map(listed -> ChatFormatting.stripFormatting(listed.name()).replaceAll("\\s+", " ").trim())
			.filter(listed -> !listed.isEmpty()).findFirst().orElse(folder);
		if (!withFolder || folder.equals(name) || folder.equals(EditorPacks.folder(name))) return Component.literal(name);
		return Component.translatable("ucm.editor.pack.folder", name, folder);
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
