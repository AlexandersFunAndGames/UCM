package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.SoundEvents;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EditorAskSoundPayload(String pack, String id) implements CustomPacketPayload {
	public static final Type<EditorAskSoundPayload> TYPE = new Type<>(Constants.id("editor_ask_sound"));
	public static final StreamCodec<ByteBuf, EditorAskSoundPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorAskSoundPayload::pack,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorAskSoundPayload::id,
		EditorAskSoundPayload::new);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		context.reply(new EditorSoundPayload(EditorFiles.allowed(player) ? SoundEvents.info(player.server, pack, id)
			: SoundEvents.Info.failed(id, "ucm.editor.no_permission")));
	}

	@Override
	public Type<EditorAskSoundPayload> type() {
		return TYPE;
	}
}
