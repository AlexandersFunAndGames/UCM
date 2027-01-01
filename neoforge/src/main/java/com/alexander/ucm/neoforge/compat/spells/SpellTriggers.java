package com.alexander.ucm.neoforge.compat.spells;

import com.alexander.ucm.Constants;
import com.alexander.ucm.attack.PlayerAttacks;
import com.alexander.ucm.event.Trigger;
import com.alexander.ucm.neoforge.UCMConfig;
import com.alexander.ucm.script.Frame;
import com.alexander.ucm.script.ValueType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.function.BiConsumer;

public final class SpellTriggers {
	public static final Trigger SPELL_START = Trigger.cancellable(ValueType.LIVING);
	public static final Trigger.Var START_SPELL = SPELL_START.input("spell", ValueType.STRING);
	// $level is already the dimension
	public static final Trigger.Var START_LEVEL = SPELL_START.input("spell_level", ValueType.NUMBER);
	public static final Trigger.Var START_LENGTH = SPELL_START.input("length", ValueType.NUMBER);

	public static final Trigger SPELL_CAST = new Trigger(ValueType.LIVING);
	public static final Trigger.Var CAST_SPELL = SPELL_CAST.input("spell", ValueType.STRING);
	public static final Trigger.Var CAST_LEVEL = SPELL_CAST.input("spell_level", ValueType.NUMBER);

	public static final Trigger SPELL_END = new Trigger(ValueType.LIVING);
	public static final Trigger.Var END_SPELL = SPELL_END.input("spell", ValueType.STRING);
	public static final Trigger.Var END_FINISHED = SPELL_END.input("finished", ValueType.BOOLEAN);

	private static boolean firing;

	public static void register(BiConsumer<ResourceLocation, Trigger> registry) {
		registry.accept(Constants.id("spell_start"), SPELL_START);
		registry.accept(Constants.id("spell_cast"), SPELL_CAST);
		registry.accept(Constants.id("spell_end"), SPELL_END);
	}

	// true when a script canceled it
	public static boolean start(LivingEntity caster, ResourceLocation spell, int level, int castTicks) {
		boolean fromScript = SpellBlocks.casting();
		Frame frame = SPELL_START.frame(caster);
		if (frame != null) {
			frame.obj(START_SPELL.slot(), spell.toString());
			frame.num(START_LEVEL.slot(), level);
			frame.num(START_LENGTH.slot(), castTicks / 20.0);
			if (fire(SPELL_START, caster, frame)) return true;
		}
		// an attack's own cast_spell block mustn't stop it
		if (!fromScript && castTicks > 0 && caster instanceof Player player) PlayerAttacks.stop(player);
		return false;
	}

	public static void cast(LivingEntity caster, ResourceLocation spell, int level) {
		Frame frame = SPELL_CAST.frame(caster);
		if (frame == null) return;
		frame.obj(CAST_SPELL.slot(), spell.toString());
		frame.num(CAST_LEVEL.slot(), level);
		fire(SPELL_CAST, caster, frame);
	}

	public static void end(LivingEntity caster, ResourceLocation spell, boolean finished) {
		Frame frame = SPELL_END.frame(caster);
		if (frame == null) return;
		frame.obj(END_SPELL.slot(), spell.toString());
		frame.num(END_FINISHED.slot(), finished ? 1 : 0);
		fire(SPELL_END, caster, frame);
	}

	private static boolean fire(Trigger trigger, LivingEntity caster, Frame frame) {
		boolean before = firing;
		firing = true;
		try {
			return trigger.fire(caster, frame, UCMConfig.STEP_BUDGET.getAsInt());
		} finally {
			firing = before;
		}
	}

	// the running spell isn't done starting or ending yet
	static boolean firing() {
		return firing;
	}

	private SpellTriggers() {
	}
}
