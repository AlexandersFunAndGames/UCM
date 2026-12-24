package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.EditorPacks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public record EditorIconPiecePayload(byte[] bytes) implements CustomPacketPayload {
	public static final Type<EditorIconPiecePayload> TYPE = new Type<>(Constants.id("editor_icon_piece"));
	public static final StreamCodec<ByteBuf, EditorIconPiecePayload> CODEC = ByteBufCodecs.byteArray(EditorImportPayload.PIECE).map(EditorIconPiecePayload::new, EditorIconPiecePayload::bytes);
	private static final Map<UUID, ByteArrayOutputStream> UPLOADS = new HashMap<>();

	static void forget(Player player) {
		UPLOADS.remove(player.getUUID());
	}

	static byte[] take(Player player) {
		ByteArrayOutputStream upload = UPLOADS.remove(player.getUUID());
		return upload == null ? new byte[0] : upload.toByteArray();
	}

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		if (!EditorFiles.allowed(player)) return;
		ByteArrayOutputStream upload = UPLOADS.computeIfAbsent(player.getUUID(), id -> new ByteArrayOutputStream());
		if (upload.size() <= EditorPacks.MAX_ICON) upload.writeBytes(bytes);
	}

	@Override
	public Type<EditorIconPiecePayload> type() {
		return TYPE;
	}
}
