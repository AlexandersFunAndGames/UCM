package com.alexander.ucm.move;

import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.Frame;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.LivingEntity;

// hits landed in a row, last is the game time of the newest one and stays on the server
public record Combo(int hits, long last) {
	public static final Combo NONE = new Combo(0, 0);
	public static final StreamCodec<ByteBuf, Combo> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(hits -> new Combo(hits, 0), Combo::hits);

	public static Combo of(LivingEntity entity) {
		return PlatformHelper.getInstance().combo(entity);
	}

	public static void hit(LivingEntity attacker) {
		// fake players never tick, so an old one ends here
		tick(attacker);
		PlatformHelper.getInstance().combo(attacker, new Combo(of(attacker).hits + 1, attacker.level().getGameTime()));
	}

	public static void tick(LivingEntity entity) {
		Combo combo = of(entity);
		if (combo.hits > 0 && entity.level().getGameTime() - combo.last >= PlatformHelper.getInstance().comboTicks()) end(entity);
	}

	public static void end(LivingEntity entity) {
		int hits = of(entity).hits;
		if (hits == 0) return;
		// first, so a reset inside combo_end does nothing
		PlatformHelper.getInstance().combo(entity, NONE);
		Frame frame = Triggers.COMBO_END.frame(entity);
		if (frame == null) return;
		frame.num(Triggers.COMBO_HITS.slot(), hits);
		Triggers.COMBO_END.fire(entity, frame, PlatformHelper.getInstance().stepBudget());
	}
}
