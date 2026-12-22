package com.alexander.ucm.neoforge;

import com.alexander.ucm.move.Move;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

public class MoveStartEvent extends PlayerEvent implements ICancellableEvent {
	private final Move move;

	public MoveStartEvent(Player player, Move move) {
		super(player);
		this.move = move;
	}

	public Move getMove() {
		return move;
	}
}
