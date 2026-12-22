package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorPacks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public record EditorExportPayload(String pack) implements CustomPacketPayload {
	public static final Type<EditorExportPayload> TYPE = new Type<>(Constants.id("editor_export"));
	public static final StreamCodec<ByteBuf, EditorExportPayload> CODEC = ByteBufCodecs.STRING_UTF8.map(EditorExportPayload::new, EditorExportPayload::pack);
	private static final Map<UUID, Download> DOWNLOADS = new HashMap<>();

	private static class Download {
		@Nullable
		EditorPacks.Exported exported;
		int sent;
	}

	static void forget(Player player) {
		DOWNLOADS.remove(player.getUUID());
	}

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		Download last = DOWNLOADS.get(player.getUUID());
		if (last != null && last.exported == null) {
			PacketDistributor.sendToPlayer(player, new EditorExportedPayload("", "ucm.editor.zip.busy", 0, 0, new byte[0]));
			return;
		}
		Download download = new Download();
		DOWNLOADS.put(player.getUUID(), download);
		EditorPacks.export(player, pack, exported -> {
			if (DOWNLOADS.get(player.getUUID()) != download) return;
			download.exported = exported;
			next(player, 0);
		});
	}

	static void next(ServerPlayer player, int from) {
		Download download = DOWNLOADS.get(player.getUUID());
		if (download == null || download.exported == null || download.sent != from) return;
		byte[] zip = download.exported.zip(), piece = Arrays.copyOfRange(zip, from, Math.min(from + EditorImportPayload.PIECE, zip.length));
		PacketDistributor.sendToPlayer(player, new EditorExportedPayload(download.exported.folder(), download.exported.message(), zip.length, from, piece));
		download.sent += piece.length;
		if (download.sent == zip.length) forget(player);
	}

	@Override
	public Type<EditorExportPayload> type() {
		return TYPE;
	}
}
