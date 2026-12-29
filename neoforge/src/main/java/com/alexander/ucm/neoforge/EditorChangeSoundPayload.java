package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.SoundEvents;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

public record EditorChangeSoundPayload(String pack, String id, String event, String subtitle, List<String> loaded,
	List<String> sounds) implements CustomPacketPayload {
	public static final Type<EditorChangeSoundPayload> TYPE = new Type<>(Constants.id("editor_change_sound"));
	private static final StreamCodec<ByteBuf, List<String>> NAMES = ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID).apply(ByteBufCodecs.list(SoundEvents.MAX_SOUNDS));
	public static final StreamCodec<ByteBuf, EditorChangeSoundPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorChangeSoundPayload::pack,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorChangeSoundPayload::id,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorChangeSoundPayload::event,
		ByteBufCodecs.stringUtf8(SoundEvents.MAX_SUBTITLE), EditorChangeSoundPayload::subtitle,
		NAMES, EditorChangeSoundPayload::loaded,
		NAMES, EditorChangeSoundPayload::sounds,
		EditorChangeSoundPayload::new);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		EditorFiles.changeSound(player, pack, id, event, subtitle, loaded, sounds, result -> {
			EditorPacksPayload.send(player, true, List.of(result));
			PacketDistributor.sendToPlayer(player, new EditorResultPayload(0, result));
			if (EditorFiles.allowed(player)) PacketDistributor.sendToPlayer(player, new EditorSoundPayload(SoundEvents.info(player.server, pack, id)));
		});
	}

	@Override
	public Type<EditorChangeSoundPayload> type() {
		return TYPE;
	}
}
