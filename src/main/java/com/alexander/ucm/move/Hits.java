package com.alexander.ucm.move;

import com.alexander.ucm.Constants;
import com.alexander.ucm.ai.ScriptGoal;
import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.anim.NativeMoves;
import com.alexander.ucm.attack.PlayerAttacks;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.effect.Materials;
import com.alexander.ucm.effect.PlayedEffect;
import com.alexander.ucm.mixin.AttributeInstanceAccessor;
import com.alexander.ucm.mixin.LivingEntityAccessor;
import com.alexander.ucm.platform.PlatformHelper;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

public final class Hits {
	public static final int MAX_TARGETS = 32;
	// blocks, the server sees positions later than the client
	public static final double SLACK = 1;
	public static final int MAX_REWIND = 20;
	private static final int INTERPOLATION = 3;
	private static final double TELEPORTED = 8;
	private static final ResourceLocation CREATIVE_REACH = ResourceLocation.withDefaultNamespace("creative_mode_entity_range");
	private static final ResourceLocation DAMAGE = Constants.id("move_damage");
	@Nullable
	private static Move.Hit hit;
	@Nullable
	private static LivingEntity target;
	@Nullable
	private static Vec3 flight;
	private static boolean landed;
	private static boolean scripted;

	public static List<LivingEntity> targets(Player player, List<Move.Area> path) {
		return targets(player, path, e -> canTarget(player, e));
	}

	public static List<LivingEntity> targets(Player player, List<Move.Area> path, Predicate<LivingEntity> wanted) {
		Vec3 eye = player.getEyePosition();
		AABB self = player.getBoundingBox();
		AABB reach = path.stream().map(area -> reach(area, eye, player.getYRot(), self)).reduce(AABB::minmax).orElseThrow();
		Predicate<LivingEntity> inPath = e -> touches(player, path, e.getBoundingBox()) && wanted.test(e);
		return player.level().getEntitiesOfClass(LivingEntity.class, reach, inPath).stream().limit(MAX_TARGETS).toList();
	}

	public static List<LivingEntity> touching(LivingEntity owner, List<Move.Area> path) {
		Vec3 eye = owner.getEyePosition();
		float facing = owner.getYHeadRot();
		AABB self = owner.getBoundingBox();
		AABB reach = path.stream().map(area -> reach(area, eye, facing, self)).reduce(AABB::minmax).orElseThrow();
		List<LivingEntity> found = owner.level().getEntitiesOfClass(LivingEntity.class, reach, e -> e != owner && fighter(e) && e.isAlive() && !e.isSpectator()
			&& path.stream().anyMatch(area -> inside(area, eye, facing, self, e.getBoundingBox())));
		found.sort(Comparator.comparingDouble(e -> e.distanceToSqr(eye)));
		return found;
	}

	public static List<LivingEntity> struck(Player player, List<Blade> swing, double reach) {
		return struck(player, player.getXRot(), swing, reach, e -> canTarget(player, e));
	}

	public static List<LivingEntity> struck(Player player, float pitch, List<Blade> swing, double reach, Predicate<LivingEntity> wanted) {
		Vec3 eye = player.getEyePosition();
		List<LivingEntity> near = player.level().getEntitiesOfClass(LivingEntity.class, new AABB(eye, eye).inflate(reach + 1));
		// wanted can raycast, only ask about entities the blade met
		return struck(eye, pitch, player.getYRot(), scaled(player, swing), reach, near, Entity::getBoundingBox)
			.stream().filter(wanted).limit(MAX_TARGETS).toList();
	}

	public static List<Blade> scaled(Player player, List<Blade> swing) {
		float scale = player.getScale();
		return swing.stream().map(blade -> new Blade(blade.hand().scale(scale), blade.tip().scale(scale))).toList();
	}

	public static <T> List<T> struck(Vec3 eye, float pitch, float yaw, List<Blade> swing, double reach, List<T> near, Function<T, AABB> box) {
		List<T> left = new ArrayList<>(near), struck = new ArrayList<>();
		left.sort(Comparator.comparingDouble(target -> box.apply(target).distanceToSqr(eye)));
		for (Blade swept : Blade.swept(swing, reach)) {
			Blade blade = swept.facing(eye, pitch, yaw);
			left.removeIf(target -> blade.touch(box.apply(target), eye) != null && struck.add(target));
		}
		return struck;
	}

