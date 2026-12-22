package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorPacks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EditorMakePackPayload(String name) implements CustomPacketPayload {
	public static final Type<EditorMakePackPayload> TYPE = new Type<>(Constants.id("editor_make_pack"));
	public static final StreamCodec<ByteBuf, EditorMakePackPayload> CODEC = ByteBufCodecs.stringUtf8(EditorPacks.MAX_NAME).map(EditorMakePackPayload::new, EditorMakePackPayload::name);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		EditorPacks.make(player, name, made -> {
			if (made.ok()) EditorPacksPayload.send(player);
			PacketDistributor.sendToPlayer(player, new EditorPackMadePayload(made));
		});
	}

	@Override
	public Type<EditorMakePackPayload> type() {
		return TYPE;
	}
}
