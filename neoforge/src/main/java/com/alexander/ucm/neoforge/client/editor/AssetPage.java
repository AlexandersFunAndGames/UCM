package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.AssetFiles;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.SoundEvents;
import com.alexander.ucm.neoforge.EditorAskSoundPayload;
import com.alexander.ucm.neoforge.EditorChangeSoundPayload;
import com.alexander.ucm.neoforge.EditorClient;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.PngInfo;
import net.neoforged.neoforge.network.PacketDistributor;
import org.apache.commons.lang3.StringUtils;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;

class AssetPage extends ScrollerView {
	private static final int LARGEST = 128;

	private final EditorScreen screen;
	private final UIElement page = new UIElement();
	// where the file is from, not always the open pack
	private final String pack;
	@Nullable
	private SoundInstance playing;
	@Nullable
	private SoundEvents.Info shown;

	AssetPage(EditorScreen screen, ResourceLocation file) {
		this.screen = screen;
		pack = EditorClient.files.stream().filter(f -> f.id().equals(file.toString())).map(EditorFiles.File::pack).findFirst().orElse(EditorClient.pack);
		layout(l -> l.flex(1).heightPercent(100));
		page.layout(l -> l.widthPercent(100).paddingAll(3).gapAll(6));
		addScrollViewChild(page);
		String id = AssetFiles.scriptId(file);
		if (file.getPath().startsWith("sounds/")) {
			ask(file);
		} else {
			picture(file);
			String use = id == null ? "other" : file.getPath().startsWith("textures/screen/") ? "screen" : file.getPath().startsWith("textures/auras/") ? "aura"
				: file.getPath().startsWith("textures/overlays/") ? "overlay" : file.getPath().startsWith("textures/decals/") ? "decal" : "particle";
			id(id == null ? file.toString() : id, "ucm.editor.asset.use_in." + use);
		}
	}

	@Override
	public String name() {
		return "scroller-view";
	}

	@Override
	protected void onRemoved() {
		super.onRemoved();
		stop();
	}

	private void picture(ResourceLocation file) {
		Optional<Resource> found = Minecraft.getInstance().getResourceManager().getResource(file);
		if (Assets.missing() != null || found.isEmpty()) {
			notHere();
			return;
		}
		PngInfo size;
		try (InputStream in = found.get().open()) {
			size = PngInfo.fromStream(in);
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't read {}", file, e);
			page.addChild(Assets.wrapped(Component.translatable("ucm.editor.pack.icon.not_png")));
			return;
		}
		if (size.width() < 1 || size.height() < 1) {
			page.addChild(Assets.wrapped(Component.translatable("ucm.editor.pack.icon.not_png")));
			return;
		}
		int longest = Math.max(size.width(), size.height());
		// upscale by whole numbers only, or pixels come out uneven
		float scale = longest > LARGEST ? (float) LARGEST / longest : LARGEST / longest;
		page.addChildren(
			new UIElement().layout(l -> l.width(size.width() * scale).height(size.height() * scale))
				.style(s -> s.backgroundTexture(SpriteTexture.of(file))).setId("picture"),
			Assets.wrapped(Component.translatable("ucm.editor.asset.size", size.width(), size.height())));
	}

	private void ask(ResourceLocation file) {
		loading();
		EditorClient.sound = null;
		PacketDistributor.sendToServer(new EditorAskSoundPayload(pack, file.toString()));
		// a closed page stops ticking, so a late answer does nothing
		page.addEventListener(UIEvents.TICK, e -> {
			SoundEvents.Info info = EditorClient.sound;
			if (info == null || info == shown || !info.id().equals(file.toString())) return;
			shown = info;
			page.clearAllChildren();
			sound(file, info);
		});
	}

	private void loading() {
		page.clearAllChildren();
		page.addChild(Assets.wrapped(Component.translatable("ucm.editor.asset.loading")));
	}

