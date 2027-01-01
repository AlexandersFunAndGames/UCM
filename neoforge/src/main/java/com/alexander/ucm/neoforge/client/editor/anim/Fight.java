package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.AnimationCarry;
import com.alexander.ucm.anim.AnimationSkip;
import com.alexander.ucm.anim.HitboxRow;
import com.alexander.ucm.anim.Pass;
import com.alexander.ucm.anim.RowCarry;
import com.alexander.ucm.editor.anim.Dummy;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.editor.anim.Target;
import com.alexander.ucm.editor.anim.Walk;
import com.alexander.ucm.move.Blade;
import com.alexander.ucm.move.Carry;
import com.alexander.ucm.move.HitValues;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Strike;
import com.alexander.ucm.neoforge.client.anim.BladeSampler;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// plays the attack against real mobs once and remembers it, scrubbing only looks things up
final class Fight {
	// they still fall once the animation is over
	static final int AFTER = 60;
	private static final int IFRAMES = 10, RED = 10;
	// what vanilla pushes for any hit
	private static final double PUSH = 0.4;

	private final List<Act> acts;
	private final PreviewPlayer player;
	private final LivingEntity you;
	private final EntityDimensions size;
	private final boolean armed;
	private final List<Fighter> fighters;
	private final Map<Integer, RowCarry> carries = new HashMap<>();
	private final Map<Hitbox, Float> touches = new HashMap<>();
	private final Map<Hitbox, Float> caught = new HashMap<>();
	private final Map<Hitbox, Set<Fighter>> struck = new HashMap<>();
	private final List<Landed> landed = new ArrayList<>();
	final List<Blow> blows = new ArrayList<>();

	private record Hitbox(int start, Rows.Spot spot) {
	}

	// what the game does besides moving the target, its effect and the attacker's freeze
	record Blow(int tick, LivingEntity mob, @Nullable ResourceLocation effect, HitValues told, @Nullable ResourceLocation weapon, int freeze) {
	}

	private record Landed(Act act, int tick) {
	}

	private static final class Fighter {
		private final LivingEntity mob;
		private final List<Vec3> spots = new ArrayList<>();
		private final List<Integer> touched = new ArrayList<>();
		private int hurt = -IFRAMES;

		private Fighter(LivingEntity mob, Vec3 at) {
			this.mob = mob;
			mob.setPos(at);
			mob.setDeltaMovement(Walk.STANDING);
			mob.setOnGround(true);
			spots.add(at);
		}
	}

	// you only stands in for the attacker, carrying needs something with a place in the same level
	Fight(List<Act> acts, PreviewPlayer player, LivingEntity you, EntityDimensions size, boolean armed, Map<LivingEntity, Vec3> mobs) {
		this.acts = acts;
		this.player = player;
		this.you = you;
		this.size = size;
		this.armed = armed;
		fighters = mobs.entrySet().stream().map(entry -> new Fighter(entry.getKey(), entry.getValue())).toList();
		you.setPos(new Vec3(ThirdPersonView.ahead(spot(0))));
		you.setYRot(0);
		int end = acts.isEmpty() ? 0 : acts.getLast().end();
		for (int tick = 0; tick < end + AFTER; tick++) tick(tick);
	}

	private Vec3 spot(float tick) {
		Act now = acts.getFirst();
		for (Act act : acts) {
			if (act.start() <= tick) now = act;
		}
		return now.spot(tick);
	}

	// like in game: they fall, the hits are checked, you move and then pull along what you carry
	private void tick(int tick) {
		for (Fighter fighter : fighters) fall(fighter.mob);
		for (Act act : acts) {
			if (tick < act.start()) continue;
			for (Map.Entry<Rows.Spot, HitboxRow> entry : act.rows().hitboxes().entrySet()) {
				HitboxRow row = entry.getValue();
				boolean thrown = row.hit().thrown() != null;
				if (thrown && player.getMainHandItem().isEmpty()) continue;
				if ((thrown || row.blade()) && !armed || !thrown && tick >= act.end()) continue;
				hit(act, entry.getKey(), row, tick);
			}
		}
		you.setPos(new Vec3(ThirdPersonView.ahead(spot(tick + 1))));
		for (Act act : acts) {
			RowCarry carry = carries.get(act.start());
			if (carry == null) continue;
			if (tick >= act.end()) {
				carry.clear();
				continue;
			}
			List<AnimationCarry> rows = act.rows().carries();
			carry.tick(you, rows, pass(part(act, tick)));
		}
		for (Fighter fighter : fighters) fighter.spots.add(fighter.mob.position());
	}

	// a landing jumps ahead before anything else runs in that tick
	private static Walk.Span part(Act act, int tick) {
		return act.walk().between(act.played(tick), act.played(tick + 1)).getLast();
	}

	private static Pass pass(Walk.Span part) {
		return new Pass(0, part.from(), part.to());
	}

