package com.alexander.ucm.move;

import com.alexander.ucm.store.Behavior;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// also run on the attacker's client or entities trail behind
public final class Carry {
	private static final TagKey<EntityType<?>> BOSSES = TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath("c", "bosses"));
	public static final double PULL = 0.4, GAP = 0.6;
	private static final double STUCK = 3, TELEPORTED = 10;
	private static final float SPREAD = 40;

	private final Map<LivingEntity, Vec3> held = new LinkedHashMap<>();
	private boolean going;

	// mobs on a ladder or vine aren't pushable but should still come along
	public static boolean canCarry(LivingEntity target) {
		return target.isAlive() && Behavior.PUSHABLE.apply(target, target instanceof Liftable || target.isPushable() || target.onClimbable())
			&& target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) < 1 && !target.getType().is(BOSSES);
	}

	public void add(LivingEntity carrier, LivingEntity target) {
		target.stopRiding();
		held.put(target, target.position().subtract(carrier.position()));
	}

	public void tick(LivingEntity carrier, boolean carrying, boolean later) {
		if (!carrying && !later) {
			clear();
			return;
		}
		if (going && !carrying) settle();
		going = carrying;
		held.keySet().removeIf(target -> !target.isAlive() || target.level() != carrier.level());
		if (!carrying) {
			held.replaceAll((target, offset) -> target.position().subtract(carrier.position()));
			return;
		}
		int i = 0;
		for (LivingEntity target : List.copyOf(held.keySet())) {
			float angle = (carrier.getYRot() + (i++ - (held.size() - 1) / 2F) * SPREAD) * Mth.DEG_TO_RAD;
			double away = (carrier.getBbWidth() + target.getBbWidth()) / 2 + GAP;
			Vec3 spot = new Vec3(-Mth.sin(angle) * away, 0, Mth.cos(angle) * away);
			pull(carrier, target, carrier.position().add(held.get(target).lerp(spot, PULL)));
		}
	}

	private void pull(LivingEntity carrier, LivingEntity target, Vec3 to) {
		Vec3 way = to.subtract(target.position());
		// Entity.move that far would collision check every block
		if (way.lengthSqr() > TELEPORTED * TELEPORTED) {
			held.remove(target);
			return;
		}
		if (target instanceof ServerPlayer) {
			// players move themselves, only velocity works
			target.setDeltaMovement(way);
			target.hurtMarked = true;
			held.put(target, to.subtract(carrier.position()));
		} else {
			target.move(MoverType.SELF, way);
			target.setDeltaMovement(Vec3.ZERO);
			if (target instanceof Liftable liftable && !target.level().isClientSide) liftable.ucm$lift();
			held.put(target, target.position().subtract(carrier.position()));
		}
		target.resetFallDistance();
		// every stun sends a packet, only refresh near the end
		if (!target.level().isClientSide && ((Stunnable) target).ucm$stunnedUntil() - target.level().getGameTime() <= 2) Hits.stun(target, 5);
		if (target.position().distanceToSqr(to) > STUCK * STUCK) held.remove(target);
	}

	public void clear() {
		if (going) settle();
		held.clear();
		going = false;
	}

	private void settle() {
		held.keySet().forEach(target -> {
			if (!target.level().isClientSide) return;
			// the server won't resend a still entity's position
			Vec3 real = target.getPositionCodec().decode(0, 0, 0);
			target.lerpTo(real.x, real.y, real.z, target.getYRot(), target.getXRot(), 3);
		});
	}
}
