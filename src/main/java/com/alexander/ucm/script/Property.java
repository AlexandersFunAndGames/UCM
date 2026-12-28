package com.alexander.ucm.script;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.ObjDoubleConsumer;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

@SuppressWarnings("unchecked")
public final class Property {
	private final ValueType owner;
	private final ValueType type;
	@Nullable
	private final ToDoubleFunction<Object> getNumber;
	@Nullable
	private final ObjDoubleConsumer<Object> setNumber;
	@Nullable
	private final Predicate<Object> getBool;
	@Nullable
	private final Function<Object, Object> get;
	@Nullable
	private final BiConsumer<Object, Object> set;
	private double limit = Double.POSITIVE_INFINITY;
	@Nullable
	private List<String> names;
	@Nullable
	private BiFunction<Object, Object, String> refusal;

	private Property(ValueType owner, ValueType type, @Nullable ToDoubleFunction<?> getNumber, @Nullable ObjDoubleConsumer<?> setNumber,
		@Nullable Predicate<?> getBool, @Nullable Function<?, ?> get, @Nullable BiConsumer<?, ?> set) {
		this.owner = owner;
		this.type = type;
		this.getNumber = (ToDoubleFunction<Object>) getNumber;
		this.setNumber = (ObjDoubleConsumer<Object>) setNumber;
		this.getBool = (Predicate<Object>) getBool;
		this.get = (Function<Object, Object>) get;
		this.set = (BiConsumer<Object, Object>) set;
	}

	public static <O> Property number(ValueType owner, ToDoubleFunction<O> get, @Nullable ObjDoubleConsumer<O> set) {
		return new Property(owner, ValueType.NUMBER, get, set, null, null, null);
	}

	public static <O> Property bool(ValueType owner, Predicate<O> get, @Nullable BiConsumer<O, Boolean> set) {
		return new Property(owner, ValueType.BOOLEAN, null, null, get, null, set);
	}

	public static <O, V> Property of(ValueType owner, ValueType type, Function<O, V> get, @Nullable BiConsumer<O, V> set) {
		return new Property(owner, type, null, null, null, get, set);
	}

	public Property limit(double limit) {
		this.limit = limit;
		return this;
	}

	public Property names(List<String> names) {
		this.names = names;
		return this;
	}

	// why a value can't be set on this owner, null when it can
	public <O, V> Property refuses(BiFunction<O, V, String> refusal) {
		this.refusal = (BiFunction<Object, Object, String>) refusal;
		return this;
	}

	@Nullable
	public String refusal(Object o, Object value) {
		return refusal == null ? null : refusal.apply(o, value);
	}

	public ValueType owner() {
		return owner;
	}

	public ValueType type() {
		return type;
	}

	public double limit() {
		return limit;
	}

	@Nullable
	public List<String> names() {
		return names;
	}

	public boolean settable() {
		return setNumber != null || set != null;
	}

	public double getNumber(Object o) {
		return getNumber.applyAsDouble(o);
	}

	public boolean getBool(Object o) {
		return getBool.test(o);
	}

	public Object get(Object o) {
		if (getNumber != null) return getNumber.applyAsDouble(o);
		if (getBool != null) return getBool.test(o);
		return get.apply(o);
	}

	public void setNumber(Object o, double value) {
		setNumber.accept(o, value);
	}

	public void set(Object o, Object value) {
		if (setNumber != null) setNumber.accept(o, ((Number) value).doubleValue());
		else set.accept(o, value);
	}
}
