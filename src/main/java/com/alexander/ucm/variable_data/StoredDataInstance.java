package com.alexander.ucm.variable_data;

import net.minecraft.nbt.CompoundTag;

public class StoredDataInstance {
	public final VariableData data;
	public final int duration;
	public int timer;
	public String name;
	public final boolean save;

	public StoredDataInstance(VariableData data, int duration, boolean save) {
		this.data = data;
		this.duration = duration;
		this.timer = duration;
		this.save = save;
	}

	public StoredDataInstance(CompoundTag tag) {
		this(VariableData.fromReg(tag.getCompound("Data")), tag.getInt("Duration"), tag.getBoolean("Save"));
		this.timer = tag.getInt("Timer");
		if (tag.contains("Name")) {
			this.name = tag.getString("Name");
		}
	}

	public void tick() {
		timer--;
	}

	public CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		tag.putInt("Duration", duration);
		tag.putInt("Timer", timer);
		tag.put("Data", data.save());
		if (name != null) {
			tag.putString("Name", name);
		}
		tag.putBoolean("Save", save);
		return tag;
	}

	public boolean isDone() {
		return duration > 0 && timer <= 0;
	}
}