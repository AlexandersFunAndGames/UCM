package com.alexander.ucm.attack;

import com.alexander.ucm.Constants;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.CountedScript;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.Expr;
import com.alexander.ucm.script.Failures;
import com.alexander.ucm.script.NodeSpec;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.Compiler;
import com.alexander.ucm.script.compile.LoadError;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class CanStart extends CountedScript {
	private static final ResourceLocation AND = Constants.id("and"), RANDOM = Constants.id("random");
	private static final ResourceLocation HELD_ITEM = Constants.id("held_item"), EQUIPPED = Constants.id("equipped");

	private final Where where;
	private final BoolNode check;
	private final int frameSize;
	private final int self;
	private final int level;
	private final int held;
	private final Map<EquipmentSlot, List<ItemCheck>> items;
	private final boolean onlyItem;

	private record ItemCheck(BoolNode check, int frameSize, int item) {
		boolean test(ItemStack stack) {
			Ctx c = new Ctx(frameSize, PlatformHelper.getInstance().stepBudget());
			c.obj(item, stack);
			try {
				return check.eval(c);
			} catch (ScriptException e) {
				return false;
			}
		}
	}

	private CanStart(Where where, BoolNode check, int frameSize, int self, int level, int held, Map<EquipmentSlot, List<ItemCheck>> items, boolean onlyItem) {
		this.where = where;
		this.check = check;
		this.frameSize = frameSize;
		this.self = self;
		this.level = level;
		this.held = held;
		this.items = items;
		this.onlyItem = onlyItem;
	}

	// compiled for both sides, so no functions or stored data, those only exist on the server
	@Nullable
	static CanStart compile(Expr expr, @Nullable HolderLookup.Provider registries, @Nullable Set<ResourceLocation> stateFiles, List<LoadError> errors) {
		Compiler compiler = new Compiler(expr.where().file(), Side.COMMON, registries, Map.of(), Map.of(), Map.of(), Map.of(), Set.of(), Map.of(), Set.of(),
			Map.of(), Set.of(), stateFiles, Set.of(), errors);
		int self = compiler.declareContext("this", ValueType.PLAYER);
		int level = compiler.declareContext("level", ValueType.LEVEL);
		int held = compiler.declareContext("held", ValueType.NUMBER);
		BoolNode check = (BoolNode) compiler.value(expr, ValueType.BOOLEAN);
		if (compiler.failed()) return null;
		Map<EquipmentSlot, List<ItemCheck>> items = Map.of(EquipmentSlot.MAINHAND, itemChecks(expr, EquipmentSlot.MAINHAND, registries),
			EquipmentSlot.OFFHAND, itemChecks(expr, EquipmentSlot.OFFHAND, registries));
		return new CanStart(expr.where(), check, compiler.frameSize(), self, level, held, items,
			items.get(EquipmentSlot.MAINHAND).size() == parts(expr));
	}

	// the parts that only look at the item in that hand, everything else changes while you play
	private static List<ItemCheck> itemChecks(Expr expr, EquipmentSlot hand, @Nullable HolderLookup.Provider registries) {
		if (expr instanceof NodeSpec node && node.type().equals(AND)) {
			List<ItemCheck> both = new ArrayList<>(itemChecks(node.args().get("a"), hand, registries));
			both.addAll(itemChecks(node.args().get("b"), hand, registries));
			return both;
		}
		boolean[] changing = new boolean[1];
		Expr about = expr.map(each -> {
			if (each instanceof NodeSpec node) changing[0] |= node.type().equals(RANDOM) || ScriptRegistries.NODE_TYPES.get(node.type()).acts();
			return holds(each, hand) ? new Expr.Var("item", each.where()) : each;
		});
		if (about == expr || changing[0]) return List.of();
		// $this isn't there, so anything else about the player doesn't compile
		Compiler compiler = new Compiler(expr.where().file(), Side.COMMON, registries, Map.of(), Map.of(), Map.of(), Map.of(), Set.of(), Map.of(), Set.of(),
			Map.of(), Set.of(), null, Set.of(), new ArrayList<>());
		int item = compiler.declareContext("item", ValueType.ITEM_STACK);
		BoolNode check = (BoolNode) compiler.value(about, ValueType.BOOLEAN);
		return compiler.failed() ? List.of() : List.of(new ItemCheck(check, compiler.frameSize(), item));
	}

	private static int parts(Expr expr) {
		if (!(expr instanceof NodeSpec node) || !node.type().equals(AND)) return 1;
		return parts(node.args().get("a")) + parts(node.args().get("b"));
	}

	private static boolean holds(Expr expr, EquipmentSlot hand) {
		if (!(expr instanceof NodeSpec node) || !node.type().equals(HELD_ITEM) && !node.type().equals(EQUIPPED)) return false;
		if (!(node.args().get("of") instanceof Expr.Var of && of.name().equals("this"))) return false;
		boolean off = hand == EquipmentSlot.OFFHAND, equipped = node.type().equals(EQUIPPED);
		Expr slot = node.args().get(equipped ? "slot" : "hand");
		if (slot == null) return !off;
		return slot instanceof Expr.Literal literal && literal.value().getAsString().equals(equipped ? hand.getName() : off ? "off" : "main");
	}

	// nothing but the main hand item decides
	boolean onlyItem() {
		return onlyItem;
	}

	boolean allows(ItemStack stack, EquipmentSlot hand) {
		return items.get(hand).stream().allMatch(check -> check.test(stack));
	}

	public boolean test(Player player, int held) {
		try {
			return check(player, held);
		} catch (ScriptException e) {
			fail(player, e);
			return false;
		}
	}

	// only the first failure, 20 a second would drown the count
	boolean testQuietly(Player player, int held) {
		try {
			return check(player, held);
		} catch (ScriptException e) {
			if (failures() == 0) fail(player, e);
			return false;
		}
	}

	private boolean check(Player player, int held) {
		Ctx c = new Ctx(frameSize, PlatformHelper.getInstance().stepBudget());
		c.obj(self, player);
		c.obj(level, player.level());
		c.num(this.held, held);
		return check.eval(c);
	}

	private void fail(Player player, ScriptException e) {
		if (!countFailure("attack check", where, e.getMessage())) return;
		// clients check this too, only the server keeps track
		if (player instanceof ServerPlayer) Failures.report(e.where(), e.detail());
		else player.displayClientMessage(Failures.line(new LoadError(e.where(), e.detail())), false);
	}
}
