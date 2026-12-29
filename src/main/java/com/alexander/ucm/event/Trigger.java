package com.alexander.ucm.event;

import com.alexander.ucm.script.Frame;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.ValueType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

public final class Trigger {
	private final ValueType self;
	@Nullable
	private final IdKind key;
	@Nullable
	private final String flag;
	private final boolean cancellable;
	private final List<Var> vars = new ArrayList<>();
	private EventIndex events = new EventIndex(List.of());

	public Trigger(ValueType self) {
		this(self, null, null, false);
	}

	public Trigger(ValueType self, @Nullable String flag) {
		this(self, IdKind.DATA_KEY, flag, false);
	}

	private Trigger(ValueType self, @Nullable IdKind key, @Nullable String flag, boolean cancellable) {
		this.self = self;
		this.key = key;
		this.flag = flag;
		this.cancellable = cancellable;
	}

	public static Trigger cancellable(ValueType self) {
		return new Trigger(self, null, null, true);
	}

	static Trigger packKey() {
		return new Trigger(ValueType.PLAYER, IdKind.KEY, null, false);
	}

	static Trigger state(@Nullable String flag) {
		return new Trigger(ValueType.LIVING, IdKind.STATE, flag, false);
	}

	public Var input(String name, ValueType type) {
		return add(name, type, false);
	}

	public Var output(String name, ValueType type) {
		return add(name, type, true);
	}

	private Var add(String name, ValueType type, boolean writable) {
		// vars get the slots after this and level, Scripts declares them in that order
		if (key != null) throw new IllegalStateException("key triggers already use the slots after this and level");
		Var var = new Var(name, type, writable, 2 + vars.size());
		vars.add(var);
		return var;
	}

	public ValueType self() {
		return self;
	}

	@Nullable
	public IdKind key() {
		return key;
	}

	@Nullable
	public String flag() {
		return flag;
	}

	public boolean canCancel() {
		return cancellable;
	}

	public List<Var> vars() {
		return vars;
	}

	public EventIndex events() {
		return events;
	}

	public void use(EventIndex events) {
		this.events = events;
	}

	public void fire(Entity entity, int budget) {
		events.fire(entity, budget);
	}

	public void fire(Entity entity, ResourceLocation key, int budget) {
		events.fire(entity, key, false, budget);
	}

	public void fire(Entity entity, ResourceLocation key, boolean flag, int budget) {
		events.fire(entity, key, flag, budget);
	}

	public void fire(MinecraftServer server, ResourceLocation key, boolean flag, int budget) {
		events.fire(server, key, flag, budget);
	}

	@Nullable
	public Frame frame(Entity entity) {
		return events.frame(entity);
	}

	public boolean fire(Entity entity, Frame frame, int budget) {
		return events.fire(entity, frame, budget);
	}

	public record Var(String name, ValueType type, boolean writable, int slot) {
	}
}
