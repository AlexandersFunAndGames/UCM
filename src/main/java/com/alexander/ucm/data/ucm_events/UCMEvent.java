package com.alexander.ucm.data.ucm_events;

import com.alexander.ucm.variable_data.VariableData;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.nbt.CompoundTag;

public class UCMEvent {
	
	public static final Codec<UCMEvent> CODEC = RecordCodecBuilder.create(builder -> builder
			.group(Codec.STRING.fieldOf("trigger").forGetter(data -> data.trigger),
					Codec.INT.optionalFieldOf("priority", 0).forGetter(data -> data.priority),
					VariableData.CODEC.fieldOf("task").forGetter(data -> data.task))
			.apply(builder, UCMEvent::new));

	public final String trigger;
	public final int priority;
	public final VariableData task;
	
	public UCMEvent(String trigger, int priority, VariableData task) {
		this.trigger = trigger;
		this.priority = priority;
		this.task = task;
	}
	
	public CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		tag.putString("Trigger", trigger);
		tag.putInt("Priority", priority);
		tag.put("Task", task.save());
		return tag;
	}
	
	public static UCMEvent load(CompoundTag tag) {
		return new UCMEvent(tag.getString("Trigger"), tag.getInt("Priority"), VariableData.fromReg(tag.getCompound("Task")));
	}
}