package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.SoundEvents;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.LinkedHashMap;
import java.util.List;

public record EditorSoundPayload(SoundEvents.Info info) implements CustomPacketPayload {
	public static final Type<EditorSoundPayload> TYPE = new Type<>(Constants.id("editor_sound"));
	private static final StreamCodec<ByteBuf, List<String>> STRINGS = ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list());
	public static final StreamCodec<ByteBuf, EditorSoundPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.STRING_UTF8, SoundEvents.Info::id,
		ByteBufCodecs.STRING_UTF8, SoundEvents.Info::message,
		ByteBufCodecs.STRING_UTF8, SoundEvents.Info::event,
		ByteBufCodecs.STRING_UTF8, SoundEvents.Info::subtitle,
		STRINGS, SoundEvents.Info::sounds,
		ByteBufCodecs.map(LinkedHashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.STRING_UTF8), SoundEvents.Info::events,
		SoundEvents.Info::new).map(EditorSoundPayload::new, EditorSoundPayload::info);

	public void handle(IPayloadContext context) {
		EditorClient.sound = info;
	}

	@Override
	public Type<EditorSoundPayload> type() {
		return TYPE;
	}
}
