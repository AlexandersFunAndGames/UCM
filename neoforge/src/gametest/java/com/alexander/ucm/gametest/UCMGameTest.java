package com.alexander.ucm.gametest;

import com.alexander.ucm.event.Trigger;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.neoforge.AnimationJumpPayload;
import com.alexander.ucm.neoforge.AnimationPlayPayload;
import com.alexander.ucm.neoforge.AnimationStopPayload;
import com.alexander.ucm.neoforge.NativeStatePayload;
import com.alexander.ucm.neoforge.QueryValuesPayload;
import com.alexander.ucm.neoforge.TargetPayload;
import com.alexander.ucm.neoforge.WorldDataPayload;
import com.alexander.ucm.neoforge.api.LayerType;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.ValueType;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.payload.SyncAttachmentsPayload;
import net.neoforged.neoforge.network.registration.ChannelAttributes;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.List;

@Mod("ucmgametest")
public class UCMGameTest {
	// stands in for another mod's own trigger and block
	static final Trigger PING = new Trigger(ValueType.LIVING);
	static final Trigger.Var PING_NOTE = PING.input("note", ValueType.STRING);

	public UCMGameTest(IEventBus modEventBus) {
		LayerType.register(ResourceLocation.parse("ucm_test:mark"), (json, errors) -> {
			if (!json.has("text")) errors.fail("text", "a mark needs a text");
			return json;
		});
		LayerType.register(ResourceLocation.parse("ucm_test:broken"), (json, errors) -> GsonHelper.getAsFloat(json, "radius", 1));
		modEventBus.addListener(RegisterEvent.class, event -> {
			event.register(Triggers.KEY, registry -> registry.register(ResourceLocation.fromNamespaceAndPath("ucmgametest", "ping"), PING));
			event.register(ScriptRegistries.NODE_TYPE_KEY, registry -> registry.register(ResourceLocation.fromNamespaceAndPath("ucmgametest", "mark"),
				NodeType.action().in("on", ValueType.ENTITY).in("tag", ValueType.STRING).side(Side.SERVER).build(a -> {
					ValueNode<?> on = a.value("on"), tag = a.value("tag");
					return (ActionNode) c -> ((Entity) on.eval(c)).addTag((String) tag.eval(c));
				})));
		});
		modEventBus.addListener(RegisterEvent.class, event -> event.register(ScriptRegistries.NODE_TYPE_KEY, registry ->
			registry.register(ResourceLocation.fromNamespaceAndPath("ucmgametest", "client_only"),
				NodeType.action().side(Side.CLIENT).build(a -> (ActionNode) c -> {}))));
		// Iron's syncs its config before the login event
		if (ModList.get().isLoaded("irons_lib")) NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, OnDatapackSyncEvent.class, event -> {
			if (event.getPlayer() != null) IronsTests.listenToAll(event.getPlayer());
		});
		// mock players skip the handshake and get payloads sent to nearby players. HIGHEST runs before our login sync
		NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, PlayerEvent.PlayerLoggedInEvent.class, event ->
			ChannelAttributes.getOrCreateCommonChannels(((ServerPlayer) event.getEntity()).connection.getConnection(),
				ConnectionProtocol.PLAY).addAll(List.of(
				AnimationPlayPayload.TYPE.id(), AnimationJumpPayload.TYPE.id(), AnimationStopPayload.TYPE.id(), NativeStatePayload.TYPE.id(),
					TargetPayload.TYPE.id(), QueryValuesPayload.TYPE.id(), WorldDataPayload.TYPE.id(), SyncAttachmentsPayload.TYPE.id())));
	}
}
