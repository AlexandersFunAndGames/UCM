package com.alexander.ucm.data.ucm_events;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.alexander.ucm.data.CodecJsonDataManager;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.keyed_data.KeyedData;
import com.google.common.collect.Lists;
import com.google.gson.JsonElement;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;

public class UCMEventRegistry {
    public static final CodecJsonDataManager<UCMEvent> REGISTRY = new CodecJsonDataManager<>("ucm_events", UCMEvent.CODEC) {
    	protected void apply(Map<ResourceLocation, JsonElement> jsons, ResourceManager resourceManager, ProfilerFiller profiler) {
    		super.apply(jsons, resourceManager, profiler);
    		sortData();
    	};
    };
    
	public static void sortData() {
		Map<ResourceLocation, UCMEvent> sorted = REGISTRY.getData().entrySet().stream().sorted((a, b) -> {
			return Integer.compare(a.getValue().priority, b.getValue().priority);
		}).collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a, LinkedHashMap::new));
		REGISTRY.setData(sorted);
	}
    
    public static List<UCMEvent> triggerEvent(String trigger, VariableData keyedData) {
    	return KeyedData.runWithKeys(() -> {
	    	List<UCMEvent> out = Lists.newArrayList();
			REGISTRY.getData().forEach((location, event) -> {
			    if (event.trigger.equalsIgnoreCase(trigger)) {
			    	event.task.getFlex();
			    	out.add(event);
			    }
	    	});
			return out;
    	}, keyedData);
    }

    public static UCMEvent get(ResourceLocation location) {
        return REGISTRY.getData().getOrDefault(location, null);
    }
    
    public static ResourceLocation getKey(UCMEvent type) {
        return REGISTRY.getData().entrySet().stream()
                .filter(entry -> entry.getValue().equals(type))
                .findFirst()
                .map(Map.Entry::getKey)
                .orElse(null);
    }
}