package com.alexander.ucm.neoforge;

import com.alexander.ucm.attack.Attack;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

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
