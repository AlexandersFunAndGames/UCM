package com.alexander.ucm.editor.model;

import com.alexander.ucm.Constants;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.node.Entities;
import com.alexander.ucm.store.Behavior;
import com.alexander.ucm.store.Table;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;

@FunctionalInterface
public interface IdSource {
	IdSource COMMON = kind -> switch (kind) {
		case PROPERTY -> ScriptRegistries.PROPERTIES.keySet().stream()
			.map(id -> id.getNamespace().equals(Constants.MOD_ID) ? id.getPath() : id.toString())
			.sorted()
			.toList();
		case OPERATION -> Arrays.stream(AttributeModifier.Operation.values()).map(AttributeModifier.Operation::getSerializedName).toList();
		case SOUND_SOURCE -> Behavior.SOUND_SOURCE.names();
		case COMBINE -> Table.COMBINE;
		case ENTITY_KINDS -> Entities.KINDS.keySet();
		default -> List.of();
	};

	Collection<String> ids(IdKind kind);

	default Component label(IdKind kind, String id) {
		return Component.literal(id);
	}
}