	public static float reach(Player player, @Nullable Weapon weapon, Move.Hit hit) {
		return hit.area().range() > 0 ? hit.area().range() : reach(player, weapon, hit.hand());
	}

	public static float reach(LivingEntity holder, @Nullable Weapon weapon, InteractionHand hand) {
		if (weapon != null && weapon.reach() > 0) return weapon.reach();
		AttributeInstance range = holder instanceof Player player ? handAttribute(player, Attributes.ENTITY_INTERACTION_RANGE, hand)
			: holder.getAttribute(Attributes.ENTITY_INTERACTION_RANGE);
		if (range == null) return (float) Attributes.ENTITY_INTERACTION_RANGE.value().getDefaultValue();
		AttributeModifier creative = range.getModifier(CREATIVE_REACH);
		return (float) (creative == null ? range.getValue() : range.getValue() - creative.amount());
	}

	// the server only knows how far a blade reaches
	public static List<Move.Area> around(Player player, @Nullable Weapon weapon, Move.Hit blade) {
		return List.of(new Move.Area(Move.Shape.BLADE, reach(player, weapon, blade), 0, Vec3.ZERO, Vec3.ZERO, 0, 0));
	}

	public static double attackSpeed(Player player, InteractionHand hand) {
		return handAttribute(player, Attributes.ATTACK_SPEED, hand).getValue();
	}

	public static double damage(Player player, Move.Hit hit) {
		return handAttribute(player, Attributes.ATTACK_DAMAGE, hit.hand()).getValue() * hit.damage();
	}

	public static InteractionHand hand(Player player, InteractionHand wanted) {
		return wanted == InteractionHand.OFF_HAND && PlatformHelper.getInstance().moves(player).twoHanded(player) ? InteractionHand.MAIN_HAND : wanted;
	}

	private static AttributeInstance handAttribute(Player player, Holder<Attribute> attribute, InteractionHand wanted) {
		AttributeInstance current = player.getAttribute(attribute);
		ItemStack main = player.getMainHandItem();
		List<ItemStack> before = ((Swappable) player).ucm$before().stream().filter(stack -> !ItemStack.matches(stack, main)).toList();
		boolean swap = slot(player, hand(player, wanted)) == InteractionHand.OFF_HAND;
		if (!swap && before.isEmpty()) return current;
		AttributeInstance copy = new AttributeInstance(attribute, changed -> {});
		copy.replaceFrom(current);
		if (!before.isEmpty()) catchUp(copy, before, main);
		if (swap) swapModifiers(main, player.getOffhandItem(), changed -> changed.equals(attribute) ? copy : null);
		return copy;
	}

	// vanilla only swaps item modifiers next tick
	private static void catchUp(AttributeInstance stale, List<ItemStack> before, ItemStack main) {
		for (ItemStack stack : before) {
			stack.forEachModifier(EquipmentSlot.MAINHAND, (changed, modifier) -> {
				if (changed.equals(stale.getAttribute())) stale.removeModifier(modifier.id());
			});
		}
		main.forEachModifier(EquipmentSlot.MAINHAND, (changed, modifier) -> {
			if (changed.equals(stale.getAttribute())) stale.addOrUpdateTransientModifier(modifier);
		});
	}

	private static Deque<Runnable> swapModifiers(ItemStack main, ItemStack off, Function<Holder<Attribute>, AttributeInstance> attributes) {
		Deque<Runnable> undo = new ArrayDeque<>();
		BiConsumer<Holder<Attribute>, AttributeModifier> remove = (attribute, modifier) -> change(attributes.apply(attribute), modifier.id(), null, undo);
		BiConsumer<Holder<Attribute>, AttributeModifier> add = (attribute, modifier) -> change(attributes.apply(attribute), modifier.id(), modifier, undo);
		main.forEachModifier(EquipmentSlot.MAINHAND, remove);
		off.forEachModifier(EquipmentSlot.OFFHAND, remove);
		off.forEachModifier(EquipmentSlot.MAINHAND, add);
		main.forEachModifier(EquipmentSlot.OFFHAND, add);
		return undo;
	}

