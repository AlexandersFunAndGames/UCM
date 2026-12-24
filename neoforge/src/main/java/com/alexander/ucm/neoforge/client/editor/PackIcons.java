package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorPacks;
import com.alexander.ucm.neoforge.EditorAskIconPayload;
import com.alexander.ucm.neoforge.EditorClient;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

class PackIcons {
	private static final String PICKED = "";

	private final Map<String, Icon> icons = new HashMap<>();

	private record Icon(long changed, IGuiTexture shown, @Nullable ResourceLocation texture) {
	}

	IGuiTexture of(EditorPacks.Pack pack) {
		Icon icon = icons.get(pack.id());
		if (icon != null) return icon.shown();
		icons.put(pack.id(), new Icon(pack.icon(), IGuiTexture.EMPTY, null));
		PacketDistributor.sendToServer(new EditorAskIconPayload(pack.id(), pack.icon()));
		return IGuiTexture.EMPTY;
	}

	IGuiTexture picked() {
		return icons.get(PICKED).shown();
	}

	void pick(NativeImage image) {
		show(PICKED, 0, image);
	}

	void got(String pack, long changed, byte[] png) {
		Util.ioPool().execute(() -> {
			NativeImage image = EditorPacks.badIcon(png) == null ? read(png) : null;
			if (image == null) return;
			Minecraft.getInstance().execute(() -> {
				Icon asked = icons.get(pack);
				if (asked == null || asked.changed() != changed) image.close();
				else show(pack, changed, image);
			});
		});
	}

	@Nullable
	static NativeImage read(byte[] png) {
		try {
			return NativeImage.read(new ByteArrayInputStream(png));
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't read a pack's icon: {}", e.getMessage());
			return null;
		}
	}

	private void show(String pack, long changed, NativeImage image) {
		ResourceLocation texture = Minecraft.getInstance().getTextureManager().register("ucm_pack_icon", new DynamicTexture(image));
		release(icons.put(pack, new Icon(changed, SpriteTexture.of(texture), texture)));
	}

	private static void release(@Nullable Icon icon) {
		if (icon != null && icon.texture() != null) Minecraft.getInstance().getTextureManager().release(icon.texture());
	}

	void refresh() {
		Map<String, Icon> old = new HashMap<>(icons);
		icons.clear();
		if (old.containsKey(PICKED)) icons.put(PICKED, old.remove(PICKED));
		for (EditorPacks.Pack pack : EditorClient.packs) {
			Icon icon = old.get(pack.id());
			if (icon != null && icon.changed() == pack.icon()) icons.put(pack.id(), old.remove(pack.id()));
		}
		old.values().forEach(PackIcons::release);
	}

	void clear() {
		icons.values().forEach(PackIcons::release);
		icons.clear();
	}
}
