package com.alexander.ucm.variable_data.misc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class PlaySoundVariableData extends VariableData {

	public final VariableData level;
	public final VariableData sound;
	public final VariableData volume;
	public final VariableData pitch;
	public final VariableData source;
	public final VariableData pos;
	
	public PlaySoundVariableData(VariableData level, VariableData sound, VariableData volume, VariableData pitch, VariableData source, VariableData pos) {
		this.level = level;
		this.sound = sound;
		this.volume = volume;
		this.pitch = pitch;
		this.source = source;
		this.pos = pos;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Level", level.save());
		tag.put("Sound", sound.save());
		tag.put("Volume", volume.save());
		tag.put("Pitch", pitch.save());
		tag.put("Source", source.save());
		tag.put("Pos", pos.save());
		return tag;
	}
	
	public static PlaySoundVariableData load(CompoundTag tag) {
		return new PlaySoundVariableData(VariableData.fromReg(tag.getCompound("Level")), VariableData.fromReg(tag.getCompound("Sound")), VariableData.fromReg(tag.getCompound("Volume")), VariableData.fromReg(tag.getCompound("Pitch")), VariableData.fromReg(tag.getCompound("Source")) ,VariableData.fromReg(tag.getCompound("Pos")));
	}
	
	@Override
	public Object get() {
		Vec3 vec3 = pos.getFlex();
		level.<Level>getFlex().playSound(null, vec3.x, vec3.y, vec3.z, SoundEvent.createVariableRangeEvent(ResourceLocation.parse(sound.getFlex())), Enum.valueOf(SoundSource.class, source.getFlex()), volume.<Number>getFlex().floatValue(), pitch.<Number>getFlex().floatValue());
		return null;
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.PLAY_SOUND.get();
	}

}