	private static void change(@Nullable AttributeInstance changed, ResourceLocation id, @Nullable AttributeModifier to, Deque<Runnable> undo) {
		// lowering max health mid hit would cut the current health for good
		if (changed == null || changed.getAttribute().is(Attributes.MAX_HEALTH) || changed.getAttribute().is(Attributes.MAX_ABSORPTION)) return;
		// armor or an effect may use the same id
		AttributeModifier before = changed.getModifier(id);
		boolean permanent = ((AttributeInstanceAccessor) changed).ucm$permanentModifiers().containsKey(id);
		changed.removeModifier(id);
		if (to != null) changed.addTransientModifier(to);
		undo.push(() -> {
			changed.removeModifier(id);
			if (permanent) changed.addPermanentModifier(before);
			else if (before != null) changed.addTransientModifier(before);
		});
	}

	private static boolean swapped(LivingEntity holder) {
		return holder instanceof Swappable hands && hands.ucm$swapped();
	}

	// hands are swapped during an off hand hit
	public static InteractionHand slot(LivingEntity holder, InteractionHand hand) {
		return (hand == InteractionHand.MAIN_HAND) != swapped(holder) ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
	}

	public static ItemStack held(LivingEntity holder, InteractionHand hand) {
		return holder.getItemInHand(slot(holder, hand));
	}

	// swap by slot, setItemInHand would bring back a stack that broke
	private static void swapHands(Player player, int slot) {
		Inventory inventory = player.getInventory();
		inventory.offhand.set(0, inventory.items.set(slot, inventory.offhand.getFirst()));
		Swappable hands = (Swappable) player;
		hands.ucm$setSwapped(!hands.ucm$swapped());
	}

	public static boolean touches(Player player, List<Move.Area> path, AABB box) {
		return path.stream().anyMatch(area -> inside(area, player.getEyePosition(), player.getYRot(), player.getBoundingBox(), box));
	}

	public static boolean canTarget(Player player, LivingEntity entity) {
		return targetable(player, entity) && !allied(player, entity);
	}

	public static boolean targetable(Player player, LivingEntity entity) {
		return entity != player && fighter(entity) && entity.isAlive()
			&& (entity.isPickable() || PlatformHelper.getInstance().multipart(entity)) && !entity.isSpectator();
	}

	@Nullable
	public static LivingEntity aimTarget(Player player, Move.Aim aim) {
		LivingEntity locked = LockOn.target(player);
		if (locked != null && canTarget(player, locked) && apart(player, locked) <= aim.range()) return locked;
		return facing(player, player.getViewVector(1), aim.range(), aim.angle(), e -> true);
	}

