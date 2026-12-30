package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.AssetFiles;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.SoundEvents;
import com.alexander.ucm.editor.Starters;
import com.alexander.ucm.editor.model.Completion;
import com.alexander.ucm.neoforge.EditorAskSoundPayload;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.EditorCopyPayload;
import com.alexander.ucm.neoforge.EditorUploadPayload;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.WorldAssets;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;
import org.apache.commons.lang3.StringUtils;

import javax.annotation.Nullable;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

class Assets {
	private static final String PARTICLES = "textures/particle/", SCREENS = "textures/screen/", AURAS = "textures/auras/",
		OVERLAYS = "textures/overlays/", DECALS = "textures/decals/", OTHERS = "textures/";

	private final EditorScreen screen;
	@Nullable
	private String adding;
	@Nullable
	private Component statusBefore;

	Assets(EditorScreen screen) {
		this.screen = screen;
	}

	static boolean is(@Nullable String id) {
		return id != null && AssetFiles.isBinary(ResourceLocation.parse(id).getPath());
	}

	void copy(String from, String to) {
		if (!screen.waiting()) screen.packing.inPack(() -> PacketDistributor.sendToServer(new EditorCopyPayload(EditorClient.pack, from, to)));
	}

	private record Into(String namespace, String event, String subtitle) {}

	void choose(String folder) {
		pick(folder, new Into(PackPicker.namespace(), "", ""));
	}

	void another(String namespace, String event, String subtitle) {
		pick("sounds", new Into(namespace, event, subtitle));
	}

	private void pick(String folder, Into into) {
		String type = folder.equals("textures") ? ".png" : ".ogg";
		screen.zips.pick("ucm.editor.asset.choose." + folder, Dialog.suffixFilter(type),
			file -> file.getName().toLowerCase(Locale.ROOT).endsWith(type) && file.isFile(),
			"ucm.editor.pack.icon.choose", "ucm.editor.asset.limits." + folder, file -> read(folder, type, file, into));
	}

	private void read(String folder, String type, File file, Into into) {
		Util.ioPool().execute(() -> {
			byte[] bytes;
			try (InputStream in = new FileInputStream(file)) {
				bytes = in.readNBytes(AssetFiles.MAX_OGG + 1);
			} catch (IOException e) {
				Constants.LOGGER.warn("Couldn't read {}", file, e);
				Minecraft.getInstance().execute(() -> screen.say(Component.translatable("ucm.editor.zip.unreadable", file.getName())));
				return;
			}
			String refused = AssetFiles.refused(folder + "/file" + type, bytes);
			Minecraft.getInstance().execute(() -> {
				if (EditorClient.listener != screen) return;
				if (refused != null) screen.say(Component.translatable(refused));
				else ask(folder, type, file.getName(), bytes, into);
			});
		});
	}

	private void ask(String folder, String type, String fileName, byte[] bytes, Into into) {
		Selector<String> use = new Dropdown<String>().setCandidates(List.of(PARTICLES, SCREENS, AURAS, OVERLAYS, DECALS, OTHERS)).setSelected(PARTICLES, false);
		use.setCandidateUIProvider(in -> new Label().setText(switch (in) {
			case PARTICLES -> "ucm.editor.asset.use.particle";
			case SCREENS -> "ucm.editor.asset.use.screen";
			case AURAS -> "ucm.editor.asset.use.aura";
			case OVERLAYS -> "ucm.editor.asset.use.overlay";
			case DECALS -> "ucm.editor.asset.use.decal";
			default -> "ucm.editor.asset.use.other";
		}));
		UIElement useRow = EditorScreen.field("ucm.editor.asset.use", use);
		useRow.setDisplay(type.equals(".png"));
		UnaryOperator<String> id = name -> into.namespace() + ":" + (type.equals(".png") ? use.getValue() : "sounds/") + name + type;
		Selector<String> event = new Dropdown<String>().setCandidates(Stream.of("", into.event()).distinct().toList())
			.setSelected(into.event(), false);
		event.setCandidateUIProvider(in -> new Label().setText(in.isEmpty() ? Component.translatable("ucm.editor.asset.event.own") : Component.literal(in)));
		event.style(s -> s.tooltips(Component.translatable("ucm.editor.asset.event.tooltip")));
		TextField subtitle = subtitleField();
		subtitle.setText(into.subtitle(), false);
		UIElement eventRow = EditorScreen.field("ucm.editor.asset.event", event);
		UIElement subtitleRow = EditorScreen.field("ucm.editor.asset.subtitle", subtitle);
		eventRow.setDisplay(type.equals(".ogg"));
		subtitleRow.setDisplay(type.equals(".ogg"));
		if (type.equals(".ogg")) events(into.namespace(), event, subtitle);
		NewThing ask = new NewThing("ucm.editor.asset.new." + folder, "ucm.editor.asset.hint." + folder, name -> taken(id.apply(name)),
				name -> send(id.apply(name), bytes, subtitle.getValue().trim(), event.getValue()), useRow, eventRow, subtitleRow, note()) {
			// dots in a sound name read as folders in the event id
			@Override
			String name(String typed) {
				return EditorFiles.name(StringUtils.removeEndIgnoreCase(typed.trim(), type)).replace('.', '_');
			}
		};
		use.setOnValueChanged(picked -> ask.check());
		ask.suggest(StringUtils.left(ask.name(fileName), 64));
		ask.setId("new_asset");
		screen.show(ask);
	}

