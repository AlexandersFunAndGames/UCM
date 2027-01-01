package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.mixin.EntityPositionAccessor;
import com.alexander.ucm.mixin.WalkAnimationStateAccessor;
import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

public final class PoseHold {
	// no hitstop is longer, more than this left means the client's time went back
	private static final int LONGEST = 21;
	private static final Map<Entity, PoseHold> HOLDS = new HashMap<>();
	private final double from;
	private double end;
	private float jitter;
	private float partialTick;
	@Nullable
	private Pose pose;

	private PoseHold(double from) {
		this.from = from;
	}

	// counts from where the running hold began, like Playing.freeze
	static void start(Entity entity, double now, int ticks, float jitter) {
		HOLDS.values().removeIf(hold -> !hold.running(now));
		PoseHold hold = HOLDS.computeIfAbsent(entity, held -> new PoseHold(now));
		if (hold.from + ticks <= hold.end) return;
		hold.end = hold.from + ticks;
		hold.jitter = jitter;
	}

	// an animation that starts or jumps in a hold waits it out too
	public static Playing freeze(@Nullable Entity entity, Playing playing) {
		PoseHold hold = HOLDS.get(entity);
		double now = EffectStage.GAME.now();
		return hold != null && hold.running(now) ? playing.freeze(now, hold.end - now) : playing;
	}

	public static boolean held(Entity entity) {
		PoseHold hold = HOLDS.get(entity);
		return hold != null && hold.running(EffectStage.GAME.now());
	}

	private boolean running(double now) {
		return now < end && end - now <= LONGEST;
	}

	// null when it draws like always
	@Nullable
	public static PoseHold of(Entity entity, float partialTick) {
		PoseHold hold = HOLDS.get(entity);
		if (hold == null || entity == FirstPerson.drawing || !hold.running(entity.level().getGameTime() + (double) partialTick)) return null;
		if (hold.pose == null) {
			// the first frame of the hold, nothing jumps back
			hold.pose = new Pose(entity);
			hold.partialTick = partialTick;
		}
		return hold;
	}

	// gives back the real pose, put it back after drawing
	public Pose swapIn(Entity entity) {
		Pose real = new Pose(entity);
		pose.put(entity);
		return real;
	}

	public float partialTick() {
		return partialTick;
	}

	// the same while the game is paused, and in the shadow pass of a shader pack
	public Vec3 offset(double now) {
		if (jitter == 0) return Vec3.ZERO;
		RandomSource random = new XoroshiroRandomSource(Double.doubleToLongBits(now));
		return new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize().scale(jitter * random.nextFloat());
	}

	static void clear() {
		HOLDS.clear();
	}

	// what the renderers read of an entity
	public static final class Pose {
		private final Vec3 position;
		private final double xo, yo, zo, xOld, yOld, zOld;
		private final float yRot, yRotO, xRot, xRotO;
		private final int tickCount;
		private float bodyRot, bodyRotO, headRot, headRotO, attack, attackO, walkSpeedO, walkSpeed, walk;
		private int hurtTime, deathTime;
		private double xCloak, yCloak, zCloak, xCloakO, yCloakO, zCloakO;

		private Pose(Entity entity) {
			position = entity.position();
			xo = entity.xo;
			yo = entity.yo;
			zo = entity.zo;
			xOld = entity.xOld;
			yOld = entity.yOld;
			zOld = entity.zOld;
			yRot = entity.getYRot();
			yRotO = entity.yRotO;
			xRot = entity.getXRot();
			xRotO = entity.xRotO;
			tickCount = entity.tickCount;
			if (entity instanceof LivingEntity living) {
				bodyRot = living.yBodyRot;
				bodyRotO = living.yBodyRotO;
				headRot = living.yHeadRot;
				headRotO = living.yHeadRotO;
				attack = living.attackAnim;
				attackO = living.oAttackAnim;
				walkSpeedO = living.walkAnimation.speed(0);
				walkSpeed = living.walkAnimation.speed();
				walk = living.walkAnimation.position();
				hurtTime = living.hurtTime;
				deathTime = living.deathTime;
			}
			if (entity instanceof Player player) {
				xCloak = player.xCloak;
				yCloak = player.yCloak;
				zCloak = player.zCloak;
				xCloakO = player.xCloakO;
				yCloakO = player.yCloakO;
				zCloakO = player.zCloakO;
			}
		}

		public void put(Entity entity) {
			((EntityPositionAccessor) entity).ucm$setPosition(position);
			entity.xo = xo;
			entity.yo = yo;
			entity.zo = zo;
			entity.xOld = xOld;
			entity.yOld = yOld;
			entity.zOld = zOld;
			entity.setYRot(yRot);
			entity.yRotO = yRotO;
			entity.setXRot(xRot);
			entity.xRotO = xRotO;
			entity.tickCount = tickCount;
			if (entity instanceof LivingEntity living) {
				living.yBodyRot = bodyRot;
				living.yBodyRotO = bodyRotO;
				living.yHeadRot = headRot;
				living.yHeadRotO = headRotO;
				living.attackAnim = attack;
				living.oAttackAnim = attackO;
				((WalkAnimationStateAccessor) living.walkAnimation).ucm$setSpeedOld(walkSpeedO);
				living.walkAnimation.setSpeed(walkSpeed);
				((WalkAnimationStateAccessor) living.walkAnimation).ucm$setPosition(walk);
				living.hurtTime = hurtTime;
				living.deathTime = deathTime;
			}
			if (entity instanceof Player player) {
				player.xCloak = xCloak;
				player.yCloak = yCloak;
				player.zCloak = zCloak;
				player.xCloakO = xCloakO;
				player.yCloakO = yCloakO;
				player.zCloakO = zCloakO;
			}
		}
	}
}
