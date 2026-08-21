package com.alexander.ucm.interfaces;

import java.util.List;
import java.util.Map;

import com.alexander.ucm.data.ucm_events.UCMEventRegistry;
import com.alexander.ucm.variable_data.StoredDataInstance;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.bool.BoolNewVariableData;
import com.alexander.ucm.variable_data.keyed_data.KeyedData;
import com.alexander.ucm.variable_data.list.ListNewVariableData;
import com.alexander.ucm.variable_data.misc.CodeLinkVariableData;
import com.alexander.ucm.variable_data.string.StringNewVariableData;
import com.google.common.collect.Lists;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

public interface HasStoredData {

	public Map<String, StoredDataInstance> storedData();
	
	public default void storeData(String name, StoredDataInstance data) {
		storeData(name, data, true);
	}
	
	public default void storeData(String name, StoredDataInstance data, boolean sync) {
		data.name = name;
		boolean alreadyHad = hasStoredData(name);
		storedData().put(name, data);
		UCMEventRegistry.triggerEvent("stored_data_added", new ListNewVariableData(List.of(
				KeyedData.variable(new KeyedData("storing", new CodeLinkVariableData(this))),
				KeyedData.variable(new KeyedData("data_name", new StringNewVariableData(name))),
				KeyedData.variable(new KeyedData("already_had", new BoolNewVariableData(alreadyHad)))
		)));
		
		if (sync) {
			syncStoredDataUpdated(name, data);
		}
		
		if (this instanceof Entity e && (name.equals("builtin_bb_width") || name.equals("builtin_bb_height") || name.equals("builtin_eye_height"))) {
			e.refreshDimensions();
		}
	}
	
	public default void removeStoredData(String name) {
		removeStoredData(name, true);
	}
	
	public default void removeStoredData(String name, boolean sync) {
		if (hasStoredData(name)) {
			UCMEventRegistry.triggerEvent("stored_data_removed", new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("storing", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("data_name", new StringNewVariableData(name)))
			)));
			storedData().remove(name);
			
			if (sync) {
				syncStoredDataUpdated(name, null);
			}
			
			if (this instanceof Entity e && (name.equals("builtin_bb_width") || name.equals("builtin_bb_height") || name.equals("builtin_eye_height"))) {
				e.refreshDimensions();
			}
		}
	}
	
	public void syncStoredDataUpdated(String name, StoredDataInstance data);
	
	public default StoredDataInstance getStoredDataInstance(String name) {
		return storedData().get(name);
	}
	
	public default VariableData getStoredData(String name) {
		return hasStoredData(name) ? storedData().get(name).data : null;
	}
	
	public default float getStoredDataTimer(String name) {
		return hasStoredData(name) ? Mth.abs(storedData().get(name).timer) / 20.0F : 0.0F;
	}
	
	public default float getStoredDataDuration(String name) {
		return hasStoredData(name) ? Mth.abs(storedData().get(name).duration) / 20.0F : 0.0F;
	}
	
	public default boolean hasStoredData(String name) {
		return storedData().containsKey(name);
	}
	
	public default void tickStoredData() {
		List<String> storedDataToRemove = Lists.newArrayList();
		storedData().forEach((name, data) -> {
			UCMEventRegistry.triggerEvent("stored_data_tick_pre", new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("storing", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("data_name", new StringNewVariableData(name)))
			)));
			data.tick();
			UCMEventRegistry.triggerEvent("stored_data_tick_post", new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("storing", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("data_name", new StringNewVariableData(name)))
			)));
			if (data.isDone()) {
				UCMEventRegistry.triggerEvent("stored_data_expire", new ListNewVariableData(List.of(
						KeyedData.variable(new KeyedData("storing", new CodeLinkVariableData(this))),
						KeyedData.variable(new KeyedData("data_name", new StringNewVariableData(name)))
				)));
				storedDataToRemove.add(name);
			}
		});
		storedDataToRemove.forEach(name -> { removeStoredData(name); });
	}
}