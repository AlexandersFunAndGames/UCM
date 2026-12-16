package com.alexander.ucm.gametest;

import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.Side;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.RegisterEvent;

@Mod("ucmgametest")
public class UCMGameTest {
	public UCMGameTest(IEventBus modEventBus) {
		modEventBus.addListener(RegisterEvent.class, event -> event.register(ScriptRegistries.NODE_TYPE_KEY, registry ->
			registry.register(ResourceLocation.fromNamespaceAndPath("ucmgametest", "client_only"),
				NodeType.action().side(Side.CLIENT).build(a -> (ActionNode) c -> {}))));
	}
}
