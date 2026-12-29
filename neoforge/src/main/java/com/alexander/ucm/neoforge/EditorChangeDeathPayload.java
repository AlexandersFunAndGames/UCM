package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.DeathMessages;
import com.alexander.ucm.editor.EditorFiles;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

public record EditorChangeDeathPayload(String pack, String id, String text) implements CustomPacketPayload {
	public static final Type<EditorChangeDeathPayload> TYPE = new Type<>(Constants.id("editor_change_death"));
	public static final StreamCodec<ByteBuf, EditorChangeDeathPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorChangeDeathPayload::pack,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorChangeDeathPayload::id,
		ByteBufCodecs.stringUtf8(DeathMessages.MAX_TEXT), EditorChangeDeathPayload::text,
		EditorChangeDeathPayload::new);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		EditorFiles.changeDeathMessage(player, pack, id, text, result -> {
			EditorPacksPayload.send(player, true, List.of(result));
			PacketDistributor.sendToPlayer(player, new EditorResultPayload(0, result));
			// a refused save keeps the typed text
			if (result.ok()) PacketDistributor.sendToPlayer(player, new EditorDeathPayload(DeathMessages.info(player.server, pack, id)));
		});
	}

	@Override
	public Type<EditorChangeDeathPayload> type() {
		return TYPE;
	}
}
