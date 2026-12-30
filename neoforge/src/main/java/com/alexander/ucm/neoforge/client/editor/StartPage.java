package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.EditorPacks;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.EditorDeletePackPayload;
import com.alexander.ucm.neoforge.client.editor.anim.StartAnimator;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

class StartPage extends ScrollerView {
	private static final int RECENT = 8;
	private static final Set<String> ANIMATED = Set.of("animations");

	private final EditorScreen screen;
	private final Label pack = new Label(), count = new Label(), keys = new Label();
	private final Button export = new Button(), settings = new Button(), delete = new Button();
	private final UIElement recent = new UIElement();

	StartPage(EditorScreen screen) {
		this.screen = screen;
		layout(l -> l.flex(1).heightPercent(100));
		pack.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false).layout(l -> l.widthPercent(100));
		count.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true)).layout(l -> l.widthPercent(100));
		UIElement name = new UIElement().layout(l -> l.flex(1).minWidth(100).gapAll(2)).addChildren(pack, count);
		export.setText("ucm.editor.start.export").setOnClick(e -> screen.zips.export(EditorClient.pack));
		settings.setText("ucm.editor.pack.settings").setOnClick(e -> screen.packing.packSettings(EditorClient.pack)).layout(l -> l.marginRight(8));
		delete.setText("ucm.editor.start.delete").setOnClick(e -> deletePack(screen, EditorClient.pack));
		UIElement buttons = new UIElement().layout(l -> l.maxWidthPercent(100).flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).gapAll(4));
		buttons.addChildren(
			new Button().setText("ucm.editor.pack.new").setOnClick(e -> screen.packing.newPack(() -> {})),
			new Button().setText("ucm.editor.zip.confirm").setOnClick(e -> BlockView.later(screen.zips::choose)),
			export,
			settings,
			delete);
		recent.layout(l -> l.widthPercent(100).gapAll(2));
		keys.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
		UIElement top = new UIElement()
			.layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignItems(AlignItems.STRETCH).gapAll(4))
			.addChildren(name, buttons);
		addScrollViewChild(new UIElement().layout(l -> l.widthPercent(100).paddingAll(3).gapAll(4)).addChildren(
			top,
			keys.layout(l -> l.widthPercent(100).marginTop(4)),
			recent.layout(l -> l.marginTop(8))));
	}

	static void deletePack(EditorScreen screen, String pack) {
		EditorPacks.Pack listed = EditorClient.packs.stream().filter(each -> each.id().equals(pack)).findFirst().orElse(null);
		if (listed == null || screen.zips.unsaved(pack)) {
			screen.say(Component.translatable(listed == null ? "ucm.editor.zip.pack_gone" : "ucm.editor.pack.delete.save_first"));
			return;
		}
		int files = listed.files();
		String asked = "ucm.editor.pack.delete.confirm" + (files == 0 ? ".empty" : files == 1 ? ".one" : "");
		screen.show(Asks.confirm(Component.translatable(asked, PackPicker.name(pack, true), files), "ucm.editor.delete", () -> {
			screen.say(Component.translatable("ucm.editor.pack.deleting", PackPicker.name(pack, false)));
			PacketDistributor.sendToServer(new EditorDeletePackPayload(pack));
		}));
	}

	@Override
	public String name() {
		return "scroller-view";
	}

	void refresh() {
		boolean none = !EditorClient.isListed(EditorClient.packs);
		List<EditorFiles.File> files = EditorClient.files.stream()
			.map(file -> file.in(EditorClient.pack))
			.filter(file -> file.pack().equals(EditorClient.pack))
			.sorted(Comparator.comparingLong(EditorFiles.File::changed).reversed()).toList();
		pack.setText(none ? Component.translatable("ucm.editor.start.no_pack") : PackPicker.name(EditorClient.pack, false));
		String filesKey = files.size() == 1 ? "ucm.editor.start.file" : "ucm.editor.start.files";
		count.setText(none ? Component.translatable("ucm.editor.start.no_pack.about") : Component.translatable(filesKey, files.size()));
		export.setActive(!none);
		settings.setActive(!none);
		delete.setActive(!none);
		boolean unbound = EditorClient.EDITOR_KEY.isUnbound() || EditorClient.ANIMATIONS_KEY.isUnbound();
		String keysKey = unbound ? "ucm.editor.start.keys.unbound" : "ucm.editor.start.keys";
		keys.setText(Component.translatable(keysKey, key(EditorClient.EDITOR_KEY), key(EditorClient.ANIMATIONS_KEY)));
		recent.clearAllChildren();
		if (files.isEmpty()) return;
		recent.addChild(new Label().setText("ucm.editor.start.recent"));
		files.stream().limit(RECENT).forEach(file -> recent.addChild(recent(file)));
	}

	private static Component key(KeyMapping key) {
		return key.isUnbound() ? Component.translatable("ucm.editor.start.keys.none") : key.getTranslatedKeyMessage();
	}

	private Button recent(EditorFiles.File file) {
		ResourceLocation id = ResourceLocation.parse(file.id());
		String folder = id.getPath().substring(0, Math.max(id.getPath().indexOf('/'), 0));
		Component path = FileLabels.name(id.getPath());
		Label name = new Label(), kind = new Label();
		name.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false).layout(l -> l.flex(1));
		name.setText(file.errors() > 0 ? Component.translatable("ucm.editor.file.errors", path, file.errors()) : path);
		kind.textStyle(s -> s.adaptiveWidth(true));
		kind.setText(Component.translatableWithFallback("ucm.editor.start.kind." + folder, folder).withColor(EditorTheme.current().kinds.of(folder)));
		Button row = new Button().noText();
		row.setId("recent_" + folder);
		row.layout(l -> l.widthPercent(100).paddingHorizontal(5).gapAll(4).alignItems(AlignItems.CENTER));
		row.addChildren(name, kind).style(s -> s.tooltips(Component.literal(file.id())));
		row.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			if (e.button == 1) FileMenu.file(screen, e, file);
		});
		return row.setOnClick(e -> {
			if (ANIMATED.contains(folder)) screen.leave(() -> StartAnimator.file(id));
			else screen.load(file.id());
		});
	}
}
