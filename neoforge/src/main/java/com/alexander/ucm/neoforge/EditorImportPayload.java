package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.EditorPacks;
import com.alexander.ucm.editor.PackZip;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record EditorImportPayload(String file, EditorPacks.Choice choice, int size, int from, byte[] bytes) implements CustomPacketPayload {
	public static final Type<EditorImportPayload> TYPE = new Type<>(Constants.id("editor_import"));
	public static final int PIECE = 30000;
	public static final StreamCodec<FriendlyByteBuf, EditorImportPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(EditorPacks.MAX_NAME), EditorImportPayload::file,
		NeoForgeStreamCodecs.enumCodec(EditorPacks.Choice.class), EditorImportPayload::choice,
		ByteBufCodecs.VAR_INT, EditorImportPayload::size,
		ByteBufCodecs.VAR_INT, EditorImportPayload::from,
		ByteBufCodecs.byteArray(PIECE), EditorImportPayload::bytes,
		EditorImportPayload::new);
	private static final Map<UUID, ByteArrayOutputStream> UPLOADS = new HashMap<>();

	static void forget(Player player) {
		UPLOADS.remove(player.getUUID());
	}

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		if (from == 0) {
			forget(player);
			if (!EditorFiles.allowed(player)) {
				answer(player, EditorPacks.Imported.refused("", "ucm.editor.zip.no_permission"));
				return;
			}
			UPLOADS.put(player.getUUID(), new ByteArrayOutputStream());
		}
		ByteArrayOutputStream upload = UPLOADS.get(player.getUUID());
		if (upload == null || upload.size() != from) return;
		if (Math.max(size, from + bytes.length) > PackZip.MAX_ZIP) {
			forget(player);
			answer(player, EditorPacks.Imported.refused("", "ucm.editor.zip.too_big"));
			return;
		}
		upload.writeBytes(bytes);
		if (upload.size() < size) {
			PacketDistributor.sendToPlayer(player, new EditorNextPayload(upload.size()));
			return;
		}
		forget(player);
		EditorPacks.importZip(player, file, upload.toByteArray(), choice, imported -> {
			if (!imported.id().isEmpty()) {
				EditorPacksPayload.send(player);
				PacketDistributor.sendToPlayer(player, new EditorResultPayload(0, new EditorFiles.Result(imported.id(), true, "", List.of(), EditorFiles.list(player.server), List.of())));
			}
			answer(player, imported);
		});
	}

	private static void answer(ServerPlayer player, EditorPacks.Imported imported) {
		PacketDistributor.sendToPlayer(player, new EditorImportedPayload(imported));
	}

	@Override
	public Type<EditorImportPayload> type() {
		return TYPE;
	}
}
