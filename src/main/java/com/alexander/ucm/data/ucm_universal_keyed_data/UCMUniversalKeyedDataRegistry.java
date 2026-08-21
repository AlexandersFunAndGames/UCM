package com.alexander.ucm.data.ucm_universal_keyed_data;

import java.util.List;
import java.util.Map;

import com.alexander.ucm.data.CodecJsonDataManager;
import com.alexander.ucm.variable_data.keyed_data.KeyedData;
import com.google.common.collect.Lists;
import com.google.gson.JsonElement;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;

public class UCMUniversalKeyedDataRegistry {
    public static final CodecJsonDataManager<UCMUniversalKeyedData> REGISTRY = new CodecJsonDataManager<>("ucm_universal_keyed_data", UCMUniversalKeyedData.CODEC) {
    	protected void apply(Map<ResourceLocation, JsonElement> jsons, ResourceManager resourceManager, ProfilerFiller profiler) {
    		super.apply(jsons, resourceManager, profiler);
    		KeyedData.reset();
    	}
    	
    	public void setData(Map<ResourceLocation,UCMUniversalKeyedData> data) {
    		super.setData(data);
    		KeyedData.reset();
    	}
    };   
    
	public static List<KeyedData> allData() {
    	List<KeyedData> data = Lists.newArrayList();
    	REGISTRY.getData().forEach((l, d) -> {
    		data.addAll(d.data);
    	});
    	return data;
    }

    public static UCMUniversalKeyedData get(ResourceLocation location) {
        return REGISTRY.getData().getOrDefault(location, null);
    }
    
    public static ResourceLocation getKey(UCMUniversalKeyedData type) {
        return REGISTRY.getData().entrySet().stream()
                .filter(entry -> entry.getValue().equals(type))
                .findFirst()
                .map(Map.Entry::getKey)
                .orElse(null);
    }
}