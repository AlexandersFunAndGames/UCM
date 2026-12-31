package com.alexander.ucm.script.node;

import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.Args;
import com.alexander.ucm.store.ItemData;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ReportedException;
import net.minecraft.commands.arguments.NbtPathArgument;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.ShortTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;

import static com.alexander.ucm.script.ValueType.ANY;
import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.ENTITY;
import static com.alexander.ucm.script.ValueType.ITEM_STACK;
import static com.alexander.ucm.script.ValueType.NBT;
import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.STRING;

final class Nbt {
	private static final int MAX_BYTES = 2 * 1024 * 1024;
	// what vanilla can still save
	private static final int MAX_DEPTH = 512;

	static void register(BiConsumer<String, NodeType> r) {
		r.accept("entity_nbt", NodeType.value(NBT).in("of", ENTITY).side(Side.SERVER).build(a -> {
			ValueNode<?> of = a.value("of");
			Where where = a.where();
			return (ValueNode<CompoundTag>) c -> entity(of.eval(c), where).saveWithoutId(new CompoundTag());
		}));
		r.accept("item_nbt", NodeType.value(NBT).in("stack", ITEM_STACK).build(a -> {
			ValueNode<?> stack = a.value("stack");
			return (ValueNode<CompoundTag>) c -> ItemData.foreign((ItemStack) stack.eval(c));
		}));
		r.accept("nbt_number", NodeType.value(NUMBER).in("nbt", NBT).in("path", STRING).build(a -> {
			ValueNode<Tag> found = find(a);
			return (NumberNode) c -> found.eval(c) instanceof NumericTag n ? n.getAsDouble() : 0;
		}));
		r.accept("nbt_text", NodeType.value(STRING).in("nbt", NBT).in("path", STRING).build(a -> {
			ValueNode<Tag> found = find(a);
			return (ValueNode<String>) c -> {
				Tag tag = found.eval(c);
				// ids are saved as four numbers
				if (tag instanceof IntArrayTag array && array.size() == 4) return NbtUtils.loadUUID(array).toString();
				return tag == null ? "" : tag.getAsString();
			};
		}));
		r.accept("nbt_flag", NodeType.value(BOOLEAN).in("nbt", NBT).in("path", STRING).build(a -> {
			ValueNode<Tag> found = find(a);
			return (BoolNode) c -> found.eval(c) instanceof NumericTag n && n.getAsDouble() != 0;
		}));
		r.accept("nbt_part", NodeType.value(NBT).in("nbt", NBT).in("path", STRING).build(a -> {
			ValueNode<Tag> found = find(a);
			return (ValueNode<CompoundTag>) c -> found.eval(c) instanceof CompoundTag tag ? tag.copy() : new CompoundTag();
		}));
		r.accept("nbt_has", NodeType.value(BOOLEAN).in("nbt", NBT).in("path", STRING).build(a -> {
			ValueNode<?> nbt = a.value("nbt");
			ValueNode<NbtPathArgument.NbtPath> path = path(a);
			return (BoolNode) c -> path.eval(c).countMatching((CompoundTag) nbt.eval(c)) > 0;
		}));
		r.accept("nbt_with", NodeType.value(NBT).in("nbt", NBT).in("path", STRING).in("value", ANY).build(Nbt::with));
		r.accept("merge_entity_nbt", NodeType.action().in("of", ENTITY).in("nbt", NBT).side(Side.SERVER).build(Nbt::merge));
		r.accept("set_item_nbt", NodeType.action().in("stack", ITEM_STACK).in("nbt", NBT).side(Side.SERVER).build(a -> {
			ValueNode<?> stack = a.value("stack"), nbt = a.value("nbt");
			Where where = a.where();
			return (ActionNode) c -> {
				ItemStack item = (ItemStack) stack.eval(c);
				if (item.isEmpty()) throw new ScriptException("there's no item to put NBT on", where);
				ItemData.setForeign(item, (CompoundTag) nbt.eval(c));
			};
		}));
	}