	// LivingEntity.travel without the ai, it does nothing on a client level
	private static void fall(LivingEntity mob) {
		double drag = mob.onGround() ? 0.546 : 0.91;
		boolean flies = mob instanceof FlyingMob;
		mob.move(MoverType.SELF, mob.getDeltaMovement());
		Vec3 speed = mob.getDeltaMovement();
		double down = flies || mob.noPhysics ? speed.y : speed.y - mob.getGravity();
		down *= flies || mob instanceof FlyingAnimal ? drag : 0.98;
		mob.setDeltaMovement(speed.x * drag, down, speed.z * drag);
		mob.resetFallDistance();
	}

	private void hit(Act act, Rows.Spot spot, HitboxRow row, int tick) {
		Hitbox hitbox = new Hitbox(act.start(), spot);
		Set<Fighter> done = struck.computeIfAbsent(hitbox, h -> new HashSet<>());
		if (row.hit().thrown() != null) {
			thrown(act, hitbox, row, tick, done);
			return;
		}
		Dummy dummy = new Dummy(act.walk(), size);
		Walk.Span part = part(act, tick);
		if (!row.out(pass(part))) return;
		List<Blade> swing = row.blade() ? swing(act, row, part) : List.of();
		for (Fighter fighter : fighters) {
			if (done.contains(fighter)) continue;
			AABB box = fighter.mob.getBoundingBox();
			float time = row.blade() ? dummy.cut(row, part, player.reach(row.hit()), swing, box) : dummy.inside(row, part, box);
			if (Float.isNaN(time)) continue;
			done.add(fighter);
			touches.putIfAbsent(hitbox, time);
			Strike strike = row.blade() ? Strike.of(eye(), 0, 0, swing, player.reach(row.hit()), part.to() - part.from(), Map.of(fighter.mob.getId(), box)) : Strike.NONE;
			if (Carry.canCarry(fighter.mob))
				carries.computeIfAbsent(act.start(), a -> new RowCarry()).add(you, fighter.mob, act.rows().carries(), pass(part));
			land(act, spot, fighter, strike, tick);
		}
	}

	private Vec3 eye() {
		return you.position().add(0, size.eyeHeight(), 0);
	}

	private List<Blade> swing(Act act, HitboxRow row, Walk.Span part) {
		return Hits.scaled(player, BladeSampler.sample(player, Hits.hand(player, row.hit().hand()), act.animation(), act.rows().defaults(),
			part.from(), part.to(), 8));
	}

	private void thrown(Act act, Hitbox hitbox, HitboxRow row, int tick, Set<Fighter> done) {
		float leaves = act.tick(row.from());
		if (tick + 1 <= leaves || leaves > act.end()) return;
		if (act.walk().skips().stream().anyMatch(skip -> row.from() > skip.from() && row.from() < skip.to())) return;
		Vec3 eyes = new Vec3(ThirdPersonView.ahead(act.walk().at(row.from()))).add(0, size.eyeHeight(), 0);
		Target.Thrown path = new Target.Thrown(row.hit(), leaves, eyes,
			at -> new Vec3(ThirdPersonView.ahead(spot(at))).add(0, size.height() * 0.6, 0));
		for (Fighter fighter : fighters) {
			if (done.contains(fighter)) continue;
			float at = path.touched(fighter.mob.getBoundingBox(), tick, tick + 1, caught.getOrDefault(hitbox, path.turns()));
			if (Float.isNaN(at)) continue;
			done.add(fighter);
			touches.putIfAbsent(hitbox, act.walk().reached(act.played(at)));
			if (done.size() == row.hit().thrown().pierce()) caught.put(hitbox, Math.min(at, path.turns()));
			Vec3 met = path.at(at, path.turns()), was = path.at(Math.max(leaves, at - 0.1F), path.turns());
			Strike strike = met == null || was == null ? Strike.NONE
				: new Strike(Map.of(fighter.mob.getId(), met), met.subtract(was), row.hit().thrown().speed() * 20);
			land(act, hitbox.spot, fighter, strike, tick);
		}
	}

	private void land(Act act, Rows.Spot spot, Fighter fighter, Strike strike, int tick) {
		// red for any hit, a function in there can hurt too
		fighter.touched.add(tick);
		landed.add(new Landed(act, tick));
		JsonElement target = act.rows().get(spot, "target");
		run(act, act.rows().get(spot, "actions"), "$" + (target == null ? "target" : target.getAsString()), fighter, strike, tick);
	}

