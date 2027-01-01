package com.alexander.ucm.neoforge.api;

import com.alexander.ucm.attack.Attack;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** A player is about to start an attack. Fires on the client and on the server, cancel it to stop the attack. */
public class AttackStartEvent extends PlayerEvent implements ICancellableEvent {
	private final Attack attack;

	public AttackStartEvent(Player player, Attack attack) {
		super(player);
		this.attack = attack;
	}

	public Attack getAttack() {
		return attack;
	}
}
