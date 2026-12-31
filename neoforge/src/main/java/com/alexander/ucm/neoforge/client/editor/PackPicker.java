package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.EditorPacks;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.client.editor.anim.Browser;
import com.alexander.ucm.platform.PlatformHelper;
import com.lowdragmc.lowdraglib2.gui.texture.DynamicTexture;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.AlignItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class PackPicker extends Browser {
	private static final String MOD_PACK = "mod/";
	private static final IGuiTexture PACK = Themes.sprite("pack");

	private final EditorScreen screen;
	private final UIElement current = new UIElement();
	// the files of each pack, the way the tree groups them
	private Map<String, List<EditorFiles.File>> files = Map.of();

	PackPicker(EditorScreen screen) {
		super(100, 72, 80, 140);
		this.screen = screen;
		button.layout(l -> l.widthPercent(100).height(14).paddingAll(2).paddingHorizontal(4).gapAll(3));
		button.addChildAt(current.layout(l -> l.width(10).height(10).flexShrink(0)), 0);
		button.addPostIcon(Themes.sprite("arrow_down"));
		layout(l -> l.width(160).flexShrink(0)).addChild(button);
	}

	void refresh() {
		screen.icons.refresh();
		button.setText(name(EditorClient.pack, true));
		IGuiTexture icon = icon(EditorClient.pack);
		current.style(s -> s.backgroundTexture(icon));
		if (open() == this) reload();
	}

	@Override
	protected List<Category> categories() {
		files = EditorClient.files.stream().map(file -> file.in(EditorClient.pack)).collect(Collectors.groupingBy(EditorFiles.File::pack));
		return List.of(new Category(ALL, Component.translatable("ucm.editor.pack.browser.all"), () -> Stream.concat(yours(), others()).toList()),
			new Category("yours", Component.translatable("ucm.editor.pack.browser.yours"), () -> yours().toList()),
			new Category("others", Component.translatable("ucm.editor.pack.browser.others"), () -> others().toList()));
	}

	private Stream<Tile> yours() {
		List<String> packs = new ArrayList<>(EditorClient.packs.stream().map(EditorPacks.Pack::id).toList());
		if (!packs.contains(EditorClient.pack)) packs.addFirst(EditorClient.pack);
		return packs.stream().map(pack -> tile(pack, pack.equals(EditorClient.pack), () -> {
			if (!pack.equals(EditorClient.pack)) screen.packing.switchPack(pack, Component.empty());
		}));
	}

	private Stream<Tile> others() {
		return files.keySet().stream().filter(pack -> !isListed(pack) && !pack.equals(EditorClient.pack))
			.sorted(Comparator.comparing((String pack) -> name(pack, true).getString(), String.CASE_INSENSITIVE_ORDER))
			.map(pack -> tile(pack, false, () -> screen.tree.jump(pack)));
	}

	private Tile tile(String pack, boolean picked, Runnable pick) {
		Component name = name(pack, true);
		EditorPacks.Pack listed = listed(pack);
		Stream<String> namespaces = files.getOrDefault(pack, List.of()).stream().map(file -> file.id().substring(0, file.id().indexOf(':')));
		if (listed != null) namespaces = Stream.concat(Stream.of(listed.namespace()), namespaces);
		String searched = Stream.concat(Stream.of(name.getString(), pack), namespaces.distinct().flatMap(each -> Stream.of(each, PlatformHelper.getInstance().modName(each))))
			.collect(Collectors.joining(" ")).toLowerCase(Locale.ROOT);
		IGuiTexture icon = icon(pack);
		return new Tile(pack, name, lines(pack), searched, picked, () -> picture(icon), pick);
	}

	private List<Component> lines(String pack) {
		EditorPacks.Pack listed = listed(pack);
		int count = listed == null ? files.getOrDefault(pack, List.of()).size() : listed.files();
		Component counted = Component.translatable(count == 1 ? "ucm.editor.start.file" : "ucm.editor.start.files", count);
		if (listed != null) {
			String about = plain(listed.description());
			return about.isEmpty() ? List.of(counted) : List.of(Component.literal(about), counted);
		}
		// no pack made yet
		if (pack.equals(EditorClient.pack)) return List.of();
		return List.of(Component.translatable("ucm.editor.pack.browser.read_only"), counted);
	}

	private IGuiTexture icon(String pack) {
		EditorPacks.Pack listed = listed(pack);
		return listed == null || listed.icon() == 0 ? PACK : DynamicTexture.of(() -> screen.icons.of(listed));
	}

	private static UIElement picture(IGuiTexture shown) {
		UIElement image = new UIElement().layout(l -> l.width(32).height(32).flexShrink(0)).style(s -> s.backgroundTexture(shown));
		image.setAllowHitTest(false);
		return new UIElement().layout(l -> l.alignItems(AlignItems.CENTER).justifyContent(AlignContent.CENTER)).addChild(image);
	}

	@Nullable
	private static EditorPacks.Pack listed(String pack) {
		return EditorClient.packs.stream().filter(listed -> listed.id().equals(pack)).findFirst().orElse(null);
	}

	public static Component name(String pack, boolean withFolder) {
		if (pack.startsWith(MOD_PACK) || pack.equals("vanilla")) return modPack(pack);
		String folder = pack.substring(pack.indexOf('/') + 1);
		String name = EditorClient.packs.stream().filter(listed -> listed.id().equals(pack))
			.map(listed -> plain(listed.name()))
			.filter(listed -> !listed.isEmpty()).findFirst().orElse(folder);
		if (!withFolder || folder.equals(name) || folder.equals(EditorPacks.folder(name))) return Component.literal(name);
		return Component.translatable("ucm.editor.pack.folder", name, folder);
	}

	// mod/<id>, mod/<id>,<id> for a jar with several, or mod/<id>:<path> for an extra pack a mod adds
	private static Component modPack(String pack) {
		String from = pack.equals("vanilla") ? "minecraft" : pack.substring(MOD_PACK.length());
		int colon = from.indexOf(':');
		String mods = Stream.of((colon < 0 ? from : from.substring(0, colon)).split(",")).map(PlatformHelper.getInstance()::modName).collect(Collectors.joining(", "));
		return colon < 0 ? Component.literal(mods) : Component.translatable("ucm.editor.pack.folder", mods, from.substring(colon + 1));
	}

	static String plain(String name) {
		return ChatFormatting.stripFormatting(name).replaceAll("\\s+", " ").trim();
	}

	static boolean isListed(String pack) {
		return EditorClient.packs.stream().anyMatch(listed -> listed.id().equals(pack));
	}

	public static Component message(String key, Object... args) {
		if (!EditorClient.packGone || !key.equals("ucm.editor.saved") && !key.equals("ucm.editor.pack.gone")) return Component.translatable(key, args);
		EditorClient.packGone = false;
		return Component.translatable("ucm.editor.pack.gone.now", name(EditorClient.pack, false));
	}

	public static String namespace() {
		return EditorClient.packs.stream().filter(listed -> listed.id().equals(EditorClient.pack))
			.map(EditorPacks.Pack::namespace).findFirst().orElse(EditorFiles.PACK.substring(EditorFiles.PACK.indexOf('/') + 1));
	}
}
