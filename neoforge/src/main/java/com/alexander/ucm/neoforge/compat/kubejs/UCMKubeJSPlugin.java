package com.alexander.ucm.neoforge.compat.kubejs;

import com.alexander.ucm.neoforge.api.AttackStartEvent;
import com.alexander.ucm.neoforge.api.EffectEvent;
import com.alexander.ucm.neoforge.api.StateEvent;
import com.alexander.ucm.neoforge.api.UcmApi;
import dev.latvian.mods.kubejs.event.EventGroupRegistry;
import dev.latvian.mods.kubejs.event.EventHandler;
import dev.latvian.mods.kubejs.event.KubeEvent;
import dev.latvian.mods.kubejs.plugin.KubeJSPlugin;
import dev.latvian.mods.kubejs.script.BindingRegistry;
import dev.latvian.mods.kubejs.script.ScriptType;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.function.Function;

public class UCMKubeJSPlugin implements KubeJSPlugin {
	@Override
	public void init() {
		forward(EffectEvent.Play.class, UCMKubeEvents.EFFECT_PLAY, UCMKubeEvent.EffectPlay::new);
		forward(EffectEvent.Start.class, UCMKubeEvents.EFFECT_START, UCMKubeEvent.EffectStart::new);
		forward(EffectEvent.Stop.class, UCMKubeEvents.EFFECT_STOP, UCMKubeEvent.EffectStop::new);
		forward(StateEvent.Start.class, UCMKubeEvents.STATE_START, UCMKubeEvent.StateStart::new);
		forward(StateEvent.End.class, UCMKubeEvents.STATE_END, UCMKubeEvent.StateEnd::new);
		NeoForge.EVENT_BUS.addListener(AttackStartEvent.class, event -> {
			if (!event.getEntity().level().isClientSide && UCMKubeEvents.ATTACK_START.hasListeners())
				UCMKubeEvents.ATTACK_START.post(new UCMKubeEvent.AttackStart(event)).applyCancel(event);
		});
	}

	private static <T extends Event> void forward(Class<T> type, EventHandler handler, Function<T, KubeEvent> wrap) {
		NeoForge.EVENT_BUS.addListener(type, event -> {
			if (!handler.hasListeners()) return;
			var result = handler.post(wrap.apply(event));
			if (event instanceof ICancellableEvent cancellable) result.applyCancel(cancellable);
		});
	}

	@Override
	public void registerEvents(EventGroupRegistry registry) {
		registry.register(UCMKubeEvents.GROUP);
	}

	@Override
	public void registerBindings(BindingRegistry bindings) {
		if (bindings.type() == ScriptType.SERVER) bindings.add("UCM", UcmApi.class);
	}
}