	static TextField subtitleField() {
		TextField field = new TextField().setTextRegexValidator(".{0," + SoundEvents.MAX_SUBTITLE + "}");
		field.textFieldStyle(s -> s.placeholder(Component.translatable("ucm.editor.asset.subtitle.hint")));
		field.style(s -> s.tooltips(Component.translatable("ucm.editor.asset.subtitle.tooltip")));
		return field;
	}

	// any sound id of the namespace gets us its events
	private static void events(String namespace, Selector<String> event, TextField subtitle) {
		String id = namespace + ":sounds/new.ogg";
		EditorClient.sound = null;
		PacketDistributor.sendToServer(new EditorAskSoundPayload(EditorClient.pack, id));
		Map<String, String> subtitles = new LinkedHashMap<>();
		event.addEventListener(UIEvents.TICK, e -> {
			SoundEvents.Info info = EditorClient.sound;
			if (!subtitles.isEmpty() || info == null || !info.id().equals(id) || info.events().isEmpty()) return;
			subtitles.putAll(info.events());
			event.setCandidates(Stream.concat(Stream.of(""), subtitles.keySet().stream()).toList());
		});
		event.setOnValueChanged(picked -> subtitle.setText(subtitles.getOrDefault(picked, ""), false));
	}

	void language() {
		Map<String, Component> loaded = new LinkedHashMap<>();
		Minecraft.getInstance().getLanguageManager().getLanguages().forEach((code, info) -> loaded.put(code, info.toComponent()));
		SuggestField codes = new SuggestField(typed -> languages(loaded, typed));
		codes.popup.listed = loaded.size();
		// Enter must not swap a typed code like "de" for a loaded one
		codes.preselects = (first, typed) -> first.label().getString().equalsIgnoreCase(typed);
		NewThing ask = new NewThing(codes, "ucm.editor.asset.new.lang", "ucm.editor.asset.hint.lang", code -> taken(lang(code)),
			code -> screen.leave(() -> screen.open(lang(code), Starters.of("lang"))), note());
		ask.suggest("en_us");
		ask.setId("new_lang");
		screen.show(ask);
	}

	// a full code still offers the rest, en_us is filled in already
	private static List<Completion> languages(Map<String, Component> loaded, String typed) {
		String word = typed.toLowerCase(Locale.ROOT);
		return loaded.entrySet().stream()
			.filter(e -> loaded.containsKey(word) || IdSearch.matches(e.getKey(), e.getValue(), word))
			.sorted(Comparator.comparingInt(e -> e.getKey().equals(word) ? 0 : e.getKey().startsWith(word) ? 1 : 2))
			.map(e -> new Completion(e.getKey(), e.getKey(), e.getValue(), "any", false, null, null))
			.toList();
	}

	private static String lang(String code) {
		return PackPicker.namespace() + ":lang/" + code;
	}

	// lang files merge, only the open pack counts
	@Nullable
	private static Component taken(String id) {
		boolean taken = EditorClient.files.stream()
			.anyMatch(file -> file.id().equals(id) && (file.packs().isEmpty() || file.packs().containsKey(EditorClient.pack)));
		return taken ? Component.translatable("ucm.animator.new.taken", id.substring(id.lastIndexOf('/') + 1)) : null;
	}

	private void send(String id, byte[] bytes, String subtitle, String event) {
		if (screen.waiting()) return;
		boolean sent = PackTransfer.send(bytes, new EditorUploadPayload(EditorClient.pack, id, subtitle, event));
		if (sent) adding = id;
		screen.say(Component.translatable(sent ? "ucm.editor.asset.adding" : "ucm.editor.zip.busy"));
	}

	boolean added(EditorFiles.Result result) {
		if (!result.id().equals(adding)) return false;
		adding = null;
		return result.ok();
	}

	void reloading(EditorFiles.Result result) {
		if (!result.ok() || !WorldAssets.reloads(result.id())) return;
		statusBefore = screen.status.getText();
		screen.say(Component.translatable("ucm.editor.asset.reloading", statusBefore));
	}

	void reloaded() {
		if (statusBefore != null && screen.status.getText().equals(Component.translatable("ucm.editor.asset.reloading", statusBefore))) {
			screen.say(statusBefore);
		}
		statusBefore = null;
	}

	@Nullable
	static Component missing() {
		if (Minecraft.getInstance().getSingleplayerServer() == null) return Component.translatable("ucm.editor.asset.server");
		return UCMClientConfig.WORLD_ASSETS.get() ? null : Component.translatable("ucm.editor.asset.off");
	}

	static Label note() {
		Component missing = missing();
		Label note = wrapped(missing == null ? Component.empty() : missing);
		note.setDisplay(missing != null);
		return note;
	}

	static Label wrapped(Component text) {
		Label label = new Label();
		label.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
		label.setText(text).layout(l -> l.widthPercent(100));
		return label;
	}
}
