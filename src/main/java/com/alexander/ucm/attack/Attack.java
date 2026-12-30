package com.alexander.ucm.attack;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.Failures;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Where;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.List;

// start and animation can be null on a client
public record Attack(ResourceLocation id, @Nullable Component name, @Nullable Move.Trigger input, @Nullable Weapon.Items holding,
	@Nullable Weapon.Items offhand, List<After> after, @Nullable CanStart canStart, int priority, int cooldown, @Nullable Charging charging,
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

	public static final class Start {
		private final Where where;
		private final ActionNode body;
		private final int frameSize;
		private final int self;
		private final int level;
		private final int held;
		private int failures;
		@Nullable
		private String firstFailure;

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
			if (failures++ > 0) return;
			firstFailure = e.getMessage();
			Constants.LOGGER.error("UCM attack {} failed, further failures are only counted until the next reload: {}", where, firstFailure);
			Failures.report(e.where(), e.detail());
		}

		public int failures() {
			return failures;
		}

		@Nullable
		public String firstFailure() {
			return firstFailure;
		}
	}

	public boolean fits(Player player) {
		return (holding == null || holding.matches(Hits.held(player, InteractionHand.MAIN_HAND)))
			&& (offhand == null || offhand.matches(Hits.held(player, InteractionHand.OFF_HAND)));
	}

	boolean asksFor(ItemStack stack) {
		return holding != null && holding.matches(stack) || offhand != null && offhand.matches(stack);
	}

	public boolean ready(Chain chain) {
		Chain.Current current = chain.current();
		boolean running = current != null && current.running();
		if (chain.coolingDown(id) || cooldown > 0 && running && current.attack().equals(id)) return false;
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

	int exact(ItemStack main) {
		if (holding == null) return 0;
		return Math.max(holding.exact(main), holding.ids().contains(main.getItem()) ? 2 : 1);
	}

	public ResourceLocation file() {
		return id.withPrefix(Attacks.ATTACKS);
	}
}