	// the one closest to where view points, angle is the whole cone
	@Nullable
	public static LivingEntity facing(Player player, Vec3 view, double range, float angle, Predicate<LivingEntity> wanted) {
		Vec3 eye = player.getEyePosition();
		double cone = Math.cos(angle / 2 * Mth.DEG_TO_RAD);
		// how close to it the nearest part of it is, 1 is right on it
		ToDoubleFunction<LivingEntity> on = e -> view.dot(closest(e.getBoundingBox(),
			eye.add(view.scale(e.getBoundingBox().getCenter().distanceTo(eye)))).subtract(eye).normalize());
		return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(range), e -> canTarget(player, e) && wanted.test(e)
				&& !e.isInvisibleTo(player) && apart(player, e) <= range && on.applyAsDouble(e) >= cone && seen(player, e))
			.stream().max(Comparator.comparingDouble(on)).orElse(null);
	}

	// between their boxes
	public static double apart(Entity from, Entity to) {
		AABB a = from.getBoundingBox(), b = to.getBoundingBox();
		return new Vec3(Math.max(0, Math.max(a.minX - b.maxX, b.minX - a.maxX)), Math.max(0, Math.max(a.minY - b.maxY, b.minY - a.maxY)),
			Math.max(0, Math.max(a.minZ - b.maxZ, b.minZ - a.maxZ))).length();
	}

	public static boolean allied(LivingEntity attacker, LivingEntity entity) {
		return attacker.isAlliedTo(entity) || entity.isAlliedTo(attacker) || attacker.isPassengerOfSameVehicle(entity);
	}

	public static boolean fighter(Entity entity) {
		return entity instanceof LivingEntity && !(entity instanceof ArmorStand);
	}

	public static AABB reach(Move.Area area, Vec3 eye, float yaw, AABB self) {
		Vec3 from = eye.add(turned(area.offset(), yaw));
		double reach = area.reach();
		return switch (area.shape()) {
			case SPHERE, BLADE, THROWN -> new AABB(from, from).inflate(reach);
			case ARC -> new AABB(from.x - reach, self.minY + area.offset().y, from.z - reach,
				from.x + reach, self.minY + area.offset().y + area.tall(self.getYsize()), from.z + reach);
			case BOX -> new AABB(from, from).inflate(reach, area.size().y / 2, reach);
		};
	}

	// offset is forward, up, right
	private static Vec3 turned(Vec3 offset, float yaw) {
		double sin = Math.sin(yaw * Mth.DEG_TO_RAD), cos = Math.cos(yaw * Mth.DEG_TO_RAD);
		return new Vec3(-sin * offset.x - cos * offset.z, offset.y, cos * offset.x - sin * offset.z);
	}

	public static boolean inside(Move.Area area, Vec3 eye, float yaw, AABB self, AABB box) {
		Vec3 from = eye.add(turned(area.offset(), yaw));
		float facing = yaw + area.yaw();
		return switch (area.shape()) {
			// BLADE and THROWN check the shape elsewhere
			case SPHERE, BLADE, THROWN -> closest(box, from).distanceToSqr(from) <= area.range() * area.range();
			case ARC -> box.maxY >= self.minY + area.offset().y
				&& box.minY <= self.minY + area.offset().y + area.tall(self.getYsize())
				&& arc(area, from, facing, box);
			case BOX -> box(area, from, facing, box);
		};
	}

	private static boolean arc(Move.Area area, Vec3 eye, float yaw, AABB box) {
		double x = Mth.clamp(eye.x, box.minX, box.maxX) - eye.x;
		double z = Mth.clamp(eye.z, box.minZ, box.maxZ) - eye.z;
		double range = area.range();
		if (x * x + z * z > range * range) return false;
		if (x == 0 && z == 0) return true;
		float half = area.angle() / 2;
		if (Math.abs(Mth.wrapDegrees(Mth.atan2(-x, z) * Mth.RAD_TO_DEG - yaw)) <= half) return true;
		return ray(eye, yaw - half, box, range) || ray(eye, yaw + half, box, range);
	}

	private static boolean ray(Vec3 eye, float yaw, AABB box, double range) {
		double angle = yaw * Mth.DEG_TO_RAD;
		double[] t = {0, range};
		return slab(eye.x, -Math.sin(angle), box.minX, box.maxX, t) && slab(eye.z, Math.cos(angle), box.minZ, box.maxZ, t);
	}

	private static boolean slab(double origin, double dir, double min, double max, double[] t) {
		if (Math.abs(dir) < 1.0E-7) return origin >= min && origin <= max;
		double a = (min - origin) / dir;
		double b = (max - origin) / dir;
		t[0] = Math.max(t[0], Math.min(a, b));
		t[1] = Math.min(t[1], Math.max(a, b));
		return t[0] <= t[1];
	}

	private static boolean box(Move.Area area, Vec3 eye, float yaw, AABB box) {
		Vec3 size = area.size();
		if (box.maxY < eye.y - size.y / 2 || box.minY > eye.y + size.y / 2) return false;
		double angle = yaw * Mth.DEG_TO_RAD;
		double fx = -Math.sin(angle);
		double fz = Math.cos(angle);
		double rx = -fz;
		double rz = fx;
		double w = size.x / 2;
		double d = size.z / 2;
		double hx = box.getXsize() / 2;
		double hz = box.getZsize() / 2;
		double ox = (box.minX + box.maxX) / 2 - eye.x - fx * d;
		double oz = (box.minZ + box.maxZ) / 2 - eye.z - fz * d;
		return Math.abs(ox * fx + oz * fz) <= d + hx * Math.abs(fx) + hz * Math.abs(fz)
			&& Math.abs(ox * rx + oz * rz) <= w + hx * Math.abs(rx) + hz * Math.abs(rz)
			&& Math.abs(ox) <= hx + w * Math.abs(rx) + d * Math.abs(fx)
			&& Math.abs(oz) <= hz + w * Math.abs(rz) + d * Math.abs(fz);
	}

	private static Vec3 closest(AABB box, Vec3 point) {
		return new Vec3(Mth.clamp(point.x, box.minX, box.maxX), Mth.clamp(point.y, box.minY, box.maxY), Mth.clamp(point.z, box.minZ, box.maxZ));
	}

	// where the player may still see it
	static List<AABB> past(Player player, LivingEntity target) {
		int behind = PlayerAttacks.roundTrip(player) + INTERPOLATION + target.getType().updateInterval();
		return past(target, player instanceof ServerPlayer ? Math.min(behind, PlatformHelper.getInstance().hitRewind()) : 0);
	}

	static List<AABB> past(LivingEntity entity, int ticks) {
		List<AABB> boxes = new ArrayList<>();
		Vec3 now = entity.position(), last = now;
		for (int i = 1; i <= ticks; i++) {
			Vec3 pos = ((Rewindable) entity).ucm$was(i);
			if (pos == null || pos.distanceToSqr(last) > TELEPORTED * TELEPORTED) break;
			if (!pos.equals(last)) boxes.add(entity.getBoundingBox().move(pos.subtract(now)));
			last = pos;
		}
		return boxes;
	}

	public static boolean seen(LivingEntity attacker, LivingEntity entity) {
		return seen(attacker, entity.getBoundingBox());
	}

	static boolean seen(LivingEntity attacker, AABB box) {
		return seen(attacker, attacker.getEyePosition(), box);
	}

	public static boolean seen(LivingEntity attacker, Vec3 from, AABB box) {
		return clear(attacker, from, box.getCenter()) || clear(attacker, from, closest(box, from));
	}

	private static boolean clear(LivingEntity attacker, Vec3 from, Vec3 to) {
		return attacker.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, attacker))
			.getType() == HitResult.Type.MISS;
	}

	public static boolean along(Player player, Move.Hit hit, double reach, AABB box, double slack) {
		return along(player.getEyePosition(), hit, reach, box, slack);
	}

	public static boolean along(Vec3 eye, Move.Hit hit, double reach, AABB box, double slack) {
		double share = Mth.clamp(closest(box, eye).distanceTo(eye) / reach, 0, 1);
		return share >= hit.from() - slack / reach && share <= hit.to() + slack / reach;
	}

	@Nullable
	public static Vec3 touch(AABB target, double width, Vec3 from, Vec3 to) {
		AABB box = target.inflate(width / 2);
		return box.contains(from) ? from : box.clip(from, to).orElse(null);
	}

	public static boolean touched(Player player, Move.Hit hit, List<Move.Area> path, LivingEntity target, boolean throughWalls) {
		AABB box = target.getBoundingBox();
		if (touches(player, hit, path, box, 0) && (throughWalls || seen(player, box))) return true;
		// the client only hears the target's position every few ticks
		List<AABB> past = past(player, target);
		// it may have gone around a corner since
		return touches(player, hit, path, box, SLACK) && (throughWalls || seen(player, box))
			|| past.stream().anyMatch(was -> touches(player, hit, path, was, 0) && (throughWalls || seen(player, was)));
	}

	private static boolean touches(Player player, Move.Hit hit, List<Move.Area> path, AABB box, double slack) {
		if (path.isEmpty()) return false;
		Move.Area area = path.getFirst();
		return (area.shape() != Move.Shape.BLADE || along(player, hit, area.range(), box, slack)) && touches(player, path, box.inflate(slack));
	}

	// Player.attack keeps enchantments, durability, stats and events
	public static boolean attack(Player player, LivingEntity entity, Move.Hit with, boolean first, @Nullable Vec3 along, Strike strike) {
		if (with.ignoreIframes()) entity.invulnerableTime = 0;
		AttributeInstance damage = player.getAttribute(Attributes.ATTACK_DAMAGE);
		AttributeModifier outerDamage = damage.getModifier(DAMAGE);
		boolean open = with.interrupt() != null && open(entity);
		float scale = scale(with, open, first);
		Move.Hit outerHit = hit;
		LivingEntity outerTarget = target;
		Vec3 outerFlight = flight;
		boolean outerLanded = landed;
		hit = with;
		target = entity;
		flight = along;
		landed = false;
		// before the hit, it can break the weapon
		ResourceLocation weapon = material(player, hand(player, with.hand()));
		// a nested hit may have swapped the hands already
		boolean swap = slot(player, hand(player, with.hand())) == InteractionHand.OFF_HAND;
		int slot = player.getInventory().selected;
		Deque<Runnable> undo = swap
			? swapModifiers(player.getMainHandItem(), player.getOffhandItem(), player.getAttributes()::getInstance) : new ArrayDeque<>();
		if (swap) swapHands(player, slot);
		float health = entity.getHealth() + entity.getAbsorptionAmount();
		float dealt;
		boolean hurt;
		try {
			if (scale > 0) {
				damage.addOrUpdateTransientModifier(new AttributeModifier(DAMAGE, scale - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
				// full attack strength, the attack's own timing already paced the swing
				((LivingEntityAccessor) player).ucm$setAttackStrengthTicker(Integer.MAX_VALUE / 2);
				player.attack(entity);
			} else if (PlatformHelper.getInstance().canAttack(player, entity) && entity.isAttackable() && !entity.skipAttackInteraction(player)) {
				// Player.attack never calls hurt at 0 damage, and Player.hurt refuses exactly 0
				landed = entity.hurt(player.damageSources().playerAttack(player), Float.MIN_VALUE);
				if (landed) player.setLastHurtMob(entity);
			}
			hurt = landed;
			dealt = health - entity.getHealth() - entity.getAbsorptionAmount();
		} finally {
			hit = outerHit;
			target = outerTarget;
			flight = outerFlight;
			landed = outerLanded;
			damage.removeModifier(DAMAGE);
			if (outerDamage != null) damage.addTransientModifier(outerDamage);
			if (swap) swapHands(player, slot);
			undo.forEach(Runnable::run);
			player.resetAttackStrengthTicker();
		}
		if (!swapped(player)) {
			List<Runnable> waiting = ((Swappable) player).ucm$waiting();
			List<Runnable> queued = List.copyOf(waiting);
			waiting.clear();
			queued.forEach(Runnable::run);
		}
		if (hurt) land(player, entity, with, weapon, open, dealt, strike);
		return hurt;
	}

	public static boolean attack(Mob mob, LivingEntity entity, Move.Hit with, boolean first) {
		if (with.ignoreIframes()) entity.invulnerableTime = 0;
		AttributeInstance damage = mob.getAttribute(Attributes.ATTACK_DAMAGE);
		AttributeModifier outerDamage = damage.getModifier(DAMAGE);
		boolean open = with.interrupt() != null && open(entity);
		Move.Hit outerHit = hit;
		LivingEntity outerTarget = target;
		Vec3 outerFlight = flight;
		hit = with;
		target = entity;
		flight = null;
		ResourceLocation weapon = material(mob, with.hand());
		float health = entity.getHealth() + entity.getAbsorptionAmount();
		float dealt;
		boolean hurt;
		try {
			// Player.hurt refuses exactly 0, and a 0 damage stun has to land
			damage.addOrUpdateTransientModifier(new AttributeModifier(DAMAGE,
				Math.max(scale(with, open, first), 1.0E-6) - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
			hurt = mob.doHurtTarget(entity);
			dealt = health - entity.getHealth() - entity.getAbsorptionAmount();
		} finally {
			hit = outerHit;
			target = outerTarget;
			flight = outerFlight;
			damage.removeModifier(DAMAGE);
			if (outerDamage != null) damage.addTransientModifier(outerDamage);
		}
		if (hurt) land(mob, entity, with, weapon, open, dealt, Strike.NONE);
		return hurt;
	}

	private static ResourceLocation material(LivingEntity attacker, InteractionHand hand) {
		ResourceLocation material = Materials.of(held(attacker, hand));
		return material != null ? material : Materials.NONE;
	}

	private static float scale(Move.Hit hit, boolean open, boolean first) {
		return hit.damage() * (open ? hit.interrupt().damage() : 1) * (first ? 1 : hit.cleave());
	}

	private static void land(LivingEntity attacker, LivingEntity entity, Move.Hit hit, ResourceLocation weapon, boolean open,
		float dealt, Strike strike) {
		int hitstun = hit.hitstun();
		if (open) {
			Move.Interrupt interrupt = hit.interrupt();
			hitstun = Math.max(hitstun, interrupt.hitstun());
			// only the stun packet cancels a player's attack client side
			if (entity instanceof Player) hitstun = Math.max(hitstun, 1);
			if (entity instanceof Mob mob && mob.isAlive()) ScriptGoal.interrupt(mob);
			feedback(attacker, entity, interrupt.sound(), interrupt.particle());
		}
		feedback(attacker, entity, hit.sound(), hit.particle());
		if (hit.effect() != null) play(hit.effect(), attacker, entity, weapon, Math.max(0, dealt), strike);
		if (hitstun > 0) stun(entity, hitstun);
	}

	private static void feedback(LivingEntity attacker, LivingEntity entity, @Nullable Move.Sound sound, @Nullable ResourceLocation id) {
		ServerLevel level = (ServerLevel) entity.level();
		if (sound != null) level.playSound(null, entity.getX(), entity.getY(), entity.getZ(),
			sound.event(), attacker.getSoundSource(), sound.volume(), sound.pitch());
		if (id != null && BuiltInRegistries.PARTICLE_TYPE.get(id) instanceof SimpleParticleType particle) {
			level.sendParticles(particle, entity.getX(), entity.getY(0.5), entity.getZ(),
				20, entity.getBbWidth() / 2, entity.getBbHeight() / 4, entity.getBbWidth() / 2, 0.3);
		}
	}

	private static void play(EffectFile effect, LivingEntity attacker, LivingEntity entity, ResourceLocation weapon, float dealt,
		Strike strike) {
		AABB box = entity.getBoundingBox();
		Vec3 eye = attacker.getEyePosition(), middle = box.getCenter();
		Vec3 at = box.clip(eye, middle).orElse(middle), dir = middle.subtract(eye).normalize();
		float speed = 0;
		Vec3 met = strike.points().get(entity.getId());
		if (met != null) {
			// the client may see it somewhere else
			at = closest(box.inflate(0.5), met);
			dir = strike.dir();
			speed = strike.speed();
		}
		Vec3 normal = at.subtract(middle).multiply(1, 0, 1).normalize();
		Map<String, Float> values = new HashMap<>(Map.of("damage", dealt, "health_share", Mth.clamp(dealt / entity.getMaxHealth(), 0, 1),
			"killed", entity.isDeadOrDying() ? 1F : 0F, "speed", speed,
			"dir_x", (float) dir.x, "dir_y", (float) dir.y, "dir_z", (float) dir.z,
			"normal_x", (float) normal.x, "normal_y", (float) normal.y, "normal_z", (float) normal.z));
		values.put("combo", (float) Combo.of(attacker).hits());
		values.keySet().retainAll(effect.values().defaults().keySet());
		new PlayedEffect(effect.id(), entity.getId(), at, values, attacker.getId(), weapon).send((ServerLevel) entity.level());
	}

	// interrupts don't cancel native attacks, the stun just freezes them
	public static boolean open(LivingEntity entity) {
		if (entity instanceof Player player) return PlayerAttacks.winding(player);
		if (!(entity instanceof Mob mob)) return false;
		if (ScriptGoal.winding(mob)) return true;
		try {
			return NativeMoves.playing(mob, null);
		} catch (NativeMoves.MoveException e) {
			return false;
		}
	}

	public static boolean attacking() {
		return hit != null;
	}

	// a script block hits on purpose, a state that prevents attacks lets it through
	public static void scripted(Runnable hurts) {
		boolean outer = scripted;
		scripted = true;
		try {
			hurts.run();
		} finally {
			scripted = outer;
		}
	}

	public static boolean scripted() {
		return scripted || attacking();
	}

	public static void landed(Entity entity, boolean hurt) {
		if (entity == target) landed = hurt;
	}

	@Nullable
	public static Boolean crit() {
		return hit != null ? hit.crit() : null;
	}

	// knockback isn't an attribute, scaled in the event
	public static float knockback(LivingEntity entity, float strength) {
		return hit != null && entity == target ? strength * hit.knockback() : strength;
	}

	@Nullable
	public static Vec3 flight(LivingEntity entity) {
		return entity == target ? flight : null;
	}

	public static boolean slows(Player player) {
		return flight == null || player.level().isClientSide;
	}

	public static void stun(LivingEntity entity, int ticks) {
		Stunnable stunnable = (Stunnable) entity;
		long until = entity.level().getGameTime() + ticks;
		if (until <= stunnable.ucm$stunnedUntil()) return;
		stunnable.ucm$setStunnedUntil(until);
		if (entity instanceof Mob mob) mob.getNavigation().stop();
		// nothing else resets the swell while the ai is frozen
		if (entity instanceof Creeper creeper) creeper.setSwellDir(-1);
		if (entity instanceof ServerPlayer player) {
			Animator.dropEnded(player, null);
			PlayerAttacks.interrupt(player);
			PlatformHelper.getInstance().stun(player, ticks);
		}
	}

	public static boolean stunned(LivingEntity entity) {
		return ((Stunnable) entity).ucm$stunnedUntil() > entity.level().getGameTime();
	}

	private Hits() {
	}
}
