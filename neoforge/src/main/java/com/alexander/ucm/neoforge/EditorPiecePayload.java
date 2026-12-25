package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.PackZip;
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

// the payload after the last piece says what it was
public record EditorPiecePayload(int from, byte[] bytes) implements CustomPacketPayload {
	public static final Type<EditorPiecePayload> TYPE = new Type<>(Constants.id("editor_piece"));
	// vanilla and proxies stop at 32767 bytes, headers included
	public static final int SIZE = 30000;
	public static final StreamCodec<ByteBuf, EditorPiecePayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, EditorPiecePayload::from,
		ByteBufCodecs.byteArray(SIZE), EditorPiecePayload::bytes,
		EditorPiecePayload::new);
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
		if (from == 0 && EditorFiles.allowed(player)) UPLOADS.put(player.getUUID(), new ByteArrayOutputStream());
		ByteArrayOutputStream upload = UPLOADS.get(player.getUUID());
		// the payload after the last piece reports the failure
		if (upload != null && upload.size() == from && from + bytes.length <= PackZip.MAX_ZIP) upload.writeBytes(bytes);
		else forget(player);
		context.reply(new EditorNextPayload(from + bytes.length));
	}

	@Override
	public Type<EditorPiecePayload> type() {
		return TYPE;
	}
}
