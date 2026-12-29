package com.alexander.ucm.editor.model;

import com.alexander.ucm.Constants;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.node.Entities;
import com.alexander.ucm.store.Behavior;
import com.alexander.ucm.store.Table;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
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
		case HAND -> List.of("main", "off");
		case SLOT -> Arrays.stream(EquipmentSlot.values()).map(EquipmentSlot::getName).toList();
		case ENTITY_KINDS -> Entities.KINDS.keySet();
		case VALUE_TYPE -> ValueType.names().stream().filter(name -> !name.equals("any") && !name.startsWith("list<") && !name.startsWith("map<")).toList();
		default -> List.of();
	};

	Collection<String> ids(IdKind kind);

	default Component label(IdKind kind, String id) {
		return switch (kind) {
			case VALUE_TYPE -> Component.translatable("ucm.editor.type." + id);
			case HAND -> Component.translatable("ucm.editor.hand." + id);
			case SLOT -> Component.translatable("ucm.editor.slot." + id);
			case OPERATION -> Component.translatable("ucm.editor.operation." + id);
			case COMBINE -> Component.translatable("ucm.editor.combine." + id);
			default -> Component.literal(id);
		};
	}
}
