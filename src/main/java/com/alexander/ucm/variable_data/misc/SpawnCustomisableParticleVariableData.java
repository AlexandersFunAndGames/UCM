package com.alexander.ucm.variable_data.misc;

import java.util.List;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.particles.UCMCustomisableParticle;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.list.ListNewVariableData;
import com.google.common.collect.Lists;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class SpawnCustomisableParticleVariableData extends VariableData {

	public final VariableData level;
	public final VariableData pos;
	public final VariableData texture;
	public final VariableData onCreated;
	public final VariableData onTickPre;
	public final VariableData onTickPost;
	public final VariableData onRenderPre;
	public final VariableData onRenderPost;
	public final VariableData keyedData;
	
	public SpawnCustomisableParticleVariableData(VariableData level, VariableData pos, VariableData texture, VariableData onCreated, VariableData onTickPre, VariableData onTickPost, VariableData onRenderPre, VariableData onRenderPost, VariableData keyedData) {
		this.level = level;
		this.pos = pos;
		this.texture = texture;
		this.onCreated = onCreated;
		this.onTickPre = onTickPre;
		this.onTickPost = onTickPost;
		this.onRenderPre = onRenderPre;
		this.onRenderPost = onRenderPost;
		this.keyedData = keyedData;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Level", level.save());
		tag.put("Pos", pos.save());
		tag.put("Texture", texture.save());
		tag.put("OnCreated", onCreated.save());
		tag.put("OnTickPre", onTickPre.save());
		tag.put("OnTickPost", onTickPost.save());
		tag.put("OnRenderPre", onRenderPre.save());
		tag.put("OnRenderPost", onRenderPost.save());
		tag.put("KeyedData", keyedData.save());
		return tag;
	}
	
	public static SpawnCustomisableParticleVariableData load(CompoundTag tag) {
		return new SpawnCustomisableParticleVariableData(VariableData.fromReg(tag.getCompound("Level")), VariableData.fromReg(tag.getCompound("Pos")), VariableData.fromReg(tag.getCompound("Texture")), VariableData.fromReg(tag.getCompound("OnCreated")), VariableData.fromReg(tag.getCompound("OnTickPre")), VariableData.fromReg(tag.getCompound("OnTickPost")), VariableData.fromReg(tag.getCompound("OnRenderPre")), VariableData.fromReg(tag.getCompound("OnRenderPost")), VariableData.fromReg(tag.getCompound("KeyedData")));
	}
	
	
	@SuppressWarnings("unchecked")
	@Override
	public Object get() {
		Vec3 vec3 = pos.getFlex();
		List<VariableData> l = Lists.newArrayList();
		
		if (keyedData.getFlex() instanceof List dl) {
    		for (VariableData varData : (List<VariableData>)dl) {
    			l.add(varData.crystalise());   			
    		}
		} else {
			l.add(keyedData.crystalise());
		}
		
		level.<Level>getFlex().addAlwaysVisibleParticle(new UCMCustomisableParticle.Options(ResourceLocation.parse(texture.getFlex()), onCreated, onTickPre, onTickPost, onRenderPre, onRenderPost, new ListNewVariableData(l)), true, vec3.x, vec3.y, vec3.z, 0, 0, 0);
		return null;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.SPAWN_CUSTOMISABLE_PARTICLE.get();
	}

}
