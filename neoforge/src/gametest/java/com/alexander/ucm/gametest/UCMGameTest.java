package com.alexander.ucm.gametest;

import com.alexander.ucm.neoforge.AnimationJumpPayload;
import com.alexander.ucm.neoforge.AnimationPlayPayload;
import com.alexander.ucm.neoforge.AnimationStopPayload;
import com.alexander.ucm.neoforge.NativeStatePayload;
import com.alexander.ucm.neoforge.QueryValuesPayload;
import com.alexander.ucm.neoforge.TargetPayload;
import com.alexander.ucm.neoforge.WorldDataPayload;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.Side;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.registration.ChannelAttributes;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.List;

@Mod("ucmgametest")
public class UCMGameTest {
	public UCMGameTest(IEventBus modEventBus) {
		modEventBus.addListener(RegisterEvent.class, event -> event.register(ScriptRegistries.NODE_TYPE_KEY, registry ->
			registry.register(ResourceLocation.fromNamespaceAndPath("ucmgametest", "client_only"),
				NodeType.action().side(Side.CLIENT).build(a -> (ActionNode) c -> {}))));
		// mock players skip the handshake and get payloads sent to nearby players. HIGHEST runs before our login sync
		NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, PlayerEvent.PlayerLoggedInEvent.class, event ->
			ChannelAttributes.getOrCreateCommonChannels(((ServerPlayer) event.getEntity()).connection.getConnection(),
				ConnectionProtocol.PLAY).addAll(List.of(
				AnimationPlayPayload.TYPE.id(), AnimationJumpPayload.TYPE.id(), AnimationStopPayload.TYPE.id(), NativeStatePayload.TYPE.id(),
					TargetPayload.TYPE.id(), QueryValuesPayload.TYPE.id(), WorldDataPayload.TYPE.id())));
	}
}
