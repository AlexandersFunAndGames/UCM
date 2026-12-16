package com.alexander.ucm.script;

import com.alexander.ucm.Constants;
import com.alexander.ucm.platform.PlatformHelper;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;

public final class ScriptRegistries {
	public static final ResourceKey<Registry<NodeType>> NODE_TYPE_KEY = ResourceKey.createRegistryKey(Constants.id("node_type"));
	public static final ResourceKey<Registry<Property>> PROPERTY_KEY = ResourceKey.createRegistryKey(Constants.id("property"));

	public static final Registry<NodeType> NODE_TYPES = PlatformHelper.getInstance().createRegistry(NODE_TYPE_KEY);
	public static final Registry<Property> PROPERTIES = PlatformHelper.getInstance().createRegistry(PROPERTY_KEY);

	private ScriptRegistries() {
	}
}
