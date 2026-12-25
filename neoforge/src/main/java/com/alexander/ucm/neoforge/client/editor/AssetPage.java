package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.AssetFiles;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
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

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;

class AssetPage extends ScrollerView {
	private static final int LARGEST = 128;

	private final EditorScreen screen;
	private final UIElement page = new UIElement();
	@Nullable
	private SoundInstance playing;

	AssetPage(EditorScreen screen, ResourceLocation file) {
		this.screen = screen;
		layout(l -> l.flex(1).heightPercent(100));
		page.layout(l -> l.widthPercent(100).paddingAll(3).gapAll(6));
		addScrollViewChild(page);
		String id = AssetFiles.scriptId(file);
		if (file.getPath().startsWith("sounds/")) {
			sound(ResourceLocation.parse(id));
			id(id, "ucm.editor.asset.use_in.sound");
		} else {
			picture(file);
			id(id == null ? file.toString() : id, id == null ? "ucm.editor.asset.use_in.other" : "ucm.editor.asset.use_in.particle");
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

	private void sound(ResourceLocation event) {
		boolean known = Minecraft.getInstance().getSoundManager().getSoundEvent(event) != null;
		if (!known) notHere();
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
	}

	private void notHere() {
		Component missing = Assets.missing();
		page.addChild(Assets.wrapped(missing == null ? Component.translatable("ucm.editor.asset.not_loaded") : missing));
	}

	private void id(String id, String use) {
		Label name = BlockView.plain(Component.literal(id));
		Button copy = new Button().setText("ucm.editor.file.copy_id");
		copy.setOnClick(e -> {
			Minecraft.getInstance().keyboardHandler.setClipboard(id);
			screen.say(Component.translatable("ucm.editor.sounds.copied", id));
		});
		UIElement row = new UIElement().layout(l -> l.widthPercent(100).marginTop(6).flexDirection(FlexDirection.ROW)
			.flexWrap(FlexWrap.WRAP).alignItems(AlignItems.CENTER).gapAll(6)).addChildren(name, copy);
		page.addChildren(row, Assets.wrapped(Component.translatable(use)));
	}

	private void stop() {
		if (playing != null) Minecraft.getInstance().getSoundManager().stop(playing);
	}
}
