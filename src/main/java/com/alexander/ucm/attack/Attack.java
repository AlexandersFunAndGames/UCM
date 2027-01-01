package com.alexander.ucm.attack;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.CountedScript;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.Failures;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Where;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.List;

// start and animation can be null on a client
public record Attack(ResourceLocation id, @Nullable Component name, @Nullable Component description, @Nullable Move.Trigger input,
	@Nullable Weapon.Items holding, @Nullable Weapon.Items offhand, List<After> after, @Nullable CanStart canStart, boolean vanillaAttack, int priority, int cooldown, @Nullable Charging charging,
	@Nullable Play animation, @Nullable Start start) {
	static final String COMBO = "combo";
	static final String WINDUP = "windup";

	public record After(ResourceLocation attack, String window) {
	}

	public record Charging(ResourceLocation animation, int after, Moves.View firstPerson) {
	}

	public record Play(ResourceLocation animation, float speed, boolean swingTime,
		InteractionHand hand, Moves.View firstPerson, boolean lean, int fadeIn, int fadeOut, @Nullable Animation.Loop loop, double duration) {
	}

	public static final class Start extends CountedScript {
		private final Where where;
		private final ActionNode body;
		private final int frameSize;
		private final int self;
		private final int level;
		private final int held;

		public Start(Where where, ActionNode body, int frameSize, int self, int level, int held) {
			this.where = where;
			this.body = body;
			this.frameSize = frameSize;
			this.self = self;
			this.level = level;
			this.held = held;
		}

		void run(Player player, @Nullable PlayerAttacks.Run own, int held) {
			Ctx c = new Ctx(frameSize, PlatformHelper.getInstance().stepBudget());
			c.obj(self, player);
			c.obj(level, player.level());
			c.num(this.held, held);
			c.attack(own);
			try {
				body.run(c);
			} catch (ScriptException e) {
				fail(e);
			}
		}

		void fail(ScriptException e) {
			if (countFailure("attack", where, e.getMessage())) Failures.report(e.where(), e.detail());
		}
	}

	public boolean fits(Player player) {
		return (holding == null || holding.matches(Hits.held(player, InteractionHand.MAIN_HAND)))
			&& (offhand == null || offhand.matches(Hits.held(player, InteractionHand.OFF_HAND)));
	}

	boolean asksFor(ItemStack stack) {
		return holding != null && holding.matches(stack) && (canStart == null || canStart.allows(stack, EquipmentSlot.MAINHAND))
			|| offhand != null && offhand.matches(stack) && (canStart == null || canStart.allows(stack, EquipmentSlot.OFFHAND));
	}

	// the other one never gets its turn with this item in the main hand, apart from cooldowns
	boolean replaces(Attack other, ItemStack stack) {
		if (input == null || !input.equals(other.input) || offhand != null || holding != null && !holding.matches(stack)) return false;
		if (canStart != null && !(canStart.onlyItem() && canStart.allows(stack, EquipmentSlot.MAINHAND))) return false;
		return after.isEmpty() == other.after.isEmpty() && after.containsAll(other.after);
	}

	public boolean ready(Chain chain) {
		Chain.Current current = chain.current();
		boolean running = current != null && current.running();
		if (chain.coolingDown(id) || cooldown > 0 && running && current.attack().equals(id)) return false;
		return follows(chain);
	}

	// ready apart from the cooldown
	public boolean follows(Chain chain) {
		Chain.Current current = chain.current();
		boolean running = current != null && current.running();
		if (after.isEmpty()) return !running || chain.open(COMBO);
		if (current == null) return false;
		for (After each : after) {
			if (each.attack.equals(current.attack()) && chain.open(each.window)) return true;
		}
		return false;
	}

	public boolean canStart(Player player, int held) {
		return canStart == null || canStart.test(player, held);
	}

	// for checks that run every tick
	boolean canStartQuietly(Player player, int held) {
		return canStart == null || canStart.testQuietly(player, held);
	}

	int exact(ItemStack main) {
		if (holding == null) return 0;
		return Math.max(holding.exact(main), holding.ids().contains(main.getItem()) ? 2 : 1);
	}

	public ResourceLocation file() {
		return id.withPrefix(Attacks.ATTACKS);
	}
}
