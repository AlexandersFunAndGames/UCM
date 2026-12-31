package com.alexander.ucm.editor.model;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.molang.MolangBlocks;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.node.Entities;
import com.alexander.ucm.store.Behavior;
import com.alexander.ucm.store.Table;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;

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
		case HOLDING_HAND -> List.of("main", "off", "either");
		case HITBOX_SHAPE -> List.of("sphere", "arc", "box");
		case BODY_SIDE -> List.of("front", "back", "left", "right");
		case SPOT_DIRECTION -> List.of("away", "toward", "around");
		// the client adds animation ids
		case FIRST_PERSON -> List.of("vanilla", "model");
		case MOLANG_QUERY -> MolangBlocks.queries();
		case MOLANG_ANGLE, MOLANG_BLEND, MOLANG_DICE, MOLANG_NUMBER, MOLANG_PAIR, MOLANG_RANDOM -> MolangBlocks.functions(kind);
		case SLOT -> Arrays.stream(EquipmentSlot.values()).map(EquipmentSlot::getName).toList();
		case SLOT_GROUP -> Arrays.stream(EquipmentSlotGroup.values()).map(EquipmentSlotGroup::getSerializedName).toList();
		case ENTITY_KINDS -> Entities.KINDS.keySet();
		case VALUE_TYPE -> ValueType.names().stream().filter(name -> !name.equals("any") && !name.startsWith("list<") && !name.startsWith("map<")).toList();
		default -> List.of();
	};

	Collection<String> ids(IdKind kind);

	default Map<ResourceLocation, ValueType> types() {
		return Map.of();
	}

	default Collection<String> animationValues(ResourceLocation animation) {
		return List.of();
	}

	@Nullable
	default ValueType keyType(ResourceLocation key) {
		return null;
	}

	@Nullable
	default ValueType returns(ResourceLocation function) {
		return null;
	}

	default Component label(IdKind kind, String id) {
		return switch (kind) {
			case VALUE_TYPE -> id.indexOf(':') < 0 ? Component.translatable("ucm.editor.type." + id) : Component.literal(id);
			case HAND, HOLDING_HAND -> Component.translatable("ucm.editor.hand." + id);
			case HITBOX_SHAPE -> Component.translatable("ucm.animator.rows.shape." + id);
			case BODY_SIDE -> Component.translatable("ucm.editor.body_side." + id);
			case SPOT_DIRECTION -> Component.translatable("ucm.editor.spot_direction." + id);
			case FIRST_PERSON -> id.equals("vanilla") || id.equals("model")
				? Component.translatable("ucm.editor.attacks.charging.first_person." + id) : Component.literal(id);
			case MOLANG_QUERY -> Component.translatableWithFallback("ucm.editor.query." + id, id);
			case MOLANG_ANGLE, MOLANG_BLEND, MOLANG_DICE, MOLANG_NUMBER, MOLANG_PAIR, MOLANG_RANDOM -> Component.translatable("ucm.editor.function." + id);
			case SLOT -> Component.translatable("ucm.editor.slot." + id);
			case SLOT_GROUP -> Component.translatable("ucm.editor.slot_group." + id);
			case OPERATION -> Component.translatable("ucm.editor.operation." + id);
			case COMBINE -> Component.translatable("ucm.editor.combine." + id);
			default -> Component.literal(id);
		};
	}
}