	// only what moves the target, everything else needs the server
	private void run(Act act, @Nullable JsonElement actions, String target, Fighter fighter, Strike strike, int tick) {
		if (actions instanceof JsonArray list) {
			list.forEach(action -> run(act, action, target, fighter, strike, tick));
			return;
		}
		if (!(actions instanceof JsonObject action) || !(action.get("type") instanceof JsonPrimitive type)) return;
		LivingEntity mob = fighter.mob;
		switch (type.getAsString()) {
			case "attack" -> {
				if (!names(action, "target", target)) return;
				boolean through = action.get("ignore_iframes") instanceof JsonPrimitive p && p.getAsBoolean();
				if (!through && tick - fighter.hurt < IFRAMES) return;
				fighter.hurt = tick;
				blow(act, action, fighter.mob, strike, tick);
				double scale = number(act, action, "knockback", 1);
				push(mob, PUSH * scale);
				if (you.getAttributes().hasAttribute(Attributes.ATTACK_KNOCKBACK)) push(mob, you.getAttributeValue(Attributes.ATTACK_KNOCKBACK) / 2 * scale);
				run(act, action.get("landed"), target, fighter, strike, tick);
			}
			case "hurt" -> {
				if (!names(action, "of", target) || tick - fighter.hurt < IFRAMES) return;
				fighter.hurt = tick;
				if (names(action, "attacker", "$this") && pushes(action)) push(mob, PUSH);
			}
			case "knockback" -> {
				if (names(action, "of", target)) push(mob, number(act, action, "strength", 0));
			}
			case "set" -> {
				if (names(action, "of", target) && action.get("property") instanceof JsonPrimitive property) set(act, mob, property.getAsString(), action);
			}
			default -> {
			}
		}
	}

	private void blow(Act act, JsonObject action, LivingEntity mob, Strike strike, int tick) {
		InteractionHand wanted = action.get("hand") instanceof JsonPrimitive p && p.getAsString().equals("off")
			? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
		// a mob hits with what it holds and its own strength
		LivingEntity holder = armed ? player : you;
		InteractionHand hand = armed ? Hits.hand(player, wanted) : wanted;
		double base = armed ? damage(hand) : you.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE) ? you.getAttributeValue(Attributes.ATTACK_DAMAGE) : 0;
		ResourceLocation effect = action.get("effect") instanceof JsonPrimitive p ? Parser.id(p.getAsString(), act.rows().animation().getNamespace()) : null;
		float dealt = (float) (base * number(act, action, "damage", 1));
		blows.add(new Blow(tick, mob, effect, HitValues.of(eye(), mob, strike, dealt, landed.size()),
			Hits.material(holder, hand), (int) number(act, action, "freeze", 0)));
	}

	// the client isn't told what the weapon in hand adds
	private double damage(InteractionHand hand) {
		AttributeInstance damage = new AttributeInstance(Attributes.ATTACK_DAMAGE, changed -> {
		});
		damage.setBaseValue(player.getAttributeBaseValue(Attributes.ATTACK_DAMAGE));
		player.getItemInHand(hand).forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
			if (attribute.equals(Attributes.ATTACK_DAMAGE)) damage.addOrUpdateTransientModifier(modifier);
		});
		return damage.getValue();
	}

	private void set(Act act, LivingEntity mob, String property, JsonObject action) {
		Direction.Axis axis = property.startsWith("motion_") ? Direction.Axis.byName(property.substring(7)) : null;
		if (axis != null) mob.setDeltaMovement(mob.getDeltaMovement().with(axis, number(act, action, "value", mob.getDeltaMovement().get(axis))));
	}

	private void push(LivingEntity mob, double strength) {
		mob.knockback(strength, you.getX() - mob.getX(), you.getZ() - mob.getZ());
	}

	private boolean pushes(JsonObject action) {
		ResourceLocation id = Parser.id(action.get("damage_type") instanceof JsonPrimitive p ? p.getAsString() : "minecraft:generic");
		return id != null && player.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolder(ResourceKey.create(Registries.DAMAGE_TYPE, id))
			.filter(type -> !type.is(DamageTypeTags.NO_KNOCKBACK)).isPresent();
	}

	private static boolean names(JsonObject action, String key, String target) {
		return action.get(key) instanceof JsonPrimitive p && p.getAsString().equals(target);
	}

	private static double number(Act act, JsonObject action, String key, double otherwise) {
		if (!(action.get(key) instanceof JsonPrimitive p)) return otherwise;
		if (p.isNumber()) return p.getAsDouble();
		Float value = p.getAsString().startsWith("$") ? act.rows().defaults().get(p.getAsString().substring(1)) : null;
		return value == null ? otherwise : value;
	}

	// the first hit after that tick, -1 without one
	int hit(Act act, AnimationSkip row, int after) {
		return landed.stream().filter(hit -> hit.act == act && hit.tick > after && row.holds(pass(part(act, hit.tick)))).mapToInt(Landed::tick).min().orElse(-1);
	}

	// the game skips one tick after the hit
	static float skips(Act act, int hit) {
		return act.walk().reached(act.played(hit + 2));
	}

	@Nullable
	Float touched(Act act, Rows.Spot spot) {
		return touches.get(new Hitbox(act.start(), spot));
	}

	@Nullable
	Float turned(Act act, Rows.Spot spot) {
		return caught.get(new Hitbox(act.start(), spot));
	}

	Vec3 spot(int mob, float tick) {
		List<Vec3> spots = fighters.get(mob).spots;
		int from = Mth.clamp((int) tick, 0, spots.size() - 1);
		return spots.get(from).lerp(spots.get(Math.min(from + 1, spots.size() - 1)), Mth.clamp(tick - from, 0, 1));
	}

	boolean isRed(int mob, float tick) {
		return fighters.get(mob).touched.stream().anyMatch(at -> tick >= at && tick < at + RED);
	}
}
