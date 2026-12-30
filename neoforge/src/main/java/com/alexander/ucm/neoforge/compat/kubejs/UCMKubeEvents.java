package com.alexander.ucm.neoforge.compat.kubejs;

import dev.latvian.mods.kubejs.event.EventGroup;
import dev.latvian.mods.kubejs.event.EventHandler;

interface UCMKubeEvents {
	EventGroup GROUP = EventGroup.of("UCMEvents");

	EventHandler EFFECT_PLAY = GROUP.server("effectPlay", () -> UCMKubeEvent.EffectPlay.class).hasResult();
	EventHandler EFFECT_START = GROUP.server("effectStart", () -> UCMKubeEvent.EffectStart.class).hasResult();
	EventHandler EFFECT_STOP = GROUP.server("effectStop", () -> UCMKubeEvent.EffectStop.class);
	EventHandler STATE_START = GROUP.server("stateStart", () -> UCMKubeEvent.StateStart.class).hasResult();
	EventHandler STATE_END = GROUP.server("stateEnd", () -> UCMKubeEvent.StateEnd.class);
	EventHandler ATTACK_START = GROUP.server("attackStart", () -> UCMKubeEvent.AttackStart.class).hasResult();
}
