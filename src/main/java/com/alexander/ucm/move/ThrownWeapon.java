package com.alexander.ucm.move;

import com.alexander.ucm.platform.PlatformHelper;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// visual copy, the real stack stays in the inventory
public final class ThrownWeapon extends Entity {
	private static final EntityDataAccessor<ItemStack> ITEM = SynchedEntityData.defineId(ThrownWeapon.class, EntityDataSerializers.ITEM_STACK);
	private static final EntityDataAccessor<Float> WIDTH = SynchedEntityData.defineId(ThrownWeapon.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> SPIN = SynchedEntityData.defineId(ThrownWeapon.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> TILT = SynchedEntityData.defineId(ThrownWeapon.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Boolean> RECALL = SynchedEntityData.defineId(ThrownWeapon.class, EntityDataSerializers.BOOLEAN);
	// the thrower may not exist on a client yet, so only the id is sent
	private int ownerId;
	private Player owner;
	private Move.Hit hit;
	private Thrower thrower;
	private long until;
	private Vec3 way = Vec3.ZERO;
	private double left;
	private boolean returning;
	private final IntSet struck = new IntOpenHashSet();
	private Vec3 next = Vec3.ZERO;
	private int steps;
	private double flown;
	private double flownBefore;

	public interface Thrower {
		boolean flying(ThrownWeapon weapon);

		boolean canHit(LivingEntity target, Vec3 from);

		void met(List<LivingEntity> targets, IntSet struck, Vec3 way, Strike strike);
	}

	public ThrownWeapon(EntityType<ThrownWeapon> type, Level level) {
		super(type, level);
		noPhysics = true;
	}

	public ThrownWeapon(Player owner, Move.Hit hit, Thrower thrower) {
		this(PlatformHelper.getInstance().thrownWeapon(), owner.level());
		this.owner = owner;
		this.hit = hit;
		this.thrower = thrower;
		int flight = Mth.ceil(hit.area().range() / hit.thrown().speed() * 3);
		until = level().getGameTime() + flight + 100;
		ownerId = owner.getId();
		entityData.set(ITEM, Hits.held(owner, InteractionHand.MAIN_HAND).copy());
		entityData.set(WIDTH, hit.thrown().width());
		entityData.set(SPIN, hit.thrown().spin());
		entityData.set(TILT, hit.thrown().tilt());
		entityData.set(RECALL, hit.thrown().recall());
		// the renderer needs both rotations to find the hand
		setYRot(owner.getYRot());
		setXRot(owner.getXRot());
		setPos(owner.getEyePosition().subtract(0, getBbHeight() / 2, 0));
		way = owner.getLookAngle();
		left = hit.area().range();
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(ITEM, ItemStack.EMPTY).define(WIDTH, 0.8F).define(SPIN, 0F).define(TILT, 0F).define(RECALL, false);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);
		if (key.equals(WIDTH)) refreshDimensions();
	}

	@Override
	public EntityDimensions getDimensions(Pose pose) {
		return EntityDimensions.scalable(entityData.get(WIDTH), entityData.get(WIDTH));
	}

	@Override
	public void tick() {
		super.tick();
		if (level().isClientSide) {
			flownBefore = flown;
			if (steps == 0) return;
			Vec3 to = position().lerp(next, 1.0 / steps--);
			flown += to.distanceTo(position());
			setPos(to);
		// a copy made by a dimension change has no thrower
		} else if (thrower != null && thrower.flying(this)) {
			fly();
		} else {
			discard();
		}
	}

	public boolean lasts() {
		return ItemStack.isSameItem(Hits.held(owner, InteractionHand.MAIN_HAND), item()) && owner.isAlive() && !owner.isSpectator()
			&& !isRemoved() && level() == owner.level() && level().getGameTime() < until;
	}

	private void fly() {
		Move.Thrown thrown = hit.thrown();
		double half = getBbHeight() / 2;
		Vec3 from = position().add(0, half, 0);
		Vec3 to;
		boolean ends;
		if (returning) {
			Vec3 chest = new Vec3(owner.getX(), owner.getY(0.6), owner.getZ());
			double distance = from.distanceTo(chest);
			ends = distance <= thrown.speed();
			to = ends ? chest : from.lerp(chest, thrown.speed() / distance);
		} else {
			Vec3 ahead = from.add(way.scale(Math.min(thrown.speed(), left)));
			BlockHitResult wall = level().clip(new ClipContext(from, ahead, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
			to = wall.getLocation();
			ends = left <= thrown.speed() || wall.getType() != HitResult.Type.MISS;
			left -= thrown.speed();
		}
		List<LivingEntity> met = met(from, to);
		Map<Integer, Vec3> points = new HashMap<>();
		for (LivingEntity target : met) points.put(target.getId(), touch(target, from, to));
		int room = thrown.pierce() - struck.size();
		if (!returning && thrown.pierce() > 0 && met.size() >= room) {
			met = met.subList(0, room);
			to = points.get(met.getLast().getId());
			ends = true;
		}
		Vec3 way = to.subtract(from);
		thrower.met(met, struck, way, new Strike(points, way, thrown.speed() * 20));
		if (isRemoved()) return;
		setPos(to.subtract(0, half, 0));
		if (!ends) return;
		if (returning || !thrown.returns()) discard();
		turn();
	}

	public void recall() {
		if (canRecall()) turn();
	}

	private void turn() {
		returning = true;
		struck.clear();
		entityData.set(RECALL, false);
	}

	private List<LivingEntity> met(Vec3 from, Vec3 to) {
		return level().getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(getBbWidth() / 2), target -> {
			if (struck.contains(target.getId())) return false;
			Vec3 at = touch(target, from, to);
			return at != null && thrower.canHit(target, at);
		}).stream().sorted(Comparator.comparingDouble(target -> touch(target, from, to).distanceToSqr(from))).limit(Hits.MAX_TARGETS).toList();
	}

	@Nullable
	private Vec3 touch(LivingEntity target, Vec3 from, Vec3 to) {
		return Hits.touch(target.getBoundingBox(), getBbWidth(), from, to);
	}

	@Override
	public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
		next = new Vec3(x, y, z);
		// it moves every tick, vanilla's 3 lerp steps would cut the corner on the turn
		this.steps = 2;
	}

	// the small hitbox would stop rendering after a few blocks
	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		double far = 64 * getViewScale();
		return distance < far * far;
	}

	@Override
	public Packet<ClientGamePacketListener> getAddEntityPacket(ServerEntity entity) {
		return new ClientboundAddEntityPacket(this, entity, ownerId);
	}

	@Override
	public void recreateFromPacket(ClientboundAddEntityPacket packet) {
		super.recreateFromPacket(packet);
		ownerId = packet.getData();
	}

	Move.Hit hit() {
		return hit;
	}

	public int ownerId() {
		return ownerId;
	}

	public boolean canRecall() {
		return entityData.get(RECALL);
	}

	public ItemStack item() {
		return entityData.get(ITEM);
	}

	public double flown(float partialTick) {
		return Mth.lerp(partialTick, flownBefore, flown);
	}

	public float spin() {
		return entityData.get(SPIN);
	}

	public float tilt() {
		return entityData.get(TILT);
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
	}
}