	private static ValueNode<NbtPathArgument.NbtPath> path(Args a) {
		ValueNode<?> text = a.value("path");
		String literal = a.literal("path");
		if (literal != null) {
			NbtPathArgument.NbtPath path = parse(literal);
			if (path == null) throw a.error("path", "'" + literal + "' isn't a path");
			return c -> path;
		}
		Where where = a.where();
		return c -> {
			Object name = text.eval(c);
			NbtPathArgument.NbtPath path = parse((String) name);
			if (path == null) throw new ScriptException("'" + name + "' isn't a path", where);
			return path;
		};
	}

	@Nullable
	private static NbtPathArgument.NbtPath parse(String text) {
		if (text.isEmpty()) return null;
		StringReader reader = new StringReader(text);
		try {
			NbtPathArgument.NbtPath path = NbtPathArgument.nbtPath().parse(reader);
			return reader.canRead() ? null : path;
		} catch (CommandSyntaxException | StringIndexOutOfBoundsException e) {
			// vanilla runs off the end on a cut off path like "a["
			return null;
		}
	}

	// the first match, null when there's none
	private static ValueNode<Tag> find(Args a) {
		ValueNode<?> nbt = a.value("nbt");
		ValueNode<NbtPathArgument.NbtPath> path = path(a);
		return c -> first(path.eval(c), (CompoundTag) nbt.eval(c));
	}

	@Nullable
	private static Tag first(NbtPathArgument.NbtPath path, CompoundTag tag) {
		try {
			return path.countMatching(tag) == 0 ? null : path.get(tag).getFirst();
		} catch (CommandSyntaxException e) {
			throw new IllegalStateException(e);
		}
	}

	private static ValueNode<CompoundTag> with(Args a) {
		ValueNode<?> nbt = a.value("nbt"), value = a.value("value");
		ValueNode<NbtPathArgument.NbtPath> path = path(a);
		Where where = a.where();
		return c -> {
			CompoundTag copy = ((CompoundTag) nbt.eval(c)).copy();
			NbtPathArgument.NbtPath at = path.eval(c);
			Tag tag = tag(value.eval(c), first(at, copy), 0, where);
			try {
				// set also gives 0 when nothing had to change
				if (at.set(copy, tag) == 0 && !tag.equals(first(at, copy))) {
					throw new ScriptException("can't put " + tag + " at '" + at + "'", where);
				}
			} catch (CommandSyntaxException e) {
				throw new ScriptException("can't put " + tag + " at '" + at + "': " + e.getMessage(), where);
			}
			if (copy.sizeInBytes() > MAX_BYTES) throw new ScriptException("the NBT would be bigger than 2 MB", where);
			return copy;
		};
	}

	private static Tag tag(@Nullable Object value, @Nullable Tag old, int depth, Where where) {
		if (depth > MAX_DEPTH) throw tooDeep(where);
		return switch (value) {
			case null -> throw new ScriptException("there's no value to put in the NBT", where);
			case Boolean b -> ByteTag.valueOf(b);
			case Double d -> number(d, old, where);
			case String s -> StringTag.valueOf(s);
			case Component text -> StringTag.valueOf(text.getString());
			case UUID id -> NbtUtils.createUUID(id);
			case CompoundTag compound -> {
				if (depth + depth(compound) > MAX_DEPTH) throw tooDeep(where);
				yield compound.copy();
			}
			case Vec3 v -> list(List.of(v.x, v.y, v.z),
				d -> firstOf(old) instanceof FloatTag ? FloatTag.valueOf(((Double) d).floatValue()) : DoubleTag.valueOf((Double) d), where);
			case List<?> values -> {
				Tag first = firstOf(old);
				// a list holds one kind of tag, so one fraction makes them all fractions
				boolean fractions = !(first instanceof FloatTag) && values.stream().anyMatch(v -> v instanceof Double d && d != Math.rint(d));
				yield list(values, v -> fractions && v instanceof Double d ? DoubleTag.valueOf(d) : tag(v, first, depth + 1, where), where);
			}
			case Map<?, ?> map -> {
				CompoundTag compound = new CompoundTag();
				map.forEach((key, v) -> compound.put((String) key, tag(v, null, depth + 1, where)));
				yield compound;
			}
			default -> throw new ScriptException("NBT can't hold " + value, where);
		};
	}

