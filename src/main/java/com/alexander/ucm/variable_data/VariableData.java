package com.alexander.ucm.variable_data;

import java.util.List;
import java.util.Optional;

import com.alexander.ucm.data.ucm_data_overrides.UCMDataOverrideRegistry;
import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.keyed_data.KeyedData;
import com.alexander.ucm.variable_data.list.ListNewVariableData;
import com.alexander.ucm.variable_data.misc.CodeLinkVariableData;
import com.alexander.ucm.variable_data.misc.CodeSupplierVariableData;
import com.google.common.collect.Lists;
import com.mojang.serialization.Codec;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;

public abstract class VariableData {

	public static final Codec<VariableData> CODEC = VariableDataTypeInit.REGISTRY.get().getCodec().dispatch(VariableData::type, type -> { return type.codec().get(); });
	
	public List<VariableData> overrides = Lists.newArrayList();
	
	public VariableData() {
		UCMDataOverrideRegistry.queueForOverrideAssessment(this);
	}
	
	public CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		ResourceLocation loc = VariableDataTypeInit.REGISTRY.get().getKey(type());
		tag.putString("Type", loc.toString());
		if (!overrides.isEmpty()) {
			tag.put("Overrides", new ListTag());
			overrides.forEach(o -> {
				CompoundTag t = new CompoundTag();
				t.put("Overrides", o.save());
				tag.getList("Overrides", 10).add(t);
			});
		}		
		return tag;
	}
	
	public static VariableData fromReg(CompoundTag tag) {
		if (tag == null) {
			return null;
		}
		ResourceLocation loc = ResourceLocation.parse(tag.getString("Type"));
		VariableData data = VariableDataTypeInit.REGISTRY.get().getValue(loc).loadFunction().apply(tag);
		if (tag.contains("Overrides")) {
			for (int i = 0; i < tag.getList("Overrides", 10).size(); i++) {
				data.overrides.add(VariableData.fromReg(tag.getList("Overrides", 10).getCompound(i).getCompound("Overrides")));
			}
		}
		return data;
	}
	
	protected abstract Object get();
	
	public VariableData crystalise() {
		return new CodeLinkVariableData(this.getFlex());
	}
	
	@SuppressWarnings("unchecked")
	public <T> T getFlex() {
		T result = (T) this.get();
		
		if (!overrides.isEmpty()) {
			for (VariableData override : overrides) {
				result = KeyedData.performTask(override, new ListNewVariableData(List.of(
						KeyedData.variable(new KeyedData("original_result", new CodeLinkVariableData(result)))
				)));
			}
		}
		
		return result;
	}
	
	/*public <T> T getFlex() {
		Optional<T> result = Optional.empty();
		
		if (!overrides.isEmpty()) {
			for (VariableData override : overrides) {
				T currResult = result.get();
				result = Optional.of(KeyedData.performTask(override, new ListNewVariableData(List.of(
						KeyedData.variable(new KeyedData("original_result", new CodeSupplierVariableData(result.isEmpty() ? this::get : () -> currResult)))
				))));
			}
		}
		
		return result.isEmpty() ? null : result.get();
	}*/
	
	public void set(VariableData setTo) {}
	
	public abstract VariableDataType<?> type();
	
	@Override
	public boolean equals(Object obj) {
		if (super.equals(obj)) {
			return true;
		} else if (obj instanceof VariableData d) {
			Object flexA = getFlex();
			Object flexB = d.getFlex();
			return (flexA == null && flexB == null) || (flexA != null && flexB != null && flexA.equals(flexB));
		}
		return false;
	}
}