	private void sound(ResourceLocation file, SoundEvents.Info info) {
		boolean none = info.event().isEmpty();
		String id = none ? AssetFiles.scriptId(file) : file.getNamespace() + ":" + info.event();
		ResourceLocation event = ResourceLocation.parse(id);
		boolean known = !none && Minecraft.getInstance().getSoundManager().getSoundEvent(event) != null;
		if (!none && !known) notHere();
		Button play = new Button().setText("ucm.animator.play"), stop = new Button().setText("ucm.editor.asset.stop");
		play.setOnClick(e -> {
			stop();
			playing = SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(event), 1, 1);
			Minecraft.getInstance().getSoundManager().play(playing);
		});
		play.setActive(known);
		stop.setOnClick(e -> stop());
		stop.setActive(known);
		page.addChild(new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).gapAll(4)).addChildren(play, stop));
		id(id, none ? null : "ucm.editor.asset.use_in.sound");
		if (!info.message().isEmpty()) page.addChild(Assets.wrapped(Component.translatable(info.message())));
		else if (none) page.addChild(Assets.wrapped(Component.translatable("ucm.editor.asset.unplayed")));
		else event(file, info);
	}

	private void event(ResourceLocation file, SoundEvents.Info info) {
		boolean editable = screen.editable;
		TextField subtitle = Assets.subtitleField();
		subtitle.setText(info.subtitle(), false);
		subtitle.setActive(editable);
		// spaces in a hand written text stay unless it gets typed over
		String loaded = subtitle.getValue();
		Supplier<String> typed = () -> subtitle.getValue().equals(loaded) ? info.subtitle() : subtitle.getValue().trim();
		Button save = new Button().setText("ucm.editor.save");
		save.setOnClick(e -> change(file, info, subtitle.getValue().trim(), info.sounds()));
		save.style(s -> s.tooltips(Component.translatable("ucm.editor.asset.subtitle.save")));
		save.setActive(false);
		String id = file.toString();
		subtitle.setTextResponder(text -> {
			boolean changed = editable && !text.trim().equals(info.subtitle());
			save.setActive(changed);
			screen.side(changed ? new SideText(id, id, text, () -> change(file, info, text.trim(), info.sounds())) : null);
		});
		String unsent = screen.typed(id);
		if (unsent != null && editable) subtitle.setText(unsent, true);
		page.addChild(EditorScreen.field("ucm.editor.asset.subtitle", subtitle).addChild(save).layout(l -> l.marginTop(6)));

		UIElement sounds = new UIElement().layout(l -> l.widthPercent(100).marginTop(6).gapAll(2));
		sounds.addChild(Assets.wrapped(Component.translatable("ucm.editor.asset.event_sounds")));
		for (String name : info.sounds()) {
			Label label = new Label();
			label.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false).layout(l -> l.flex(1));
			label.setText(Component.literal(shortName(file, name)));
			Button remove = new Button().setText("ucm.editor.pack.icon.remove");
			remove.setOnClick(e -> change(file, info, typed.get(), info.sounds().stream().filter(other -> !other.equals(name)).toList()));
			remove.style(s -> s.tooltips(Component.translatable(info.sounds().size() > 1 ? "ucm.editor.asset.remove_sound" : "ucm.editor.asset.last_sound")));
			remove.setActive(editable && info.sounds().size() > 1);
			sounds.addChild(new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(6))
				.addChildren(label, remove));
		}
		List<String> others = EditorClient.files.stream()
			.filter(f -> f.id().startsWith(file.getNamespace() + ":sounds/") && f.id().endsWith(".ogg") && f.in(pack).pack().equals(pack))
			.map(f -> f.id().replace(":sounds/", ":").replace(".ogg", ""))
			.filter(name -> !info.sounds().contains(name))
			.toList();
		Selector<String> add = new Dropdown<String>().setCandidates(others);
		add.setCandidateUIProvider(in -> new Label()
			.setText(in == null ? Component.translatable("ucm.editor.asset.add_sound") : Component.literal(shortName(file, in))));
		add.setOnValueChanged(picked -> change(file, info, typed.get(), Stream.concat(info.sounds().stream(), Stream.of(picked)).toList()));
		add.style(s -> s.tooltips(Component.translatable(others.isEmpty() ? "ucm.editor.asset.add_sound.none" : "ucm.editor.asset.add_sound.tooltip")));
		add.setActive(editable && !others.isEmpty() && info.sounds().size() < SoundEvents.MAX_SOUNDS);
		add.layout(l -> l.flex(1).minWidth(100));
		add.setId("add_sound");
		Button upload = new Button().setText("ucm.editor.asset.upload_sound");
		upload.setOnClick(e -> screen.assets.another(file.getNamespace(), info.event(), typed.get()));
		upload.style(s -> s.tooltips(Component.translatable("ucm.editor.asset.upload_sound.tooltip")));
		upload.setActive(editable && info.sounds().size() < SoundEvents.MAX_SOUNDS);
		upload.setId("upload_sound");
		sounds.addChild(new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP)
			.alignItems(AlignItems.CENTER).gapAll(4).marginTop(2)).addChildren(add, upload));
		page.addChild(sounds);
	}

	private static String shortName(ResourceLocation file, String name) {
		return StringUtils.removeStart(name, file.getNamespace() + ":");
	}

	private void change(ResourceLocation file, SoundEvents.Info info, String subtitle, List<String> sounds) {
		// a second click would send the old list again
		loading();
		PacketDistributor.sendToServer(new EditorChangeSoundPayload(pack, file.toString(), info.event(), subtitle, info.sounds(), sounds));
	}

	private void notHere() {
		Component missing = Assets.missing();
		page.addChild(Assets.wrapped(missing == null ? Component.translatable("ucm.editor.asset.not_loaded") : missing));
	}

	private void id(String id, @Nullable String use) {
		Label name = BlockView.plain(Component.literal(id));
		Button copy = new Button().setText("ucm.editor.file.copy_id");
		copy.setOnClick(e -> {
			Minecraft.getInstance().keyboardHandler.setClipboard(id);
			screen.say(Component.translatable("ucm.editor.sounds.copied", id));
		});
		UIElement row = new UIElement().layout(l -> l.widthPercent(100).marginTop(6).flexDirection(FlexDirection.ROW)
			.flexWrap(FlexWrap.WRAP).alignItems(AlignItems.CENTER).gapAll(6)).addChildren(name, copy);
		page.addChild(row);
		if (use != null) page.addChild(Assets.wrapped(Component.translatable(use)));
	}

	private void stop() {
		if (playing != null) Minecraft.getInstance().getSoundManager().stop(playing);
	}
}