	@Nullable
	private static Tag firstOf(@Nullable Tag old) {
		return old instanceof ListTag list && !list.isEmpty() ? list.get(0) : null;
	}

	private static ScriptException tooDeep(Where where) {
		return new ScriptException("the NBT is nested more than " + MAX_DEPTH + " deep", where);
	}

	private static int depth(Tag tag) {
		Collection<Tag> inside = tag instanceof CompoundTag compound ? compound.getAllKeys().stream().map(compound::get).toList()
			: tag instanceof ListTag list ? list : List.of();
		int deepest = 0;
		for (Tag child : inside) deepest = Math.max(deepest, 1 + depth(child));
		return deepest;
	}

	private static ListTag list(List<?> values, Function<Object, Tag> each, Where where) {
		ListTag list = new ListTag();
		for (int i = 0; i < values.size(); i++) {
			if (!list.addTag(i, each.apply(values.get(i)))) throw new ScriptException("NBT lists can only hold one kind of value", where);
		}
		return list;
	}

	// keeps the number type that's already there, Motion lists only take doubles
	private static Tag number(double d, @Nullable Tag old, Where where) {
		if (old instanceof FloatTag) return FloatTag.valueOf((float) d);
		if (old instanceof DoubleTag || d != Math.rint(d)) return DoubleTag.valueOf(d);
		if (old instanceof LongTag) return LongTag.valueOf((long) d);
		if (old instanceof ByteTag) {
			if (d != (byte) d) throw new ScriptException((long) d + " is too big for the byte that's there", where);
			return ByteTag.valueOf((byte) d);
		}
		if (old instanceof ShortTag) {
			if (d != (short) d) throw new ScriptException((long) d + " is too big for the short that's there", where);
			return ShortTag.valueOf((short) d);
		}
		if (Math.abs(d) > Integer.MAX_VALUE) return DoubleTag.valueOf(d);
		return IntTag.valueOf((int) d);
	}

	private static ActionNode merge(Args a) {
		ValueNode<?> of = a.value("of"), nbt = a.value("nbt");
		Where where = a.where();
		return c -> {
			Entity e = entity(of.eval(c), where);
			if (e instanceof Player) throw new ScriptException("the data of a player can't be changed", where);
			CompoundTag before = e.saveWithoutId(new CompoundTag());
			CompoundTag data = before.copy().merge((CompoundTag) nbt.eval(c));
			data.putUUID("UUID", e.getUUID());
			matchLists(data, before, where);
			try {
				e.load(data);
			} catch (ReportedException broken) {
				// load fails half way through
				e.load(before);
				throw new ScriptException("the game couldn't load that NBT: " + broken.getCause().getMessage(), where);
			}
		};
	}

	// unlike single numbers, a number list of another type loads as zeros
	private static void matchLists(CompoundTag data, CompoundTag before, Where where) {
		for (String key : data.getAllKeys()) {
			if (data.get(key) instanceof CompoundTag inner && before.get(key) instanceof CompoundTag old) {
				matchLists(inner, old, where);
			} else if (data.get(key) instanceof ListTag list && before.get(key) instanceof ListTag old
				&& !old.isEmpty() && old.get(0) instanceof NumericTag first && list.getElementType() != old.getElementType()) {
				data.put(key, list(list, value -> {
					if (value instanceof NumericTag n) return number(n.getAsDouble(), first, where);
					throw new ScriptException("'" + key + "' has to be a list of numbers", where);
				}, where));
			}
		}
	}

	private static Entity entity(Object of, Where where) {
		if (of instanceof Entity e) return e;
		throw new ScriptException("there's nobody there", where);
	}

	private Nbt() {
	}
}
