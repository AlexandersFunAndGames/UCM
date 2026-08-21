package com.alexander.ucm.data.ucm_data_overrides;

import java.util.List;
import java.util.Map;

import com.alexander.ucm.data.CodecJsonDataManager;
import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.google.gson.JsonElement;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;

public class UCMDataOverrideRegistry {
	public static final String FOLDER_NAME = "ucm_data_overrides";
    public static final CodecJsonDataManager<UCMDataOverrideGroup> REGISTRY = new CodecJsonDataManager<>(FOLDER_NAME, UCMDataOverrideGroup.CODEC) {
    	@Override
    	protected void apply(Map<ResourceLocation, JsonElement> jsons, ResourceManager resourceManager, ProfilerFiller profiler) {     		
    		super.apply(jsons, resourceManager, profiler);
    		handleOverrideAssessment();
    	}
    };
    
    public static UCMDataOverrideGroup get(ResourceLocation location) {
        return REGISTRY.getData().getOrDefault(location, null);
    }

    public static ResourceLocation getKey(UCMDataOverrideGroup type) {
        return REGISTRY.getData().entrySet().stream()
                .filter(entry -> entry.getValue().equals(type))
                .findFirst()
                .map(Map.Entry::getKey)
                .orElse(null);
    }
    
    public static ResourceLocation CURRENT_LOCATION;
    
    public static Map<ResourceLocation, Map<ResourceLocation, List<VariableData>>> FOR_OVERRIDE_ASSESSMENT = Maps.newHashMap();
    
    public static void queueForOverrideAssessment(VariableData data) {
    	if (CURRENT_LOCATION != null) {
			if (!FOR_OVERRIDE_ASSESSMENT.containsKey(CURRENT_LOCATION)) {
				FOR_OVERRIDE_ASSESSMENT.put(CURRENT_LOCATION, Maps.newHashMap());
			}
			Map<ResourceLocation, List<VariableData>> forFile = FOR_OVERRIDE_ASSESSMENT.get(CURRENT_LOCATION);
			ResourceLocation key = VariableDataTypeInit.REGISTRY.get().getKey(data.type());
			if (!forFile.containsKey(key)) {
				forFile.put(key, Lists.newArrayList());
			}
			forFile.get(key).add(data);
		}
    }
    
    public static void handleOverrideAssessment() {
    	FOR_OVERRIDE_ASSESSMENT.forEach((file, m) -> {
			m.forEach((type, data) -> {
				for (int i = 0; i < data.size(); i++) {
					VariableData d = data.get(i);
					
					List<UCMDataOverride> overrides = Lists.newArrayList();
					
					for (UCMDataOverrideGroup group : REGISTRY.getData().values()) {
						if (group.targetFile.equals(file)) {
							for (VariableData variableOverride : group.overrides.<List<VariableData>>getFlex()) {
								UCMDataOverride override = variableOverride.getFlex();
								if (override.type.equals(VariableDataTypeInit.REGISTRY.get().getKey(d.type())) && override.index == i) {
									overrides.add(override);
								}
							}
						}
					}
					
					if (!overrides.isEmpty()) {
						overrides.sort((a, b) -> { return a.priority - b.priority; });
						overrides.forEach(o -> {
							d.overrides.add(o.replacement);
						});
					}
				}
			});
		});
		FOR_OVERRIDE_ASSESSMENT.clear();
    }
}