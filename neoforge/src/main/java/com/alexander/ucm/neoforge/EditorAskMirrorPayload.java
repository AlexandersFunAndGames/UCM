package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.PackMirrors;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EditorAskMirrorPayload(String pack) implements CustomPacketPayload {
	public static final Type<EditorAskMirrorPayload> TYPE = new Type<>(Constants.id("editor_ask_mirror"));
	public static final StreamCodec<ByteBuf, EditorAskMirrorPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.STRING_UTF8, EditorAskMirrorPayload::pack,
		EditorAskMirrorPayload::new);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		if (PackMirrors.allowed(player)) PacketDistributor.sendToPlayer(player, new EditorMirrorStatePayload(PackMirrors.state(player.server, pack)));
	}

	@Override
	public Type<EditorAskMirrorPayload> type() {
		return TYPE;
	}
}
