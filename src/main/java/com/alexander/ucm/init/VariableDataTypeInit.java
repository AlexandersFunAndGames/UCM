package com.alexander.ucm.init;

import java.util.Optional;
import java.util.function.Supplier;

import com.alexander.ucm.UCM;
import com.alexander.ucm.data.ucm_data_overrides.UCMDataOverride;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.bool.BoolAddEffectToLivingVariableData;
import com.alexander.ucm.variable_data.bool.BoolBBContainsVariableData;
import com.alexander.ucm.variable_data.bool.BoolBBIntersectVariableData;
import com.alexander.ucm.variable_data.bool.BoolButtonPressedVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityAIEnabledVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityAliveVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityBlocksBuildingVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityCanFreezeVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityCanSpawnSprintParticlesVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityDisplayingFireVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityFireImmuneVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityFrozenVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityGlowingVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityHasControllingPassengerVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityHasHorizontalCollisionVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityHasMinorHorizontalCollisionVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityHasNoPhysicsVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityHasVerticalCollisionBelowVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityHasVerticalCollisionVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityIgnoresExplosionsVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityInLavaVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityInPowderSnowVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityInRainVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityInWallVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityInWaterOrRainVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityInWaterVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityInvisibleVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityInvulnerableVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityIsPassengerVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityIsVehicleVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityNameVisibleVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityNoCullingVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityNoGravityVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityNoVibrationsVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityOnFireVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityOnGroundVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityPickableVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityProjectileHittableVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityPushableVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntitySilentVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntitySolidVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntitySpectatorVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntitySprintingVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntitySwimmingVariableData;
import com.alexander.ucm.variable_data.bool.BoolEntityUnderWaterVariableData;
import com.alexander.ucm.variable_data.bool.BoolFromNBTVariableData;
import com.alexander.ucm.variable_data.bool.BoolFromStringVariableData;
import com.alexander.ucm.variable_data.bool.BoolGUIScreenOpenVariableData;
import com.alexander.ucm.variable_data.bool.BoolHasStoredDataVariableData;
import com.alexander.ucm.variable_data.bool.BoolHurtEntityVariableData;
import com.alexander.ucm.variable_data.bool.BoolItemOnCooldownVariableData;
import com.alexander.ucm.variable_data.bool.BoolLevelIsClientSideVariableData;
import com.alexander.ucm.variable_data.bool.BoolLevelIsDayVariableData;
import com.alexander.ucm.variable_data.bool.BoolLevelIsLoadedAtVariableData;
import com.alexander.ucm.variable_data.bool.BoolLevelIsNightVariableData;
import com.alexander.ucm.variable_data.bool.BoolLevelIsRainingVariableData;
import com.alexander.ucm.variable_data.bool.BoolLevelIsThunderingVariableData;
import com.alexander.ucm.variable_data.bool.BoolLivingAffectedByFluidsVariableData;
import com.alexander.ucm.variable_data.bool.BoolLivingCanBeSeenAsEnemyVariableData;
import com.alexander.ucm.variable_data.bool.BoolLivingCanBeSeenByAnyoneVariableData;
import com.alexander.ucm.variable_data.bool.BoolLivingCanHaveEffectVariableData;
import com.alexander.ucm.variable_data.bool.BoolLivingCanSpawnSoulSpeedParticlesVariableData;
import com.alexander.ucm.variable_data.bool.BoolLivingDeadOrDyingVariableData;
import com.alexander.ucm.variable_data.bool.BoolLivingElytraFlyingVariableData;
import com.alexander.ucm.variable_data.bool.BoolLivingHasAttributeModifierVariableData;
import com.alexander.ucm.variable_data.bool.BoolLivingHasAttributeVariableData;
import com.alexander.ucm.variable_data.bool.BoolLivingHasEffectVariableData;
import com.alexander.ucm.variable_data.bool.BoolLivingHurtByWaterVariableData;
import com.alexander.ucm.variable_data.bool.BoolLivingImmobilisedVariableData;
import com.alexander.ucm.variable_data.bool.BoolLivingInvertedHealAndHarmVariableData;
import com.alexander.ucm.variable_data.bool.BoolLivingIsBabyVariableData;
import com.alexander.ucm.variable_data.bool.BoolLivingIsBlockingVariableData;
import com.alexander.ucm.variable_data.bool.BoolLivingUsingItemVariableData;
import com.alexander.ucm.variable_data.bool.BoolMobAggressiveVariableData;
import com.alexander.ucm.variable_data.bool.BoolMobCanPickUpLootVariableData;
import com.alexander.ucm.variable_data.bool.BoolMobLeashedVariableData;
import com.alexander.ucm.variable_data.bool.BoolMobLeftHandedVariableData;
import com.alexander.ucm.variable_data.bool.BoolMobPersistentVariableData;
import com.alexander.ucm.variable_data.bool.BoolModLoadedVariableData;
import com.alexander.ucm.variable_data.bool.BoolNBTContainsVariableData;
import com.alexander.ucm.variable_data.bool.BoolNewVariableData;
import com.alexander.ucm.variable_data.bool.BoolPercentChanceVariableData;
import com.alexander.ucm.variable_data.bool.BoolPlayerCreativeVariableData;
import com.alexander.ucm.variable_data.bool.BoolPlayerFlyingVariableData;
import com.alexander.ucm.variable_data.bool.BoolPlayerInstabuildVariableData;
import com.alexander.ucm.variable_data.bool.BoolPlayerMayBuildVariableData;
import com.alexander.ucm.variable_data.bool.BoolPlayerMayFlyVariableData;
import com.alexander.ucm.variable_data.bool.BoolRandomVariableData;
import com.alexander.ucm.variable_data.bool.BoolRemoveEffectFromLivingVariableData;
import com.alexander.ucm.variable_data.bool.BoolStartRidingEntityVariableData;
import com.alexander.ucm.variable_data.bool.BoolTagContainsVariableData;
import com.alexander.ucm.variable_data.bool.calc.BoolAndVariableData;
import com.alexander.ucm.variable_data.bool.calc.BoolEqualVariableData;
import com.alexander.ucm.variable_data.bool.calc.BoolInstanceofVariableData;
import com.alexander.ucm.variable_data.bool.calc.BoolLessOrEqualVariableData;
import com.alexander.ucm.variable_data.bool.calc.BoolLessThanVariableData;
import com.alexander.ucm.variable_data.bool.calc.BoolListContainsAnyVariableData;
import com.alexander.ucm.variable_data.bool.calc.BoolListContainsNoneVariableData;
import com.alexander.ucm.variable_data.bool.calc.BoolListContainsVariableData;
import com.alexander.ucm.variable_data.bool.calc.BoolMoreOrEqualVariableData;
import com.alexander.ucm.variable_data.bool.calc.BoolMoreThanVariableData;
import com.alexander.ucm.variable_data.bool.calc.BoolNotNullVariableData;
import com.alexander.ucm.variable_data.bool.calc.BoolNotVariableData;
import com.alexander.ucm.variable_data.bool.calc.BoolOrVariableData;
import com.alexander.ucm.variable_data.bool.calc.BoolStringContainsVariableData;
import com.alexander.ucm.variable_data.bounding_box.BBAtVariableData;
import com.alexander.ucm.variable_data.bounding_box.BBFromEntityVariableData;
import com.alexander.ucm.variable_data.bounding_box.BBInflatedVariableData;
import com.alexander.ucm.variable_data.bounding_box.BBNewVariableData;
import com.alexander.ucm.variable_data.bounding_box.BBOnVariableData;
import com.alexander.ucm.variable_data.bounding_box.BBRepositionedAtVariableData;
import com.alexander.ucm.variable_data.bounding_box.BBRepositionedOnVariableData;
import com.alexander.ucm.variable_data.clazz.ClassByNameVariableData;
import com.alexander.ucm.variable_data.clazz.ClassFromDataVariableData;
import com.alexander.ucm.variable_data.component.ComponentAddVariableData;
import com.alexander.ucm.variable_data.component.ComponentEntityCustomNameVariableData;
import com.alexander.ucm.variable_data.component.ComponentEntityNameVariableData;
import com.alexander.ucm.variable_data.component.ComponentFromStringDecodedVariableData;
import com.alexander.ucm.variable_data.component.ComponentFromStringVariableData;
import com.alexander.ucm.variable_data.component.ComponentNewVariableData;
import com.alexander.ucm.variable_data.component.ComponentTranslatableVariableData;
import com.alexander.ucm.variable_data.component.ComponentWithStyleVariableData;
import com.alexander.ucm.variable_data.data_override.DataOverrideNewVariableData;
import com.alexander.ucm.variable_data.entity.EntityByIDVariableData;
import com.alexander.ucm.variable_data.entity.EntityByUUIDVariableData;
import com.alexander.ucm.variable_data.entity.EntityControlledVehicleVariableData;
import com.alexander.ucm.variable_data.entity.EntityControllingPassengerVariableData;
import com.alexander.ucm.variable_data.entity.EntityLastHurtByMobVariableData;
import com.alexander.ucm.variable_data.entity.EntityLastHurtByPlayerVariableData;
import com.alexander.ucm.variable_data.entity.EntityLastHurtMobVariableData;
import com.alexander.ucm.variable_data.entity.EntityLocalPlayerVariableData;
import com.alexander.ucm.variable_data.entity.EntityMobTargetVariableData;
import com.alexander.ucm.variable_data.entity.EntityPassengerVariableData;
import com.alexander.ucm.variable_data.entity.EntityRootVehicleVariableData;
import com.alexander.ucm.variable_data.entity.EntityVehicleVariableData;
import com.alexander.ucm.variable_data.itemstack.ItemStackFromLivingSlotVariableData;
import com.alexander.ucm.variable_data.itemstack.ItemStackFromNBTVariableData;
import com.alexander.ucm.variable_data.itemstack.ItemStackLivingUsedItemVariableData;
import com.alexander.ucm.variable_data.itemstack.ItemStackNewVariableData;
import com.alexander.ucm.variable_data.itemstack.ItemStackVariableVariableData;
import com.alexander.ucm.variable_data.keyed_data.KeyedDataNewVariableData;
import com.alexander.ucm.variable_data.level.LevelFromEntityVariableData;
import com.alexander.ucm.variable_data.list.ListAddAllVariableData;
import com.alexander.ucm.variable_data.list.ListAddVariableData;
import com.alexander.ucm.variable_data.list.ListAllEntitiesInLevelVariableData;
import com.alexander.ucm.variable_data.list.ListEntitiesInBBVariableData;
import com.alexander.ucm.variable_data.list.ListEntityPassengersVariableData;
import com.alexander.ucm.variable_data.list.ListFromNBTVariableData;
import com.alexander.ucm.variable_data.list.ListLivingArmourVariableData;
import com.alexander.ucm.variable_data.list.ListNewVariableData;
import com.alexander.ucm.variable_data.list.ListRegistryContentsVariableData;
import com.alexander.ucm.variable_data.list.ListRemoveIfVariableData;
import com.alexander.ucm.variable_data.list.ListTagContentsVariableData;
import com.alexander.ucm.variable_data.list.ListTagNamesVariableData;
import com.alexander.ucm.variable_data.misc.AddAttributeModifierToLivingVariableData;
import com.alexander.ucm.variable_data.misc.AddKeyedDataVariableData;
import com.alexander.ucm.variable_data.misc.DismountEntityVariableData;
import com.alexander.ucm.variable_data.misc.DoBeforeReturnVariableData;
import com.alexander.ucm.variable_data.misc.DoMultiVariableData;
import com.alexander.ucm.variable_data.misc.EjectEntityPassengersVariableData;
import com.alexander.ucm.variable_data.misc.ExtinguishEntityVariableData;
import com.alexander.ucm.variable_data.misc.ForCountVariableData;
import com.alexander.ucm.variable_data.misc.ForEachVariableData;
import com.alexander.ucm.variable_data.misc.FromKeyLastVariableData;
import com.alexander.ucm.variable_data.misc.FromKeyVariableData;
import com.alexander.ucm.variable_data.misc.FromListVariableData;
import com.alexander.ucm.variable_data.misc.FromNBTVariableData;
import com.alexander.ucm.variable_data.misc.FromStoredDataVariableData;
import com.alexander.ucm.variable_data.misc.HealLivingVariableData;
import com.alexander.ucm.variable_data.misc.IfVariableData;
import com.alexander.ucm.variable_data.misc.KnockbackLivingVariableData;
import com.alexander.ucm.variable_data.misc.LeashToVariableData;
import com.alexander.ucm.variable_data.misc.LivingJumpVariableData;
import com.alexander.ucm.variable_data.misc.LivingStopUsingItemVariableData;
import com.alexander.ucm.variable_data.misc.LivingSwapHandItemsVariableData;
import com.alexander.ucm.variable_data.misc.LivingSwingHandVariableData;
import com.alexander.ucm.variable_data.misc.LoadNBTIntoEntityVariableData;
import com.alexander.ucm.variable_data.misc.LookAtVariableData;
import com.alexander.ucm.variable_data.misc.MoveEntityVariableData;
import com.alexander.ucm.variable_data.misc.NullVariableData;
import com.alexander.ucm.variable_data.misc.PlaySoundVariableData;
import com.alexander.ucm.variable_data.misc.PrintDebugVariableData;
import com.alexander.ucm.variable_data.misc.PushEntityVariableData;
import com.alexander.ucm.variable_data.misc.RemoveAttributeModifierFromLivingVariableData;
import com.alexander.ucm.variable_data.misc.RemoveEntityVariableData;
import com.alexander.ucm.variable_data.misc.RemoveItemCooldownVariableData;
import com.alexander.ucm.variable_data.misc.RemoveKeyedDataVariableData;
import com.alexander.ucm.variable_data.misc.RemoveStoredDataVariableData;
import com.alexander.ucm.variable_data.misc.SetVariableData;
import com.alexander.ucm.variable_data.misc.SpawnCustomisableParticleVariableData;
import com.alexander.ucm.variable_data.misc.StoreDataVariableData;
import com.alexander.ucm.variable_data.misc.TriggerUCMEventVariableData;
import com.alexander.ucm.variable_data.misc.WhileVariableData;
import com.alexander.ucm.variable_data.nbt.NBTAddBoolVariableData;
import com.alexander.ucm.variable_data.nbt.NBTAddListVariableData;
import com.alexander.ucm.variable_data.nbt.NBTAddNBTVariableData;
import com.alexander.ucm.variable_data.nbt.NBTAddNumVariableData;
import com.alexander.ucm.variable_data.nbt.NBTAddStringVariableData;
import com.alexander.ucm.variable_data.nbt.NBTFromDataSaveVariableData;
import com.alexander.ucm.variable_data.nbt.NBTFromEntitySaveVariableData;
import com.alexander.ucm.variable_data.nbt.NBTFromItemStackSaveVariableData;
import com.alexander.ucm.variable_data.nbt.NBTFromItemStackVariableData;
import com.alexander.ucm.variable_data.nbt.NBTFromNBTVariableData;
import com.alexander.ucm.variable_data.nbt.NBTNewVariableData;
import com.alexander.ucm.variable_data.number.NumDistanceBetweenVariableData;
import com.alexander.ucm.variable_data.number.NumEntityBBHeightVariableData;
import com.alexander.ucm.variable_data.number.NumEntityBBWidthVariableData;
import com.alexander.ucm.variable_data.number.NumEntityBlockJumpFactorVariableData;
import com.alexander.ucm.variable_data.number.NumEntityBlockSpeedFactorVariableData;
import com.alexander.ucm.variable_data.number.NumEntityDrownTimeVariableData;
import com.alexander.ucm.variable_data.number.NumEntityEyeHeightVariableData;
import com.alexander.ucm.variable_data.number.NumEntityFallDistanceVariableData;
import com.alexander.ucm.variable_data.number.NumEntityFreezeTimeVariableData;
import com.alexander.ucm.variable_data.number.NumEntityHeadYawVariableData;
import com.alexander.ucm.variable_data.number.NumEntityIDVariableData;
import com.alexander.ucm.variable_data.number.NumEntityInvulTimeVariableData;
import com.alexander.ucm.variable_data.number.NumEntityMaxDrownTimeVariableData;
import com.alexander.ucm.variable_data.number.NumEntityMaxFreezeTimeVariableData;
import com.alexander.ucm.variable_data.number.NumEntityPickRadiusVariableData;
import com.alexander.ucm.variable_data.number.NumEntityPitchLastTickVariableData;
import com.alexander.ucm.variable_data.number.NumEntityPitchVariableData;
import com.alexander.ucm.variable_data.number.NumEntitySecondsAliveVariableData;
import com.alexander.ucm.variable_data.number.NumEntitySecondsOnFireVariableData;
import com.alexander.ucm.variable_data.number.NumEntityStepHeightVariableData;
import com.alexander.ucm.variable_data.number.NumEntityTickCountVariableData;
import com.alexander.ucm.variable_data.number.NumEntityYawLastTickVariableData;
import com.alexander.ucm.variable_data.number.NumEntityYawVariableData;
import com.alexander.ucm.variable_data.number.NumFirstIndexOfStringVariableData;
import com.alexander.ucm.variable_data.number.NumFromNBTByteVariableData;
import com.alexander.ucm.variable_data.number.NumFromNBTFloatVariableData;
import com.alexander.ucm.variable_data.number.NumFromNBTIntVariableData;
import com.alexander.ucm.variable_data.number.NumFromNBTLongVariableData;
import com.alexander.ucm.variable_data.number.NumFromNBTShortVariableData;
import com.alexander.ucm.variable_data.number.NumFromNBTVariableData;
import com.alexander.ucm.variable_data.number.NumFromStringVariableData;
import com.alexander.ucm.variable_data.number.NumItemCooldownPercentVariableData;
import com.alexander.ucm.variable_data.number.NumItemStackCountVariableData;
import com.alexander.ucm.variable_data.number.NumLastIndexOfStringVariableData;
import com.alexander.ucm.variable_data.number.NumLevelDayTimeVariableData;
import com.alexander.ucm.variable_data.number.NumLevelGameTimeVariableData;
import com.alexander.ucm.variable_data.number.NumListIndexOfVariableData;
import com.alexander.ucm.variable_data.number.NumListSizeVariableData;
import com.alexander.ucm.variable_data.number.NumLivingAbsorptionAmountVariableData;
import com.alexander.ucm.variable_data.number.NumLivingAttributeBaseValueVariableData;
import com.alexander.ucm.variable_data.number.NumLivingAttributeValueVariableData;
import com.alexander.ucm.variable_data.number.NumLivingBodyYawLastTickVariableData;
import com.alexander.ucm.variable_data.number.NumLivingBodyYawVariableData;
import com.alexander.ucm.variable_data.number.NumLivingDeathTimeVariableData;
import com.alexander.ucm.variable_data.number.NumLivingEffectAmplifierVariableData;
import com.alexander.ucm.variable_data.number.NumLivingEffectTimeVariableData;
import com.alexander.ucm.variable_data.number.NumLivingExperienceRewardVariableData;
import com.alexander.ucm.variable_data.number.NumLivingHeadYawLastTickVariableData;
import com.alexander.ucm.variable_data.number.NumLivingHealthVariableData;
import com.alexander.ucm.variable_data.number.NumLivingHurtTimeVariableData;
import com.alexander.ucm.variable_data.number.NumLivingJumpBoostPowerVariableData;
import com.alexander.ucm.variable_data.number.NumLivingJumpPowerVariableData;
import com.alexander.ucm.variable_data.number.NumLivingLastHurtByMobTimestampVariableData;
import com.alexander.ucm.variable_data.number.NumLivingLastHurtByPlayerTimestampVariableData;
import com.alexander.ucm.variable_data.number.NumLivingLastHurtMobTimestampVariableData;
import com.alexander.ucm.variable_data.number.NumLivingLastReceivedDamageVariableData;
import com.alexander.ucm.variable_data.number.NumLivingMaxHealthVariableData;
import com.alexander.ucm.variable_data.number.NumLivingScaleVariableData;
import com.alexander.ucm.variable_data.number.NumLivingSoundVolumeVariableData;
import com.alexander.ucm.variable_data.number.NumLivingSwingDurationVariableData;
import com.alexander.ucm.variable_data.number.NumLivingTimeUsingItemVariableData;
import com.alexander.ucm.variable_data.number.NumLivingVoicePitchVariableData;
import com.alexander.ucm.variable_data.number.NumNewVariableData;
import com.alexander.ucm.variable_data.number.NumPartialTickVariableData;
import com.alexander.ucm.variable_data.number.NumPitchToFaceVariableData;
import com.alexander.ucm.variable_data.number.NumPlayerFlySpeedVariableData;
import com.alexander.ucm.variable_data.number.NumPlayerFoodExhaustionVariableData;
import com.alexander.ucm.variable_data.number.NumPlayerFoodLevelVariableData;
import com.alexander.ucm.variable_data.number.NumPlayerFoodSaturationVariableData;
import com.alexander.ucm.variable_data.number.NumPlayerTotalXPVariableData;
import com.alexander.ucm.variable_data.number.NumPlayerWalkSpeedVariableData;
import com.alexander.ucm.variable_data.number.NumPlayerXPLevelVariableData;
import com.alexander.ucm.variable_data.number.NumPlayerXPNeededForNextLevelVariableData;
import com.alexander.ucm.variable_data.number.NumPlayerXPProgressPercentVariableData;
import com.alexander.ucm.variable_data.number.NumRandomBetweenVariableData;
import com.alexander.ucm.variable_data.number.NumRandomFloatVariableData;
import com.alexander.ucm.variable_data.number.NumRandomGaussianVariableData;
import com.alexander.ucm.variable_data.number.NumRandomVariableData;
import com.alexander.ucm.variable_data.number.NumStoredDataDurationVariableData;
import com.alexander.ucm.variable_data.number.NumStoredDataTimerVariableData;
import com.alexander.ucm.variable_data.number.NumVec3XVariableData;
import com.alexander.ucm.variable_data.number.NumVec3YVariableData;
import com.alexander.ucm.variable_data.number.NumVec3ZVariableData;
import com.alexander.ucm.variable_data.number.NumYawToFaceVariableData;
import com.alexander.ucm.variable_data.number.calc.NumAbsVariableData;
import com.alexander.ucm.variable_data.number.calc.NumAddVariableData;
import com.alexander.ucm.variable_data.number.calc.NumCbrtVariableData;
import com.alexander.ucm.variable_data.number.calc.NumCeilVariableData;
import com.alexander.ucm.variable_data.number.calc.NumClampVariableData;
import com.alexander.ucm.variable_data.number.calc.NumCosVariableData;
import com.alexander.ucm.variable_data.number.calc.NumDivideVariableData;
import com.alexander.ucm.variable_data.number.calc.NumFloorVariableData;
import com.alexander.ucm.variable_data.number.calc.NumInvertVariableData;
import com.alexander.ucm.variable_data.number.calc.NumLerpVariableData;
import com.alexander.ucm.variable_data.number.calc.NumMaxVariableData;
import com.alexander.ucm.variable_data.number.calc.NumMinVariableData;
import com.alexander.ucm.variable_data.number.calc.NumModuloVariableData;
import com.alexander.ucm.variable_data.number.calc.NumMultiplyVariableData;
import com.alexander.ucm.variable_data.number.calc.NumPowerVariableData;
import com.alexander.ucm.variable_data.number.calc.NumRoundVariableData;
import com.alexander.ucm.variable_data.number.calc.NumSinVariableData;
import com.alexander.ucm.variable_data.number.calc.NumSqrtVariableData;
import com.alexander.ucm.variable_data.number.calc.NumSubtractVariableData;
import com.alexander.ucm.variable_data.number.calc.NumTanVariableData;
import com.alexander.ucm.variable_data.number.calc.NumToDegreesVariableData;
import com.alexander.ucm.variable_data.number.calc.NumToRadiansVariableData;
import com.alexander.ucm.variable_data.string.StringClassNameSimpleVariableData;
import com.alexander.ucm.variable_data.string.StringClassNameVariableData;
import com.alexander.ucm.variable_data.string.StringEntityPistonReactionVariableData;
import com.alexander.ucm.variable_data.string.StringEntityPoseVariableData;
import com.alexander.ucm.variable_data.string.StringEntitySoundSourceVariableData;
import com.alexander.ucm.variable_data.string.StringEntityTypeVariableData;
import com.alexander.ucm.variable_data.string.StringEntityUUIDVariableData;
import com.alexander.ucm.variable_data.string.StringFromComponentEncodedVariableData;
import com.alexander.ucm.variable_data.string.StringFromComponentVariableData;
import com.alexander.ucm.variable_data.string.StringFromNBTVariableData;
import com.alexander.ucm.variable_data.string.StringItemTypeVariableData;
import com.alexander.ucm.variable_data.string.StringLevelDifficultyVariableData;
import com.alexander.ucm.variable_data.string.StringLevelDimensionVariableData;
import com.alexander.ucm.variable_data.string.StringLivingHandUsingItemVariableData;
import com.alexander.ucm.variable_data.string.StringLivingLastDamageTypeVariableData;
import com.alexander.ucm.variable_data.string.StringMobSpawnTypeVariableData;
import com.alexander.ucm.variable_data.string.StringNewVariableData;
import com.alexander.ucm.variable_data.string.calc.StringAddVariableData;
import com.alexander.ucm.variable_data.string.calc.StringLowerCaseVariableData;
import com.alexander.ucm.variable_data.string.calc.StringReplaceVariableData;
import com.alexander.ucm.variable_data.string.calc.StringSubstringVariableData;
import com.alexander.ucm.variable_data.string.calc.StringToStringVariableData;
import com.alexander.ucm.variable_data.string.calc.StringUpperCaseVariableData;
import com.alexander.ucm.variable_data.vec3.Vec3BBCentreVariableData;
import com.alexander.ucm.variable_data.vec3.Vec3BBMaxVariableData;
import com.alexander.ucm.variable_data.vec3.Vec3BBMinVariableData;
import com.alexander.ucm.variable_data.vec3.Vec3BBSizeVariableData;
import com.alexander.ucm.variable_data.vec3.Vec3EntityEyePositionVariableData;
import com.alexander.ucm.variable_data.vec3.Vec3EntityMotionVariableData;
import com.alexander.ucm.variable_data.vec3.Vec3EntityPositionLastFrameVariableData;
import com.alexander.ucm.variable_data.vec3.Vec3EntityPositionLastTickVariableData;
import com.alexander.ucm.variable_data.vec3.Vec3EntityPositionVariableData;
import com.alexander.ucm.variable_data.vec3.Vec3EntitySpeedMultiplierVariableData;
import com.alexander.ucm.variable_data.vec3.Vec3LerpVariableData;
import com.alexander.ucm.variable_data.vec3.Vec3MultiplyVariableData;
import com.alexander.ucm.variable_data.vec3.Vec3NewVariableData;
import com.alexander.ucm.variable_data.vec3.Vec3OffsetVariableData;
import com.alexander.ucm.variable_data.vec3.Vec3ZeroVariableData;
import com.google.common.collect.Lists;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.IForgeRegistry;
import net.minecraftforge.registries.RegistryBuilder;
import net.minecraftforge.registries.RegistryObject;

public class VariableDataTypeInit {

	public static final ResourceKey<Registry<VariableDataType<?>>> KEY = ResourceKey.createRegistryKey(new ResourceLocation(UCM.MODID, "variable_data_type"));
	public static final DeferredRegister<VariableDataType<?>> REGISTER = DeferredRegister.create(KEY, UCM.MODID);
    public static final Supplier<IForgeRegistry<VariableDataType<?>>> REGISTRY = REGISTER.makeRegistry(RegistryBuilder::new);
    
    // NUMBER
    
    public static final RegistryObject<VariableDataType<NumNewVariableData>> NUM_NEW = REGISTER.register("num_new", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
    	Codec.DOUBLE.optionalFieldOf("value", 0.0D).forGetter(data -> data.value)
    ).apply(builder, NumNewVariableData::new)), NumNewVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumVec3XVariableData>> NUM_VEC3_X = REGISTER.register("num_vec3_x", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
    	VariableData.CODEC.fieldOf("vec3").forGetter(data -> data.vec3)
    ).apply(builder, NumVec3XVariableData::new)), NumVec3XVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumVec3YVariableData>> NUM_VEC3_Y = REGISTER.register("num_vec3_y", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("vec3").forGetter(data -> data.vec3)
    ).apply(builder, NumVec3YVariableData::new)), NumVec3YVariableData::load));
        
    public static final RegistryObject<VariableDataType<NumVec3ZVariableData>> NUM_VEC3_Z = REGISTER.register("num_vec3_z", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("vec3").forGetter(data -> data.vec3)
    ).apply(builder, NumVec3ZVariableData::new)), NumVec3ZVariableData::load));
       
    public static final RegistryObject<VariableDataType<NumEntityIDVariableData>> NUM_ENTITY_ID = REGISTER.register("num_entity_id", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
    	VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumEntityIDVariableData::new)), NumEntityIDVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumFirstIndexOfStringVariableData>> NUM_FIRST_INDEX_OF_STRING = REGISTER.register("num_first_index_of_string", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, NumFirstIndexOfStringVariableData::new)), NumFirstIndexOfStringVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLastIndexOfStringVariableData>> NUM_LAST_INDEX_OF_STRING = REGISTER.register("num_last_index_of_string", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, NumLastIndexOfStringVariableData::new)), NumLastIndexOfStringVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumAbsVariableData>> NUM_ABS = REGISTER.register("num_abs", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("num").forGetter(data -> data.num)
    ).apply(builder, NumAbsVariableData::new)), NumAbsVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumAddVariableData>> NUM_ADD = REGISTER.register("num_add", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, NumAddVariableData::new)), NumAddVariableData::load));
      
    public static final RegistryObject<VariableDataType<NumCbrtVariableData>> NUM_CBRT = REGISTER.register("num_cbrt", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("num").forGetter(data -> data.num)
    ).apply(builder, NumCbrtVariableData::new)), NumCbrtVariableData::load));
    	    
    public static final RegistryObject<VariableDataType<NumCeilVariableData>> NUM_CEIL = REGISTER.register("num_ceil", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("num").forGetter(data -> data.num)
    ).apply(builder, NumCeilVariableData::new)), NumCeilVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumClampVariableData>> NUM_CLAMP = REGISTER.register("num_clamp", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("num").forGetter(data -> data.num),
        VariableData.CODEC.fieldOf("min").forGetter(data -> data.min),
        VariableData.CODEC.fieldOf("max").forGetter(data -> data.max)
    ).apply(builder, NumClampVariableData::new)), NumClampVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumCosVariableData>> NUM_COS = REGISTER.register("num_cos", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("num").forGetter(data -> data.num)
    ).apply(builder, NumCosVariableData::new)), NumCosVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumDivideVariableData>> NUM_DIVIDE = REGISTER.register("num_divide", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, NumDivideVariableData::new)), NumDivideVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumFloorVariableData>> NUM_FLOOR = REGISTER.register("num_floor", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("num").forGetter(data -> data.num)
    ).apply(builder, NumFloorVariableData::new)), NumFloorVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumInvertVariableData>> NUM_INVERT = REGISTER.register("num_invert", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("num").forGetter(data -> data.num)
    ).apply(builder, NumInvertVariableData::new)), NumInvertVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLerpVariableData>> NUM_LERP = REGISTER.register("num_lerp", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("lerp").forGetter(data -> data.lerp),
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, NumLerpVariableData::new)), NumLerpVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumMaxVariableData>> NUM_MAX = REGISTER.register("num_max", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, NumMaxVariableData::new)), NumMaxVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumMinVariableData>> NUM_MIN = REGISTER.register("num_min", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, NumMinVariableData::new)), NumMinVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumModuloVariableData>> NUM_MODULO = REGISTER.register("num_modulo", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, NumModuloVariableData::new)), NumModuloVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumMultiplyVariableData>> NUM_MULTIPLY = REGISTER.register("num_multiply", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, NumMultiplyVariableData::new)), NumMultiplyVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumPowerVariableData>> NUM_POWER = REGISTER.register("num_power", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, NumPowerVariableData::new)), NumPowerVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumSinVariableData>> NUM_SIN = REGISTER.register("num_sin", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("num").forGetter(data -> data.num)
    ).apply(builder, NumSinVariableData::new)), NumSinVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumSqrtVariableData>> NUM_SQRT = REGISTER.register("num_sqrt", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("num").forGetter(data -> data.num)
    ).apply(builder, NumSqrtVariableData::new)), NumSqrtVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumSubtractVariableData>> NUM_SUBTRACT = REGISTER.register("num_subtract", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, NumSubtractVariableData::new)), NumSubtractVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumRoundVariableData>> NUM_ROUND = REGISTER.register("num_round", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, NumRoundVariableData::new)), NumRoundVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumTanVariableData>> NUM_TAN = REGISTER.register("num_tan", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("num").forGetter(data -> data.num)
    ).apply(builder, NumTanVariableData::new)), NumTanVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumToDegreesVariableData>> NUM_TO_DEGREES = REGISTER.register("num_to_degrees", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("num").forGetter(data -> data.num)
    ).apply(builder, NumToDegreesVariableData::new)), NumToDegreesVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumToRadiansVariableData>> NUM_TO_RADIANS = REGISTER.register("num_to_radians", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("num").forGetter(data -> data.num)
    ).apply(builder, NumToRadiansVariableData::new)), NumToRadiansVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumListSizeVariableData>> NUM_LIST_SIZE = REGISTER.register("num_list_size", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("list").forGetter(data -> data.list)
    ).apply(builder, NumListSizeVariableData::new)), NumListSizeVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumFromStringVariableData>> NUM_FROM_STRING = REGISTER.register("num_from_string", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("string").forGetter(data -> data.string)
    ).apply(builder, NumFromStringVariableData::new)), NumFromStringVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumFromNBTVariableData>> NUM_FROM_NBT = REGISTER.register("num_from_nbt", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("nbt").forGetter(data -> data.nbt),
        VariableData.CODEC.fieldOf("name").forGetter(data -> data.name)
    ).apply(builder, NumFromNBTVariableData::new)), NumFromNBTVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumFromNBTIntVariableData>> NUM_FROM_NBT_INT = REGISTER.register("num_from_nbt_int", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("nbt").forGetter(data -> data.nbt),
        VariableData.CODEC.fieldOf("name").forGetter(data -> data.name)
    ).apply(builder, NumFromNBTIntVariableData::new)), NumFromNBTIntVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumFromNBTFloatVariableData>> NUM_FROM_NBT_FLOAT = REGISTER.register("num_from_nbt_float", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("nbt").forGetter(data -> data.nbt),
        VariableData.CODEC.fieldOf("name").forGetter(data -> data.name)
    ).apply(builder, NumFromNBTFloatVariableData::new)), NumFromNBTFloatVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumFromNBTLongVariableData>> NUM_FROM_NBT_LONG = REGISTER.register("num_from_nbt_long", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("nbt").forGetter(data -> data.nbt),
        VariableData.CODEC.fieldOf("name").forGetter(data -> data.name)
    ).apply(builder, NumFromNBTLongVariableData::new)), NumFromNBTLongVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumFromNBTShortVariableData>> NUM_FROM_NBT_SHORT = REGISTER.register("num_from_nbt_short", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("nbt").forGetter(data -> data.nbt),
        VariableData.CODEC.fieldOf("name").forGetter(data -> data.name)
    ).apply(builder, NumFromNBTShortVariableData::new)), NumFromNBTShortVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumFromNBTByteVariableData>> NUM_FROM_NBT_BYTE = REGISTER.register("num_from_nbt_byte", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("nbt").forGetter(data -> data.nbt),
        VariableData.CODEC.fieldOf("name").forGetter(data -> data.name)
    ).apply(builder, NumFromNBTByteVariableData::new)), NumFromNBTByteVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumRandomVariableData>> NUM_RANDOM = REGISTER.register("num_random", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("max").forGetter(data -> data.max)
    ).apply(builder, NumRandomVariableData::new)), NumRandomVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumRandomBetweenVariableData>> NUM_RANDOM_BETWEEN = REGISTER.register("num_random_between", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
    	VariableData.CODEC.fieldOf("min").forGetter(data -> data.min),
    	VariableData.CODEC.fieldOf("max").forGetter(data -> data.max)
    ).apply(builder, NumRandomBetweenVariableData::new)), NumRandomBetweenVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumRandomFloatVariableData>> NUM_RANDOM_FLOAT = REGISTER.register("num_random_float", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.optionalFieldOf("multiplier", new NumNewVariableData(1)).forGetter(data -> data.multiplier)
    ).apply(builder, NumRandomFloatVariableData::new)), NumRandomFloatVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumRandomGaussianVariableData>> NUM_RANDOM_GAUSSIAN = REGISTER.register("num_random_gaussian", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.optionalFieldOf("multiplier", new NumNewVariableData(1)).forGetter(data -> data.multiplier)
    ).apply(builder, NumRandomGaussianVariableData::new)), NumRandomGaussianVariableData::load));
        
    public static final RegistryObject<VariableDataType<NumStoredDataTimerVariableData>> NUM_STORED_DATA_TIMER = REGISTER.register("num_stored_data_timer", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("storing").forGetter(data -> data.storing),
        VariableData.CODEC.fieldOf("storage_key").forGetter(data -> data.storageKey)
    ).apply(builder, NumStoredDataTimerVariableData::new)), NumStoredDataTimerVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumStoredDataDurationVariableData>> NUM_STORED_DATA_DURATION = REGISTER.register("num_stored_data_duration", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("storing").forGetter(data -> data.storing),
        VariableData.CODEC.fieldOf("storage_key").forGetter(data -> data.storageKey)
    ).apply(builder, NumStoredDataDurationVariableData::new)), NumStoredDataDurationVariableData::load));
      
    public static final RegistryObject<VariableDataType<NumListIndexOfVariableData>> NUM_LIST_INDEX_OF = REGISTER.register("num_list_index_of", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("list").forGetter(data -> data.list),
        VariableData.CODEC.fieldOf("data").forGetter(data -> data.data)
    ).apply(builder, NumListIndexOfVariableData::new)), NumListIndexOfVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumPitchToFaceVariableData>> NUM_PITCH_TO_FACE = REGISTER.register("num_pitch_to_face", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, NumPitchToFaceVariableData::new)), NumPitchToFaceVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumYawToFaceVariableData>> NUM_YAW_TO_FACE = REGISTER.register("num_yaw_to_face", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, NumYawToFaceVariableData::new)), NumYawToFaceVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumEntityBBHeightVariableData>> NUM_ENTITY_BB_HEIGHT = REGISTER.register("num_entity_bb_height", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumEntityBBHeightVariableData::new)), NumEntityBBHeightVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumEntityBBWidthVariableData>> NUM_ENTITY_BB_WIDTH = REGISTER.register("num_entity_bb_width", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumEntityBBWidthVariableData::new)), NumEntityBBWidthVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumEntityEyeHeightVariableData>> NUM_ENTITY_EYE_HEIGHT = REGISTER.register("num_entity_eye_height", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumEntityEyeHeightVariableData::new)), NumEntityEyeHeightVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumEntityFallDistanceVariableData>> NUM_ENTITY_FALL_DISTANCE = REGISTER.register("num_entity_fall_distance", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumEntityFallDistanceVariableData::new)), NumEntityFallDistanceVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumEntityInvulTimeVariableData>> NUM_ENTITY_INVUL_TIME = REGISTER.register("num_entity_invul_time", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumEntityInvulTimeVariableData::new)), NumEntityInvulTimeVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumEntityPitchLastTickVariableData>> NUM_ENTITY_PITCH_LAST_TICK = REGISTER.register("num_entity_pitch_last_tick", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumEntityPitchLastTickVariableData::new)), NumEntityPitchLastTickVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumEntityPitchVariableData>> NUM_ENTITY_PITCH = REGISTER.register("num_entity_pitch", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumEntityPitchVariableData::new)), NumEntityPitchVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumEntitySecondsAliveVariableData>> NUM_ENTITY_SECONDS_ALIVE = REGISTER.register("num_entity_seconds_alive", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumEntitySecondsAliveVariableData::new)), NumEntitySecondsAliveVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumEntityStepHeightVariableData>> NUM_ENTITY_STEP_HEIGHT = REGISTER.register("num_entity_step_height", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumEntityStepHeightVariableData::new)), NumEntityStepHeightVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumEntityYawLastTickVariableData>> NUM_ENTITY_YAW_LAST_TICK = REGISTER.register("num_entity_yaw_last_tick", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumEntityYawLastTickVariableData::new)), NumEntityYawLastTickVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumEntityYawVariableData>> NUM_ENTITY_YAW = REGISTER.register("num_entity_yaw", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumEntityYawVariableData::new)), NumEntityYawVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumEntityTickCountVariableData>> NUM_ENTITY_TICK_COUNT = REGISTER.register("num_entity_tick_count", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumEntityTickCountVariableData::new)), NumEntityTickCountVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumDistanceBetweenVariableData>> NUM_DISTANCE_BETWEEN = REGISTER.register("num_distance_between", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, NumDistanceBetweenVariableData::new)), NumDistanceBetweenVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumEntitySecondsOnFireVariableData>> NUM_ENTITY_SECONDS_ON_FIRE = REGISTER.register("num_entity_seconds_on_fire", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumEntitySecondsOnFireVariableData::new)), NumEntitySecondsOnFireVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumEntityPickRadiusVariableData>> NUM_ENTITY_PICK_RADIUS = REGISTER.register("num_entity_pick_radius", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumEntityPickRadiusVariableData::new)), NumEntityPickRadiusVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumEntityDrownTimeVariableData>> NUM_ENTITY_DROWN_TIME = REGISTER.register("num_entity_drown_time", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumEntityDrownTimeVariableData::new)), NumEntityDrownTimeVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumEntityFreezeTimeVariableData>> NUM_ENTITY_FREEZE_TIME = REGISTER.register("num_entity_freeze_time", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumEntityFreezeTimeVariableData::new)), NumEntityFreezeTimeVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumEntityMaxDrownTimeVariableData>> NUM_ENTITY_MAX_DROWN_TIME = REGISTER.register("num_entity_max_drown_time", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumEntityMaxDrownTimeVariableData::new)), NumEntityMaxDrownTimeVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumEntityMaxFreezeTimeVariableData>> NUM_ENTITY_MAX_FREEZE_TIME = REGISTER.register("num_entity_max_freeze_time", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumEntityMaxFreezeTimeVariableData::new)), NumEntityMaxFreezeTimeVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumEntityBlockJumpFactorVariableData>> NUM_ENTITY_BLOCK_JUMP_FACTOR = REGISTER.register("num_entity_block_jump_factor", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumEntityBlockJumpFactorVariableData::new)), NumEntityBlockJumpFactorVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumEntityBlockSpeedFactorVariableData>> NUM_ENTITY_BLOCK_SPEED_FACTOR = REGISTER.register("num_entity_block_speed_factor", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumEntityBlockSpeedFactorVariableData::new)), NumEntityBlockSpeedFactorVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumPartialTickVariableData>> NUM_PARTIAL_TICK = REGISTER.register("num_partial_tick", VariableDataType.create(() -> Codec.unit(NumPartialTickVariableData::new), NumPartialTickVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLivingAttributeBaseValueVariableData>> NUM_LIVING_ATTRIBUTE_BASE_VALUE = REGISTER.register("num_living_attribute_base_value", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity),
        VariableData.CODEC.fieldOf("attribute").forGetter(data -> data.attribute)
    ).apply(builder, NumLivingAttributeBaseValueVariableData::new)), NumLivingAttributeBaseValueVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLivingAttributeValueVariableData>> NUM_LIVING_ATTRIBUTE_VALUE = REGISTER.register("num_living_attribute_value", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity),
        VariableData.CODEC.fieldOf("attribute").forGetter(data -> data.attribute)
    ).apply(builder, NumLivingAttributeValueVariableData::new)), NumLivingAttributeValueVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLivingBodyYawLastTickVariableData>> NUM_LIVING_BODY_YAW_LAST_TICK = REGISTER.register("num_living_body_yaw_last_tick", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumLivingBodyYawLastTickVariableData::new)), NumLivingBodyYawLastTickVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLivingBodyYawVariableData>> NUM_LIVING_BODY_YAW = REGISTER.register("num_living_body_yaw", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumLivingBodyYawVariableData::new)), NumLivingBodyYawVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLivingDeathTimeVariableData>> NUM_LIVING_DEATH_TIME = REGISTER.register("num_living_death_time", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumLivingDeathTimeVariableData::new)), NumLivingDeathTimeVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLivingEffectAmplifierVariableData>> NUM_LIVING_EFFECT_AMPLIFIER = REGISTER.register("num_living_effect_amplifier", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity),
        VariableData.CODEC.fieldOf("effect").forGetter(data -> data.effect)
    ).apply(builder, NumLivingEffectAmplifierVariableData::new)), NumLivingEffectAmplifierVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLivingEffectTimeVariableData>> NUM_LIVING_EFFECT_TIME = REGISTER.register("num_living_effect_time", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity),
        VariableData.CODEC.fieldOf("effect").forGetter(data -> data.effect)
    ).apply(builder, NumLivingEffectTimeVariableData::new)), NumLivingEffectTimeVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLivingExperienceRewardVariableData>> NUM_LIVING_EXPERIENCE_REWARD = REGISTER.register("num_living_experience_reward", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumLivingExperienceRewardVariableData::new)), NumLivingExperienceRewardVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLivingHeadYawLastTickVariableData>> NUM_LIVING_HEAD_YAW_LAST_TICK = REGISTER.register("num_living_head_yaw_last_tick", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumLivingHeadYawLastTickVariableData::new)), NumLivingHeadYawLastTickVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumEntityHeadYawVariableData>> NUM_ENTITY_HEAD_YAW = REGISTER.register("num_entity_head_yaw", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumEntityHeadYawVariableData::new)), NumEntityHeadYawVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLivingHurtTimeVariableData>> NUM_LIVING_HURT_TIME = REGISTER.register("num_living_hurt_time", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumLivingHurtTimeVariableData::new)), NumLivingHurtTimeVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLivingLastHurtByMobTimestampVariableData>> NUM_LIVING_LAST_HURT_BY_MOB_TIMESTAMP = REGISTER.register("num_living_last_hurt_by_mob_timestamp", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumLivingLastHurtByMobTimestampVariableData::new)), NumLivingLastHurtByMobTimestampVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLivingLastHurtByPlayerTimestampVariableData>> NUM_LIVING_LAST_HURT_BY_PLAYER_TIMESTAMP = REGISTER.register("num_living_last_hurt_by_player_timestamp", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumLivingLastHurtByPlayerTimestampVariableData::new)), NumLivingLastHurtByPlayerTimestampVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLivingLastHurtMobTimestampVariableData>> NUM_LIVING_LAST_HURT_MOB_TIMESTAMP = REGISTER.register("num_living_last_hurt_mob_timestamp", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumLivingLastHurtMobTimestampVariableData::new)), NumLivingLastHurtMobTimestampVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLivingLastReceivedDamageVariableData>> NUM_LIVING_LAST_RECEIVED_DAMAGE = REGISTER.register("num_living_last_received_damage", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumLivingLastReceivedDamageVariableData::new)), NumLivingLastReceivedDamageVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLivingScaleVariableData>> NUM_LIVING_SCALE = REGISTER.register("num_living_scale", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumLivingScaleVariableData::new)), NumLivingScaleVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLivingHealthVariableData>> NUM_LIVING_HEALTH = REGISTER.register("num_living_health", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumLivingHealthVariableData::new)), NumLivingHealthVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLivingMaxHealthVariableData>> NUM_LIVING_MAX_HEALTH = REGISTER.register("num_living_max_health", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumLivingMaxHealthVariableData::new)), NumLivingMaxHealthVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLivingSwingDurationVariableData>> NUM_LIVING_SWING_DURATION = REGISTER.register("num_living_swing_duration", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumLivingSwingDurationVariableData::new)), NumLivingSwingDurationVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLivingJumpBoostPowerVariableData>> NUM_LIVING_JUMP_BOOST_POWER = REGISTER.register("num_living_jump_boost_power", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumLivingJumpBoostPowerVariableData::new)), NumLivingJumpBoostPowerVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLivingAbsorptionAmountVariableData>> NUM_LIVING_ABSORPTION_AMOUNT = REGISTER.register("num_living_absorption_amount", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumLivingAbsorptionAmountVariableData::new)), NumLivingAbsorptionAmountVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLivingJumpPowerVariableData>> NUM_LIVING_JUMP_POWER = REGISTER.register("num_living_jump_power", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumLivingJumpPowerVariableData::new)), NumLivingJumpPowerVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLivingSoundVolumeVariableData>> NUM_LIVING_SOUND_VOLUME = REGISTER.register("num_living_sound_volume", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumLivingSoundVolumeVariableData::new)), NumLivingSoundVolumeVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLivingTimeUsingItemVariableData>> NUM_LIVING_TIME_USING_ITEM = REGISTER.register("num_living_time_using_item", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumLivingTimeUsingItemVariableData::new)), NumLivingTimeUsingItemVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLivingVoicePitchVariableData>> NUM_LIVING_VOICE_PITCH = REGISTER.register("num_living_voice_pitch", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumLivingVoicePitchVariableData::new)), NumLivingVoicePitchVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumItemCooldownPercentVariableData>> NUM_ITEM_COOLDOWN_PERCENT = REGISTER.register("num_item_cooldown_percent", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity),
        VariableData.CODEC.fieldOf("item").forGetter(data -> data.item)
    ).apply(builder, NumItemCooldownPercentVariableData::new)), NumItemCooldownPercentVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumPlayerFoodExhaustionVariableData>> NUM_PLAYER_FOOD_EXHAUSTION = REGISTER.register("num_player_food_exhaustion", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumPlayerFoodExhaustionVariableData::new)), NumPlayerFoodExhaustionVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumPlayerFoodLevelVariableData>> NUM_PLAYER_FOOD_LEVEL = REGISTER.register("num_player_food_level", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumPlayerFoodLevelVariableData::new)), NumPlayerFoodLevelVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumPlayerFoodSaturationVariableData>> NUM_PLAYER_FOOD_SATURATION = REGISTER.register("num_player_food_saturation", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumPlayerFoodSaturationVariableData::new)), NumPlayerFoodSaturationVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumPlayerTotalXPVariableData>> NUM_PLAYER_TOTAL_XP = REGISTER.register("num_player_total_xp", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumPlayerTotalXPVariableData::new)), NumPlayerTotalXPVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumPlayerXPLevelVariableData>> NUM_PLAYER_XP_LEVEL = REGISTER.register("num_player_xp_level", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumPlayerXPLevelVariableData::new)), NumPlayerXPLevelVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumPlayerXPNeededForNextLevelVariableData>> NUM_PLAYER_XP_NEEDED_FOR_NEXT_LEVEL = REGISTER.register("num_player_xp_needed_for_next_level", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumPlayerXPNeededForNextLevelVariableData::new)), NumPlayerXPNeededForNextLevelVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumPlayerXPProgressPercentVariableData>> NUM_PLAYER_XP_PROGRESS_PERCENT = REGISTER.register("num_player_xp_progress_percent", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumPlayerXPProgressPercentVariableData::new)), NumPlayerXPProgressPercentVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumPlayerFlySpeedVariableData>> NUM_PLAYER_FLY_SPEED = REGISTER.register("num_player_fly_speed", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumPlayerFlySpeedVariableData::new)), NumPlayerFlySpeedVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumPlayerWalkSpeedVariableData>> NUM_PLAYER_WALK_SPEED = REGISTER.register("num_player_walk_speed", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NumPlayerWalkSpeedVariableData::new)), NumPlayerWalkSpeedVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumItemStackCountVariableData>> NUM_ITEM_STACK_COUNT = REGISTER.register("num_item_stack_count", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("item_stack").forGetter(data -> data.itemStack)
    ).apply(builder, NumItemStackCountVariableData::new)), NumItemStackCountVariableData::load));
      
    public static final RegistryObject<VariableDataType<NumLevelDayTimeVariableData>> NUM_LEVEL_DAY_TIME = REGISTER.register("num_level_day_time", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("level").forGetter(data -> data.level)
    ).apply(builder, NumLevelDayTimeVariableData::new)), NumLevelDayTimeVariableData::load));
    
    public static final RegistryObject<VariableDataType<NumLevelGameTimeVariableData>> NUM_LEVEL_GAME_TIME = REGISTER.register("num_level_game_time", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("level").forGetter(data -> data.level)
    ).apply(builder, NumLevelGameTimeVariableData::new)), NumLevelGameTimeVariableData::load));
   
    
    // BOOL
    
    public static final RegistryObject<VariableDataType<BoolNewVariableData>> BOOL_NEW = REGISTER.register("bool_new", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        Codec.BOOL.optionalFieldOf("value", true).forGetter(data -> data.value)
    ).apply(builder, BoolNewVariableData::new)), BoolNewVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolHasStoredDataVariableData>> BOOL_HAS_STORED_DATA = REGISTER.register("bool_has_stored_data", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("target").forGetter(data -> data.target),
        VariableData.CODEC.fieldOf("storage_key").forGetter(data -> data.storageKey)
    ).apply(builder, BoolHasStoredDataVariableData::new)), BoolHasStoredDataVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolNotNullVariableData>> BOOL_NOT_NULL = REGISTER.register("bool_not_null", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("checking").forGetter(data -> data.checking)
    ).apply(builder, BoolNotNullVariableData::new)), BoolNotNullVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolButtonPressedVariableData>> BOOL_BUTTON_PRESSED = REGISTER.register("bool_button_pressed", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("button").forGetter(data -> data.button)
    ).apply(builder, BoolButtonPressedVariableData::new)), BoolButtonPressedVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolGUIScreenOpenVariableData>> BOOL_GUI_SCREEN_OPEN = REGISTER.register("bool_gui_screen_open", VariableDataType.create(() -> Codec.unit(BoolGUIScreenOpenVariableData::new), BoolGUIScreenOpenVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolAndVariableData>> BOOL_AND = REGISTER.register("bool_and", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, BoolAndVariableData::new)), BoolAndVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolOrVariableData>> BOOL_OR = REGISTER.register("bool_or", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, BoolOrVariableData::new)), BoolOrVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolNotVariableData>> BOOL_NOT = REGISTER.register("bool_not", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("bool").forGetter(data -> data.bool)
    ).apply(builder, BoolNotVariableData::new)), BoolNotVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEqualVariableData>> BOOL_EQUAL = REGISTER.register("bool_equal", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, BoolEqualVariableData::new)), BoolEqualVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolMoreThanVariableData>> BOOL_MORE_THAN = REGISTER.register("bool_more_than", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, BoolMoreThanVariableData::new)), BoolMoreThanVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolMoreOrEqualVariableData>> BOOL_MORE_OR_EQUAL = REGISTER.register("bool_more_or_equal", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, BoolMoreOrEqualVariableData::new)), BoolMoreOrEqualVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolLessThanVariableData>> BOOL_LESS_THAN = REGISTER.register("bool_less_than", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, BoolLessThanVariableData::new)), BoolLessThanVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolLessOrEqualVariableData>> BOOL_LESS_OR_EQUAL = REGISTER.register("bool_less_or_equal", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, BoolLessOrEqualVariableData::new)), BoolLessOrEqualVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolListContainsVariableData>> BOOL_LIST_CONTAINS = REGISTER.register("bool_list_contains", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("list").forGetter(data -> data.list),
        VariableData.CODEC.fieldOf("data").forGetter(data -> data.data)
    ).apply(builder, BoolListContainsVariableData::new)), BoolListContainsVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolListContainsAnyVariableData>> BOOL_LIST_CONTAINS_ANY = REGISTER.register("bool_list_contains_any", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, BoolListContainsAnyVariableData::new)), BoolListContainsAnyVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolListContainsNoneVariableData>> BOOL_LIST_CONTAINS_NONE = REGISTER.register("bool_list_contains_none", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, BoolListContainsNoneVariableData::new)), BoolListContainsNoneVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolStringContainsVariableData>> BOOL_STRING_CONTAINS = REGISTER.register("bool_string_contains", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, BoolStringContainsVariableData::new)), BoolStringContainsVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolLevelIsClientSideVariableData>> BOOL_LEVEL_IS_CLIENT_SIDE = REGISTER.register("bool_level_is_client_side", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("level").forGetter(data -> data.level)
    ).apply(builder, BoolLevelIsClientSideVariableData::new)), BoolLevelIsClientSideVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolInstanceofVariableData>> BOOL_INSTANCEOF = REGISTER.register("bool_instanceof", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
    	VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, BoolInstanceofVariableData::new)), BoolInstanceofVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolFromNBTVariableData>> BOOL_FROM_NBT = REGISTER.register("bool_from_nbt", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("nbt").forGetter(data -> data.nbt),
        VariableData.CODEC.fieldOf("name").forGetter(data -> data.name)
    ).apply(builder, BoolFromNBTVariableData::new)), BoolFromNBTVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolFromStringVariableData>> BOOL_FROM_STRING = REGISTER.register("bool_from_string", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("string").forGetter(data -> data.string)
    ).apply(builder, BoolFromStringVariableData::new)), BoolFromStringVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolRandomVariableData>> BOOL_RANDOM = REGISTER.register("bool_random", VariableDataType.create(() -> Codec.unit(BoolRandomVariableData::new), BoolRandomVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolPercentChanceVariableData>> BOOL_PERCENT_CHANCE = REGISTER.register("bool_percent_chance", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("chance").forGetter(data -> data.chance)
    ).apply(builder, BoolPercentChanceVariableData::new)), BoolPercentChanceVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntityBlocksBuildingVariableData>> BOOL_ENTITY_BLOCKS_BUILDING = REGISTER.register("bool_entity_blocks_building", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityBlocksBuildingVariableData::new)), BoolEntityBlocksBuildingVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntityHasHorizontalCollisionVariableData>> BOOL_ENTITY_HAS_HORIZONTAL_COLLISION = REGISTER.register("bool_entity_has_horizontal_collision", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityHasHorizontalCollisionVariableData::new)), BoolEntityHasHorizontalCollisionVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntityHasMinorHorizontalCollisionVariableData>> BOOL_ENTITY_HAS_MINOR_HORIZONTAL_COLLISION = REGISTER.register("bool_entity_has_minor_horizontal_collision", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityHasMinorHorizontalCollisionVariableData::new)), BoolEntityHasMinorHorizontalCollisionVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntityHasNoPhysicsVariableData>> BOOL_ENTITY_HAS_NO_PHYSICS = REGISTER.register("bool_entity_has_no_physics", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityHasNoPhysicsVariableData::new)), BoolEntityHasNoPhysicsVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntityHasVerticalCollisionVariableData>> BOOL_ENTITY_HAS_VERTICAL_COLLISION = REGISTER.register("bool_entity_has_vertical_collision", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityHasVerticalCollisionVariableData::new)), BoolEntityHasVerticalCollisionVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntityHasVerticalCollisionBelowVariableData>> BOOL_ENTITY_HAS_VERTICAL_COLLISION_BELOW = REGISTER.register("bool_entity_has_vertical_collision_below", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityHasVerticalCollisionBelowVariableData::new)), BoolEntityHasVerticalCollisionBelowVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntityInRainVariableData>> BOOL_ENTITY_IN_RAIN = REGISTER.register("bool_entity_in_rain", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityInRainVariableData::new)), BoolEntityInRainVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntityInWaterOrRainVariableData>> BOOL_ENTITY_IN_WATER_OR_RAIN = REGISTER.register("bool_entity_in_water_or_rain", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityInWaterOrRainVariableData::new)), BoolEntityInWaterOrRainVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntityInWaterVariableData>> BOOL_ENTITY_IN_WATER = REGISTER.register("bool_entity_in_water", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityInWaterVariableData::new)), BoolEntityInWaterVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntityNoCullingVariableData>> BOOL_ENTITY_NO_CULLING = REGISTER.register("bool_entity_no_culling", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityNoCullingVariableData::new)), BoolEntityNoCullingVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntityOnGroundVariableData>> BOOL_ENTITY_ON_GROUND = REGISTER.register("bool_entity_on_ground", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityOnGroundVariableData::new)), BoolEntityOnGroundVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntityUnderWaterVariableData>> BOOL_ENTITY_UNDER_WATER = REGISTER.register("bool_entity_under_water", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityUnderWaterVariableData::new)), BoolEntityUnderWaterVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntityInPowderSnowVariableData>> BOOL_ENTITY_IN_POWDER_SNOW = REGISTER.register("bool_entity_in_powder_snow", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityInPowderSnowVariableData::new)), BoolEntityInPowderSnowVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntityCanSpawnSprintParticlesVariableData>> BOOL_ENTITY_CAN_SPAWN_SPRINT_PARTICLES = REGISTER.register("bool_entity_can_spawn_sprint_particles", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityCanSpawnSprintParticlesVariableData::new)), BoolEntityCanSpawnSprintParticlesVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntityFireImmuneVariableData>> BOOL_ENTITY_FIRE_IMMUNE = REGISTER.register("bool_entity_fire_immune", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityFireImmuneVariableData::new)), BoolEntityFireImmuneVariableData::load));
        
    public static final RegistryObject<VariableDataType<BoolEntityInLavaVariableData>> BOOL_ENTITY_IN_LAVA = REGISTER.register("bool_entity_in_lava", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityInLavaVariableData::new)), BoolEntityInLavaVariableData::load));
        
    public static final RegistryObject<VariableDataType<BoolEntityNoGravityVariableData>> BOOL_ENTITY_NO_GRAVITY = REGISTER.register("bool_entity_no_gravity", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityNoGravityVariableData::new)), BoolEntityNoGravityVariableData::load));
        
    public static final RegistryObject<VariableDataType<BoolEntityNoVibrationsVariableData>> BOOL_ENTITY_NO_VIBRATIONS = REGISTER.register("bool_entity_no_vibrations", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityNoVibrationsVariableData::new)), BoolEntityNoVibrationsVariableData::load));
        
    public static final RegistryObject<VariableDataType<BoolEntitySilentVariableData>> BOOL_ENTITY_SILENT = REGISTER.register("bool_entity_silent", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntitySilentVariableData::new)), BoolEntitySilentVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolTagContainsVariableData>> BOOL_TAG_CONTAINS = REGISTER.register("bool_tag_contains", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("level").forGetter(data -> data.level),
        VariableData.CODEC.fieldOf("registry").forGetter(data -> data.registry),
        VariableData.CODEC.fieldOf("tag").forGetter(data -> data.tag),
        VariableData.CODEC.fieldOf("data").forGetter(data -> data.data)
    ).apply(builder, BoolTagContainsVariableData::new)), BoolTagContainsVariableData::load));
        
    public static final RegistryObject<VariableDataType<BoolEntityProjectileHittableVariableData>> BOOL_ENTITY_PROJECTILE_HITTABLE = REGISTER.register("bool_entity_projectile_hittable", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityProjectileHittableVariableData::new)), BoolEntityProjectileHittableVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntityPickableVariableData>> BOOL_ENTITY_PICKABLE = REGISTER.register("bool_entity_pickable", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityPickableVariableData::new)), BoolEntityPickableVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntityPushableVariableData>> BOOL_ENTITY_PUSHABLE = REGISTER.register("bool_entity_pushable", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityPushableVariableData::new)), BoolEntityPushableVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolNBTContainsVariableData>> BOOL_NBT_CONTAINS = REGISTER.register("bool_nbt_contains", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("nbt").forGetter(data -> data.nbt),
        VariableData.CODEC.fieldOf("name").forGetter(data -> data.name)
    ).apply(builder, BoolNBTContainsVariableData::new)), BoolNBTContainsVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntityAliveVariableData>> BOOL_ENTITY_ALIVE = REGISTER.register("bool_entity_alive", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityAliveVariableData::new)), BoolEntityAliveVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntityInWallVariableData>> BOOL_ENTITY_IN_WALL = REGISTER.register("bool_entity_in_wall", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityInWallVariableData::new)), BoolEntityInWallVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntitySolidVariableData>> BOOL_ENTITY_SOLID = REGISTER.register("bool_entity_solid", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntitySolidVariableData::new)), BoolEntitySolidVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntityFrozenVariableData>> BOOL_ENTITY_FROZEN = REGISTER.register("bool_entity_frozen", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityFrozenVariableData::new)), BoolEntityFrozenVariableData::load));
        
    public static final RegistryObject<VariableDataType<BoolEntityGlowingVariableData>> BOOL_ENTITY_GLOWING = REGISTER.register("bool_entity_glowing", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityGlowingVariableData::new)), BoolEntityGlowingVariableData::load));
        
    public static final RegistryObject<VariableDataType<BoolEntityInvisibleVariableData>> BOOL_ENTITY_INVISIBLE = REGISTER.register("bool_entity_invisible", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityInvisibleVariableData::new)), BoolEntityInvisibleVariableData::load));
        
    public static final RegistryObject<VariableDataType<BoolEntityInvulnerableVariableData>> BOOL_ENTITY_INVULNERABLE = REGISTER.register("bool_entity_invulnerable", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityInvulnerableVariableData::new)), BoolEntityInvulnerableVariableData::load));
        
    public static final RegistryObject<VariableDataType<BoolEntityIsPassengerVariableData>> BOOL_ENTITY_IS_PASSENGER = REGISTER.register("bool_entity_is_passenger", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityIsPassengerVariableData::new)), BoolEntityIsPassengerVariableData::load));
        
    public static final RegistryObject<VariableDataType<BoolEntityIsVehicleVariableData>> BOOL_ENTITY_IS_VEHICLE = REGISTER.register("bool_entity_is_vehicle", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityIsVehicleVariableData::new)), BoolEntityIsVehicleVariableData::load));
        
    public static final RegistryObject<VariableDataType<BoolEntityOnFireVariableData>> BOOL_ENTITY_ON_FIRE = REGISTER.register("bool_entity_on_fire", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityOnFireVariableData::new)), BoolEntityOnFireVariableData::load));
        
    public static final RegistryObject<VariableDataType<BoolEntitySprintingVariableData>> BOOL_ENTITY_SPRINTING = REGISTER.register("bool_entity_sprinting", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntitySprintingVariableData::new)), BoolEntitySprintingVariableData::load));
        
    public static final RegistryObject<VariableDataType<BoolEntitySwimmingVariableData>> BOOL_ENTITY_SWIMMING = REGISTER.register("bool_entity_swimming", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntitySwimmingVariableData::new)), BoolEntitySwimmingVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntityDisplayingFireVariableData>> BOOL_ENTITY_DISPLAYING_FIRE = REGISTER.register("bool_entity_displaying_fire", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityDisplayingFireVariableData::new)), BoolEntityDisplayingFireVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolBBContainsVariableData>> BOOL_BB_CONTAINS = REGISTER.register("bool_bb_contains", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("bb").forGetter(data -> data.bb),
        VariableData.CODEC.fieldOf("pos").forGetter(data -> data.pos)
    ).apply(builder, BoolBBContainsVariableData::new)), BoolBBContainsVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolBBIntersectVariableData>> BOOL_BB_INTERSECT = REGISTER.register("bool_bb_intersect", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, BoolBBIntersectVariableData::new)), BoolBBIntersectVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntityNameVisibleVariableData>> BOOL_ENTITY_NAME_VISIBLE = REGISTER.register("bool_entity_name_visible", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityNameVisibleVariableData::new)), BoolEntityNameVisibleVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntityAIEnabledVariableData>> BOOL_ENTITY_AI_ENABLED = REGISTER.register("bool_entity_ai_enabled", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityAIEnabledVariableData::new)), BoolEntityAIEnabledVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntityCanFreezeVariableData>> BOOL_ENTITY_CAN_FREEZE = REGISTER.register("bool_entity_can_freeze", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityCanFreezeVariableData::new)), BoolEntityCanFreezeVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntityHasControllingPassengerVariableData>> BOOL_ENTITY_HAS_CONTROLLING_PASSENGER = REGISTER.register("bool_entity_has_controlling_passenger", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityHasControllingPassengerVariableData::new)), BoolEntityHasControllingPassengerVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntityIgnoresExplosionsVariableData>> BOOL_ENTITY_IGNORES_EXPLOSIONS = REGISTER.register("bool_entity_ignores_explosions", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntityIgnoresExplosionsVariableData::new)), BoolEntityIgnoresExplosionsVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolHurtEntityVariableData>> BOOL_HURT_ENTITY = REGISTER.register("bool_hurt_entity", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity),
        VariableData.CODEC.fieldOf("damage_type").forGetter(data -> data.damageType),
        VariableData.CODEC.optionalFieldOf("direct_entity", new NullVariableData()).forGetter(data -> data.directEntity),
        VariableData.CODEC.optionalFieldOf("causing_entity", new NullVariableData()).forGetter(data -> data.causingEntity),
        VariableData.CODEC.fieldOf("damage").forGetter(data -> data.damage)
    ).apply(builder, BoolHurtEntityVariableData::new)), BoolHurtEntityVariableData::load));
        
    public static final RegistryObject<VariableDataType<BoolStartRidingEntityVariableData>> BOOL_START_RIDING_ENTITY = REGISTER.register("bool_start_riding_entity", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("vehicle").forGetter(data -> data.vehicle),
        VariableData.CODEC.fieldOf("passenger").forGetter(data -> data.passenger)
    ).apply(builder, BoolStartRidingEntityVariableData::new)), BoolStartRidingEntityVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolAddEffectToLivingVariableData>> BOOL_ADD_EFFECT_TO_LIVING = REGISTER.register("bool_add_effect_to_living", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity),
        VariableData.CODEC.fieldOf("effect").forGetter(data -> data.effect),
        VariableData.CODEC.optionalFieldOf("amplifier", new NumNewVariableData(0)).forGetter(data -> data.amplifier),
        VariableData.CODEC.optionalFieldOf("duration", new NumNewVariableData(-1)).forGetter(data -> data.duration),
        VariableData.CODEC.optionalFieldOf("ambient", new BoolNewVariableData(false)).forGetter(data -> data.ambient),
        VariableData.CODEC.optionalFieldOf("show_particles", new BoolNewVariableData(true)).forGetter(data -> data.showParticles),
        VariableData.CODEC.optionalFieldOf("show_icon", new BoolNewVariableData(true)).forGetter(data -> data.showIcon),
        VariableData.CODEC.optionalFieldOf("causing_entity", new NullVariableData()).forGetter(data -> data.causingEntity)
    ).apply(builder, BoolAddEffectToLivingVariableData::new)), BoolAddEffectToLivingVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolLivingAffectedByFluidsVariableData>> BOOL_LIVING_AFFECTED_BY_FLUIDS = REGISTER.register("bool_living_affected_by_fluids", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolLivingAffectedByFluidsVariableData::new)), BoolLivingAffectedByFluidsVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolLivingCanBeSeenAsEnemyVariableData>> BOOL_LIVING_CAN_BE_SEEN_AS_ENEMY = REGISTER.register("bool_living_can_be_seen_as_enemy", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolLivingCanBeSeenAsEnemyVariableData::new)), BoolLivingCanBeSeenAsEnemyVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolLivingCanBeSeenByAnyoneVariableData>> BOOL_LIVING_CAN_BE_SEEN_BY_ANYONE = REGISTER.register("bool_living_can_be_seen_by_anyone", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolLivingCanBeSeenByAnyoneVariableData::new)), BoolLivingCanBeSeenByAnyoneVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolLivingCanSpawnSoulSpeedParticlesVariableData>> BOOL_LIVING_CAN_SPAWN_SOUL_SPEED_PARTICLES = REGISTER.register("bool_living_can_spawn_soul_speed_particles", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolLivingCanSpawnSoulSpeedParticlesVariableData::new)), BoolLivingCanSpawnSoulSpeedParticlesVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolLivingInvertedHealAndHarmVariableData>> BOOL_LIVING_INVERTED_HEAL_AND_HARM = REGISTER.register("bool_living_inverted_heal_and_harm", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolLivingInvertedHealAndHarmVariableData::new)), BoolLivingInvertedHealAndHarmVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolLivingIsBabyVariableData>> BOOL_LIVING_IS_BABY = REGISTER.register("bool_living_is_baby", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolLivingIsBabyVariableData::new)), BoolLivingIsBabyVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolLivingCanHaveEffectVariableData>> BOOL_LIVING_CAN_HAVE_EFFECT = REGISTER.register("bool_living_can_have_effect", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity),
        VariableData.CODEC.fieldOf("effect").forGetter(data -> data.effect)
    ).apply(builder, BoolLivingCanHaveEffectVariableData::new)), BoolLivingCanHaveEffectVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolLivingHasAttributeModifierVariableData>> BOOL_LIVING_HAS_ATTRIBUTE_MODIFIER = REGISTER.register("bool_living_has_attribute_modifier", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity),
        VariableData.CODEC.fieldOf("attribute").forGetter(data -> data.attribute),
        VariableData.CODEC.fieldOf("modifier_uuid").forGetter(data -> data.modifierUUID)
    ).apply(builder, BoolLivingHasAttributeModifierVariableData::new)), BoolLivingHasAttributeModifierVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolLivingHasAttributeVariableData>> BOOL_LIVING_HAS_ATTRIBUTE = REGISTER.register("bool_living_has_attribute", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity),
        VariableData.CODEC.fieldOf("attribute").forGetter(data -> data.attribute)
    ).apply(builder, BoolLivingHasAttributeVariableData::new)), BoolLivingHasAttributeVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolLivingHasEffectVariableData>> BOOL_LIVING_HAS_EFFECT = REGISTER.register("bool_living_has_effect", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity),
        VariableData.CODEC.fieldOf("effect").forGetter(data -> data.effect)
    ).apply(builder, BoolLivingHasEffectVariableData::new)), BoolLivingHasEffectVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolRemoveEffectFromLivingVariableData>> BOOL_REMOVE_EFFECT_FROM_LIVING = REGISTER.register("bool_remove_effect_from_living", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity),
        VariableData.CODEC.fieldOf("effect").forGetter(data -> data.effect)
    ).apply(builder, BoolRemoveEffectFromLivingVariableData::new)), BoolRemoveEffectFromLivingVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolLivingDeadOrDyingVariableData>> BOOL_LIVING_DEAD_OR_DYING = REGISTER.register("bool_living_dead_or_dying", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolLivingDeadOrDyingVariableData::new)), BoolLivingDeadOrDyingVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolLivingElytraFlyingVariableData>> BOOL_LIVING_ELYTRA_FLYING = REGISTER.register("bool_living_elytra_flying", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolLivingElytraFlyingVariableData::new)), BoolLivingElytraFlyingVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolLivingHurtByWaterVariableData>> BOOL_LIVING_HURT_BY_WATER = REGISTER.register("bool_living_hurt_by_water", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolLivingHurtByWaterVariableData::new)), BoolLivingHurtByWaterVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolLivingImmobilisedVariableData>> BOOL_LIVING_IMMOBILISED = REGISTER.register("bool_living_immobilised", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolLivingImmobilisedVariableData::new)), BoolLivingImmobilisedVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolLivingIsBlockingVariableData>> BOOL_LIVING_IS_BLOCKING = REGISTER.register("bool_living_is_blocking", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolLivingIsBlockingVariableData::new)), BoolLivingIsBlockingVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolLivingUsingItemVariableData>> BOOL_LIVING_USING_ITEM = REGISTER.register("bool_living_using_item", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolLivingUsingItemVariableData::new)), BoolLivingUsingItemVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolMobAggressiveVariableData>> BOOL_MOB_AGGRESSIVE = REGISTER.register("bool_mob_aggressive", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolMobAggressiveVariableData::new)), BoolMobAggressiveVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolMobCanPickUpLootVariableData>> BOOL_MOB_CAN_PICK_UP_LOOT = REGISTER.register("bool_mob_can_pick_up_loot", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolMobCanPickUpLootVariableData::new)), BoolMobCanPickUpLootVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolMobLeashedVariableData>> BOOL_MOB_LEASHED = REGISTER.register("bool_mob_leashed", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolMobLeashedVariableData::new)), BoolMobLeashedVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolMobLeftHandedVariableData>> BOOL_MOB_LEFT_HANDED = REGISTER.register("bool_mob_left_handed", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolMobLeftHandedVariableData::new)), BoolMobLeftHandedVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolMobPersistentVariableData>> BOOL_MOB_PERSISTENT = REGISTER.register("bool_mob_persistent", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolMobPersistentVariableData::new)), BoolMobPersistentVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolItemOnCooldownVariableData>> BOOL_ITEM_ON_COOLDOWN = REGISTER.register("bool_item_on_cooldown", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity),
        VariableData.CODEC.fieldOf("item").forGetter(data -> data.item)
    ).apply(builder, BoolItemOnCooldownVariableData::new)), BoolItemOnCooldownVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolPlayerFlyingVariableData>> BOOL_PLAYER_FLYING = REGISTER.register("bool_player_flying", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolPlayerFlyingVariableData::new)), BoolPlayerFlyingVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolPlayerInstabuildVariableData>> BOOL_PLAYER_INSTABUILD = REGISTER.register("bool_player_instabuild", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolPlayerInstabuildVariableData::new)), BoolPlayerInstabuildVariableData::load));
        
    public static final RegistryObject<VariableDataType<BoolPlayerMayFlyVariableData>> BOOL_PLAYER_MAY_FLY = REGISTER.register("bool_player_may_fly", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolPlayerMayFlyVariableData::new)), BoolPlayerMayFlyVariableData::load));
        
    public static final RegistryObject<VariableDataType<BoolPlayerMayBuildVariableData>> BOOL_PLAYER_MAY_BUILD = REGISTER.register("bool_player_may_build", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolPlayerMayBuildVariableData::new)), BoolPlayerMayBuildVariableData::load));
      
    public static final RegistryObject<VariableDataType<BoolPlayerCreativeVariableData>> BOOL_PLAYER_CREATIVE = REGISTER.register("bool_player_creative", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolPlayerCreativeVariableData::new)), BoolPlayerCreativeVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolEntitySpectatorVariableData>> BOOL_ENTITY_SPECTATOR = REGISTER.register("bool_entity_spectator", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BoolEntitySpectatorVariableData::new)), BoolEntitySpectatorVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolLevelIsDayVariableData>> BOOL_LEVEL_IS_DAY = REGISTER.register("bool_level_is_day", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("level").forGetter(data -> data.level)
    ).apply(builder, BoolLevelIsDayVariableData::new)), BoolLevelIsDayVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolLevelIsNightVariableData>> BOOL_LEVEL_IS_NIGHT = REGISTER.register("bool_level_is_night", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("level").forGetter(data -> data.level)
    ).apply(builder, BoolLevelIsNightVariableData::new)), BoolLevelIsNightVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolLevelIsRainingVariableData>> BOOL_LEVEL_IS_RAINING = REGISTER.register("bool_level_is_raining", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("level").forGetter(data -> data.level)
    ).apply(builder, BoolLevelIsRainingVariableData::new)), BoolLevelIsRainingVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolLevelIsThunderingVariableData>> BOOL_LEVEL_IS_THUNDERING = REGISTER.register("bool_level_is_thundering", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("level").forGetter(data -> data.level)
    ).apply(builder, BoolLevelIsThunderingVariableData::new)), BoolLevelIsThunderingVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolLevelIsLoadedAtVariableData>> BOOL_LEVEL_IS_LOADED_AT = REGISTER.register("bool_level_is_loaded_at", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("level").forGetter(data -> data.level),
        VariableData.CODEC.fieldOf("pos").forGetter(data -> data.pos)
    ).apply(builder, BoolLevelIsLoadedAtVariableData::new)), BoolLevelIsLoadedAtVariableData::load));
    
    public static final RegistryObject<VariableDataType<BoolModLoadedVariableData>> BOOL_MOD_LOADED = REGISTER.register("bool_mod_loaded", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("mod_id").forGetter(data -> data.modId)
    ).apply(builder, BoolModLoadedVariableData::new)), BoolModLoadedVariableData::load));
    
    
    // STRING
    
    public static final RegistryObject<VariableDataType<StringNewVariableData>> STRING_NEW = REGISTER.register("string_new", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
    	Codec.STRING.fieldOf("value").forGetter(data -> data.value)
    ).apply(builder, StringNewVariableData::new)), StringNewVariableData::load));
        
    public static final RegistryObject<VariableDataType<StringEntityTypeVariableData>> STRING_ENTITY_TYPE = REGISTER.register("string_entity_type", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, StringEntityTypeVariableData::new)), StringEntityTypeVariableData::load));
    
    public static final RegistryObject<VariableDataType<StringToStringVariableData>> STRING_TO_STRING = REGISTER.register("string_to_string", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("data").forGetter(data -> data.data)
    ).apply(builder, StringToStringVariableData::new)), StringToStringVariableData::load));
    
    public static final RegistryObject<VariableDataType<StringLowerCaseVariableData>> STRING_LOWER_CASE = REGISTER.register("string_lower_case", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("string").forGetter(data -> data.string)
    ).apply(builder, StringLowerCaseVariableData::new)), StringLowerCaseVariableData::load));
    
    public static final RegistryObject<VariableDataType<StringUpperCaseVariableData>> STRING_UPPER_CASE = REGISTER.register("string_upper_case", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("string").forGetter(data -> data.string)
    ).apply(builder, StringUpperCaseVariableData::new)), StringUpperCaseVariableData::load));
    
    public static final RegistryObject<VariableDataType<StringSubstringVariableData>> STRING_SUBSTRING = REGISTER.register("string_substring", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
    	VariableData.CODEC.fieldOf("string").forGetter(data -> data.string),
    	VariableData.CODEC.optionalFieldOf("index_a", new NumNewVariableData(0)).forGetter(data -> data.indexA),
        VariableData.CODEC.optionalFieldOf("index_b", new NumNewVariableData(Integer.MAX_VALUE)).forGetter(data -> data.indexB)
    ).apply(builder, StringSubstringVariableData::new)), StringSubstringVariableData::load));
    
    public static final RegistryObject<VariableDataType<StringReplaceVariableData>> STRING_REPLACE = REGISTER.register("string_replace", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
      	VariableData.CODEC.fieldOf("string").forGetter(data -> data.string),
    	VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, StringReplaceVariableData::new)), StringReplaceVariableData::load));
    
    public static final RegistryObject<VariableDataType<StringClassNameVariableData>> STRING_CLASS_NAME = REGISTER.register("string_class_name", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("class").forGetter(data -> data.clazz)
    ).apply(builder, StringClassNameVariableData::new)), StringClassNameVariableData::load));
    
    public static final RegistryObject<VariableDataType<StringClassNameSimpleVariableData>> STRING_CLASS_NAME_SIMPLE = REGISTER.register("string_class_name_simple", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("class").forGetter(data -> data.clazz)
    ).apply(builder, StringClassNameSimpleVariableData::new)), StringClassNameSimpleVariableData::load));
    
    public static final RegistryObject<VariableDataType<StringFromNBTVariableData>> STRING_FROM_NBT = REGISTER.register("string_from_nbt", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("nbt").forGetter(data -> data.nbt),
        VariableData.CODEC.fieldOf("name").forGetter(data -> data.name)
    ).apply(builder, StringFromNBTVariableData::new)), StringFromNBTVariableData::load));     
    
    public static final RegistryObject<VariableDataType<StringEntityPoseVariableData>> STRING_ENTITY_POSE = REGISTER.register("string_entity_pose", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, StringEntityPoseVariableData::new)), StringEntityPoseVariableData::load));
    
    public static final RegistryObject<VariableDataType<StringAddVariableData>> STRING_ADD = REGISTER.register("string_add", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
      	VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, StringAddVariableData::new)), StringAddVariableData::load));
    
    public static final RegistryObject<VariableDataType<StringEntityUUIDVariableData>> STRING_ENTITY_UUID = REGISTER.register("string_entity_uuid", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, StringEntityUUIDVariableData::new)), StringEntityUUIDVariableData::load));
    
    public static final RegistryObject<VariableDataType<StringFromComponentEncodedVariableData>> STRING_FROM_COMPONENT_ENCODED = REGISTER.register("string_from_component_encoded", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("component").forGetter(data -> data.component)
    ).apply(builder, StringFromComponentEncodedVariableData::new)), StringFromComponentEncodedVariableData::load));
    
    public static final RegistryObject<VariableDataType<StringFromComponentVariableData>> STRING_FROM_COMPONENT = REGISTER.register("string_from_component", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("component").forGetter(data -> data.component)
    ).apply(builder, StringFromComponentVariableData::new)), StringFromComponentVariableData::load));
        
    public static final RegistryObject<VariableDataType<StringEntityPistonReactionVariableData>> STRING_ENTITY_PISTON_REACTION = REGISTER.register("string_entity_piston_reaction", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, StringEntityPistonReactionVariableData::new)), StringEntityPistonReactionVariableData::load));
    
    public static final RegistryObject<VariableDataType<StringEntitySoundSourceVariableData>> STRING_ENTITY_SOUND_SOURCE = REGISTER.register("string_entity_sound_source", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, StringEntitySoundSourceVariableData::new)), StringEntitySoundSourceVariableData::load));
    
    public static final RegistryObject<VariableDataType<StringLivingLastDamageTypeVariableData>> STRING_LIVING_LAST_DAMAGE_TYPE = REGISTER.register("string_living_last_damage_type", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, StringLivingLastDamageTypeVariableData::new)), StringLivingLastDamageTypeVariableData::load));
    
    public static final RegistryObject<VariableDataType<StringItemTypeVariableData>> STRING_ITEM_TYPE = REGISTER.register("string_item_type", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("item_stack").forGetter(data -> data.itemStack)
    ).apply(builder, StringItemTypeVariableData::new)), StringItemTypeVariableData::load));
    
    public static final RegistryObject<VariableDataType<StringLivingHandUsingItemVariableData>> STRING_LIVING_HAND_USING_ITEM = REGISTER.register("string_living_hand_using_item", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, StringLivingHandUsingItemVariableData::new)), StringLivingHandUsingItemVariableData::load));
   
    public static final RegistryObject<VariableDataType<StringMobSpawnTypeVariableData>> STRING_MOB_SPAWN_TYPE = REGISTER.register("string_mob_spawn_type", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, StringMobSpawnTypeVariableData::new)), StringMobSpawnTypeVariableData::load));
    
    public static final RegistryObject<VariableDataType<StringLevelDifficultyVariableData>> STRING_LEVEL_DIFFICULTY = REGISTER.register("string_level_difficulty", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("level").forGetter(data -> data.level)
    ).apply(builder, StringLevelDifficultyVariableData::new)), StringLevelDifficultyVariableData::load));
    
    public static final RegistryObject<VariableDataType<StringLevelDimensionVariableData>> STRING_LEVEL_DIMENSION = REGISTER.register("string_level_dimension", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("level").forGetter(data -> data.level)
    ).apply(builder, StringLevelDimensionVariableData::new)), StringLevelDimensionVariableData::load));
    
    
    // COMPONENT
    
    public static final RegistryObject<VariableDataType<ComponentNewVariableData>> COMPONENT_NEW = REGISTER.register("component_new", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
    	Codec.STRING.optionalFieldOf("value").xmap(s -> s.isEmpty() ? Component.empty() : (Component) Component.Serializer.fromJson(s.get()), c -> Optional.of(Component.Serializer.toJson(c))).forGetter(data -> data.value)
    ).apply(builder, ComponentNewVariableData::new)), ComponentNewVariableData::load));
    
    public static final RegistryObject<VariableDataType<ComponentAddVariableData>> COMPONENT_ADD = REGISTER.register("component_add", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, ComponentAddVariableData::new)), ComponentAddVariableData::load));   
    
    public static final RegistryObject<VariableDataType<ComponentEntityCustomNameVariableData>> COMPONENT_ENTITY_CUSTOM_NAME = REGISTER.register("component_entity_custom_name", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, ComponentEntityCustomNameVariableData::new)), ComponentEntityCustomNameVariableData::load));
    
    public static final RegistryObject<VariableDataType<ComponentEntityNameVariableData>> COMPONENT_ENTITY_NAME = REGISTER.register("component_entity_name", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, ComponentEntityNameVariableData::new)), ComponentEntityNameVariableData::load));
       
    public static final RegistryObject<VariableDataType<ComponentFromStringDecodedVariableData>> COMPONENT_FROM_STRING_DECODED = REGISTER.register("component_from_string_decoded", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("string").forGetter(data -> data.string)
    ).apply(builder, ComponentFromStringDecodedVariableData::new)), ComponentFromStringDecodedVariableData::load));
       
    public static final RegistryObject<VariableDataType<ComponentFromStringVariableData>> COMPONENT_FROM_STRING = REGISTER.register("component_from_string", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("string").forGetter(data -> data.string)
    ).apply(builder, ComponentFromStringVariableData::new)), ComponentFromStringVariableData::load));
    
    public static final RegistryObject<VariableDataType<ComponentTranslatableVariableData>> COMPONENT_TRANSLATABLE = REGISTER.register("component_translatable", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("translation_key").forGetter(data -> data.translationKey),
        VariableData.CODEC.optionalFieldOf("referenced_data", new ListNewVariableData(Lists.newArrayList())).forGetter(data -> data.referencedData)
    ).apply(builder, ComponentTranslatableVariableData::new)), ComponentTranslatableVariableData::load));
     
    public static final RegistryObject<VariableDataType<ComponentWithStyleVariableData>> COMPONENT_WITH_STYLE = REGISTER.register("component_with_style", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("component").forGetter(data -> data.component),
        VariableData.CODEC.fieldOf("style").forGetter(data -> data.style)
    ).apply(builder, ComponentWithStyleVariableData::new)), ComponentWithStyleVariableData::load));
    
    
    // NBT
    
    public static final RegistryObject<VariableDataType<NBTNewVariableData>> NBT_NEW = REGISTER.register("nbt_new", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        CompoundTag.CODEC.optionalFieldOf("value", new CompoundTag()).forGetter(data -> data.value)
    ).apply(builder, NBTNewVariableData::new)), NBTNewVariableData::load));
    
    public static final RegistryObject<VariableDataType<NBTFromNBTVariableData>> NBT_FROM_NBT = REGISTER.register("nbt_from_nbt", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("nbt").forGetter(data -> data.nbt),
        VariableData.CODEC.fieldOf("name").forGetter(data -> data.name)
    ).apply(builder, NBTFromNBTVariableData::new)), NBTFromNBTVariableData::load));          
        
    public static final RegistryObject<VariableDataType<NBTFromEntitySaveVariableData>> NBT_FROM_ENTITY_SAVE = REGISTER.register("nbt_from_entity_save", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
    	VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, NBTFromEntitySaveVariableData::new)), NBTFromEntitySaveVariableData::load));
    
    public static final RegistryObject<VariableDataType<NBTAddBoolVariableData>> NBT_ADD_BOOL = REGISTER.register("nbt_add_bool", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
    	VariableData.CODEC.fieldOf("nbt").forGetter(data -> data.nbt),
    	VariableData.CODEC.fieldOf("bool").forGetter(data -> data.bool),
    	VariableData.CODEC.fieldOf("name").forGetter(data -> data.name)
    ).apply(builder, NBTAddBoolVariableData::new)), NBTAddBoolVariableData::load));
    
    public static final RegistryObject<VariableDataType<NBTAddNBTVariableData>> NBT_ADD_NBT = REGISTER.register("nbt_add_nbt", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b),
        VariableData.CODEC.fieldOf("name").forGetter(data -> data.name)
    ).apply(builder, NBTAddNBTVariableData::new)), NBTAddNBTVariableData::load));
    
    public static final RegistryObject<VariableDataType<NBTAddNumVariableData>> NBT_ADD_NUM = REGISTER.register("nbt_add_num", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("nbt").forGetter(data -> data.nbt),
        VariableData.CODEC.fieldOf("num").forGetter(data -> data.num),
        VariableData.CODEC.fieldOf("name").forGetter(data -> data.name)
    ).apply(builder, NBTAddNumVariableData::new)), NBTAddNumVariableData::load));
    
    public static final RegistryObject<VariableDataType<NBTAddStringVariableData>> NBT_ADD_STRING = REGISTER.register("nbt_add_string", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("nbt").forGetter(data -> data.nbt),
        VariableData.CODEC.fieldOf("string").forGetter(data -> data.string),
        VariableData.CODEC.fieldOf("name").forGetter(data -> data.name)
    ).apply(builder, NBTAddStringVariableData::new)), NBTAddStringVariableData::load));
    
    public static final RegistryObject<VariableDataType<NBTFromDataSaveVariableData>> NBT_FROM_DATA_SAVE = REGISTER.register("nbt_from_data_save", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("data").forGetter(data -> data.data)
    ).apply(builder, NBTFromDataSaveVariableData::new)), NBTFromDataSaveVariableData::load));
    
    public static final RegistryObject<VariableDataType<NBTAddListVariableData>> NBT_ADD_LIST = REGISTER.register("nbt_add_list", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("nbt").forGetter(data -> data.nbt),
        VariableData.CODEC.fieldOf("list").forGetter(data -> data.list),
        VariableData.CODEC.fieldOf("name").forGetter(data -> data.name)
    ).apply(builder, NBTAddListVariableData::new)), NBTAddListVariableData::load));
    
    public static final RegistryObject<VariableDataType<NBTFromItemStackSaveVariableData>> NBT_FROM_ITEM_STACK_SAVE = REGISTER.register("nbt_from_item_stack_save", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("item_stack").forGetter(data -> data.itemStack)
    ).apply(builder, NBTFromItemStackSaveVariableData::new)), NBTFromItemStackSaveVariableData::load));
    
    public static final RegistryObject<VariableDataType<NBTFromItemStackVariableData>> NBT_FROM_ITEM_STACK = REGISTER.register("nbt_from_item_stack", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("item_stack").forGetter(data -> data.itemStack)
    ).apply(builder, NBTFromItemStackVariableData::new)), NBTFromItemStackVariableData::load));
    
    
    // ITEM STACK
    
    public static final RegistryObject<VariableDataType<ItemStackNewVariableData>> ITEM_STACK_NEW = REGISTER.register("item_stack_new", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        ItemStack.CODEC.fieldOf("value").forGetter(data -> data.value)
    ).apply(builder, ItemStackNewVariableData::new)), ItemStackNewVariableData::load));
    
    public static final RegistryObject<VariableDataType<ItemStackVariableVariableData>> ITEM_STACK_VARIABLE = REGISTER.register("item_stack_variable", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("item").forGetter(data -> data.item),
        VariableData.CODEC.optionalFieldOf("count", new NumNewVariableData(1)).forGetter(data -> data.count),
        VariableData.CODEC.optionalFieldOf("nbt", new NBTNewVariableData(new CompoundTag())).forGetter(data -> data.nbt)
    ).apply(builder, ItemStackVariableVariableData::new)), ItemStackVariableVariableData::load));
    
    public static final RegistryObject<VariableDataType<ItemStackFromNBTVariableData>> ITEM_STACK_FROM_NBT = REGISTER.register("item_stack_from_nbt", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("nbt").forGetter(data -> data.nbt)
    ).apply(builder, ItemStackFromNBTVariableData::new)), ItemStackFromNBTVariableData::load));
    
    public static final RegistryObject<VariableDataType<ItemStackFromLivingSlotVariableData>> ITEM_STACK_FROM_LIVING_SLOT = REGISTER.register("item_stack_from_living_slot", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity),
        VariableData.CODEC.fieldOf("slot").forGetter(data -> data.slot)
    ).apply(builder, ItemStackFromLivingSlotVariableData::new)), ItemStackFromLivingSlotVariableData::load));
    
    public static final RegistryObject<VariableDataType<ItemStackLivingUsedItemVariableData>> ITEM_STACK_LIVING_USED_ITEM = REGISTER.register("item_stack_living_used_item", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, ItemStackLivingUsedItemVariableData::new)), ItemStackLivingUsedItemVariableData::load));
        
    // VEC3
    
    public static final RegistryObject<VariableDataType<Vec3NewVariableData>> VEC3_NEW = REGISTER.register("vec3_new", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.optionalFieldOf("x", new NumNewVariableData(0)).forGetter(data -> data.x),
        VariableData.CODEC.optionalFieldOf("y", new NumNewVariableData(0)).forGetter(data -> data.y),
        VariableData.CODEC.optionalFieldOf("z", new NumNewVariableData(0)).forGetter(data -> data.z)
    ).apply(builder, Vec3NewVariableData::new)), Vec3NewVariableData::load));
    
    public static final RegistryObject<VariableDataType<Vec3EntityMotionVariableData>> VEC3_ENTITY_MOTION = REGISTER.register("vec3_entity_motion", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, Vec3EntityMotionVariableData::new)), Vec3EntityMotionVariableData::load));
           
    public static final RegistryObject<VariableDataType<Vec3OffsetVariableData>> VEC3_OFFSET = REGISTER.register("vec3_offset", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b),
        VariableData.CODEC.optionalFieldOf("pitch", new NumNewVariableData(0)).forGetter(data -> data.pitch),
        VariableData.CODEC.optionalFieldOf("yaw", new NumNewVariableData(0)).forGetter(data -> data.yaw)
    ).apply(builder, Vec3OffsetVariableData::new)), Vec3OffsetVariableData::load));
    
    public static final RegistryObject<VariableDataType<Vec3LerpVariableData>> VEC3_LERP = REGISTER.register("vec3_lerp", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b),
        VariableData.CODEC.fieldOf("lerp").forGetter(data -> data.lerp)
    ).apply(builder, Vec3LerpVariableData::new)), Vec3LerpVariableData::load));
    
    public static final RegistryObject<VariableDataType<Vec3MultiplyVariableData>> VEC3_MULTIPLY = REGISTER.register("vec3_multiply", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, Vec3MultiplyVariableData::new)), Vec3MultiplyVariableData::load));
    
    public static final RegistryObject<VariableDataType<Vec3EntityEyePositionVariableData>> VEC3_ENTITY_EYE_POSITION = REGISTER.register("vec3_entity_eye_position", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, Vec3EntityEyePositionVariableData::new)), Vec3EntityEyePositionVariableData::load));
    
    public static final RegistryObject<VariableDataType<Vec3EntityPositionLastFrameVariableData>> VEC3_ENTITY_POSITION_LAST_FRAME = REGISTER.register("vec3_entity_position_last_frame", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, Vec3EntityPositionLastFrameVariableData::new)), Vec3EntityPositionLastFrameVariableData::load));
        
    public static final RegistryObject<VariableDataType<Vec3EntityPositionLastTickVariableData>> VEC3_ENTITY_POSITION_LAST_TICK = REGISTER.register("vec3_entity_position_last_tick", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, Vec3EntityPositionLastTickVariableData::new)), Vec3EntityPositionLastTickVariableData::load));
        
    public static final RegistryObject<VariableDataType<Vec3EntityPositionVariableData>> VEC3_ENTITY_POSITION = REGISTER.register("vec3_entity_position", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, Vec3EntityPositionVariableData::new)), Vec3EntityPositionVariableData::load));
        
    public static final RegistryObject<VariableDataType<Vec3EntitySpeedMultiplierVariableData>> VEC3_ENTITY_SPEED_MULTIPLIER = REGISTER.register("vec3_entity_speed_multiplier", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, Vec3EntitySpeedMultiplierVariableData::new)), Vec3EntitySpeedMultiplierVariableData::load));
        
    public static final RegistryObject<VariableDataType<Vec3BBMinVariableData>> VEC3_BB_MIN = REGISTER.register("vec3_bb_min", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("bb").forGetter(data -> data.bb)
    ).apply(builder, Vec3BBMinVariableData::new)), Vec3BBMinVariableData::load));
    
    public static final RegistryObject<VariableDataType<Vec3BBMaxVariableData>> VEC3_BB_MAX = REGISTER.register("vec3_bb_max", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("bb").forGetter(data -> data.bb)
    ).apply(builder, Vec3BBMaxVariableData::new)), Vec3BBMaxVariableData::load));
    
    public static final RegistryObject<VariableDataType<Vec3BBSizeVariableData>> VEC3_BB_SIZE = REGISTER.register("vec3_bb_size", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("bb").forGetter(data -> data.bb)
    ).apply(builder, Vec3BBSizeVariableData::new)), Vec3BBSizeVariableData::load));
    
    public static final RegistryObject<VariableDataType<Vec3BBCentreVariableData>> VEC3_BB_CENTRE = REGISTER.register("vec3_bb_centre", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("bb").forGetter(data -> data.bb)
    ).apply(builder, Vec3BBCentreVariableData::new)), Vec3BBCentreVariableData::load));
    
    public static final RegistryObject<VariableDataType<Vec3ZeroVariableData>> VEC3_ZERO = REGISTER.register("vec3_zero", VariableDataType.create(() -> Codec.unit(Vec3ZeroVariableData::new), Vec3ZeroVariableData::load));
    
    
    // BOUNDING BOX
    
    public static final RegistryObject<VariableDataType<BBNewVariableData>> BB_NEW = REGISTER.register("bb_new", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("min").forGetter(data -> data.min),
        VariableData.CODEC.fieldOf("max").forGetter(data -> data.max)
    ).apply(builder, BBNewVariableData::new)), BBNewVariableData::load));
    
    public static final RegistryObject<VariableDataType<BBAtVariableData>> BB_AT = REGISTER.register("bb_at", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("size").forGetter(data -> data.size),
        VariableData.CODEC.fieldOf("pos").forGetter(data -> data.pos)
    ).apply(builder, BBAtVariableData::new)), BBAtVariableData::load));
    
    public static final RegistryObject<VariableDataType<BBOnVariableData>> BB_ON = REGISTER.register("bb_on", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("size").forGetter(data -> data.size),
        VariableData.CODEC.fieldOf("pos").forGetter(data -> data.pos)
    ).apply(builder, BBOnVariableData::new)), BBOnVariableData::load));
    
    public static final RegistryObject<VariableDataType<BBRepositionedAtVariableData>> BB_REPOSITIONED_AT = REGISTER.register("bb_repositioned_at", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("bb").forGetter(data -> data.bb),
        VariableData.CODEC.fieldOf("pos").forGetter(data -> data.pos)
    ).apply(builder, BBRepositionedAtVariableData::new)), BBRepositionedAtVariableData::load));
        
    public static final RegistryObject<VariableDataType<BBRepositionedOnVariableData>> BB_REPOSITIONED_ON = REGISTER.register("bb_repositioned_on", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("bb").forGetter(data -> data.bb),
        VariableData.CODEC.fieldOf("pos").forGetter(data -> data.pos)
    ).apply(builder, BBRepositionedOnVariableData::new)), BBRepositionedOnVariableData::load));
    
    public static final RegistryObject<VariableDataType<BBFromEntityVariableData>> BB_FROM_ENTITY = REGISTER.register("bb_from_entity", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, BBFromEntityVariableData::new)), BBFromEntityVariableData::load));
    
    public static final RegistryObject<VariableDataType<BBInflatedVariableData>> BB_INFLATED = REGISTER.register("bb_inflated", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("bb").forGetter(data -> data.bb),
        VariableData.CODEC.fieldOf("amount").forGetter(data -> data.amount)
    ).apply(builder, BBInflatedVariableData::new)), BBInflatedVariableData::load));
        
    
    // ENTITY
    
    public static final RegistryObject<VariableDataType<EntityByIDVariableData>> ENTITY_BY_ID = REGISTER.register("entity_by_id", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
    	VariableData.CODEC.fieldOf("level").forGetter(data -> data.level),
    	VariableData.CODEC.fieldOf("id").forGetter(data -> data.entityId)
    ).apply(builder, EntityByIDVariableData::new)), EntityByIDVariableData::load));
    
    public static final RegistryObject<VariableDataType<EntityLocalPlayerVariableData>> ENTITY_LOCAL_PLAYER = REGISTER.register("entity_local_player", VariableDataType.create(() -> Codec.unit(EntityLocalPlayerVariableData::new), EntityLocalPlayerVariableData::load));
    
    public static final RegistryObject<VariableDataType<EntityVehicleVariableData>> ENTITY_VEHICLE = REGISTER.register("entity_vehicle", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, EntityVehicleVariableData::new)), EntityVehicleVariableData::load));
    
    public static final RegistryObject<VariableDataType<EntityByUUIDVariableData>> ENTITY_BY_UUID = REGISTER.register("entity_by_uuid", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
      	VariableData.CODEC.fieldOf("level").forGetter(data -> data.level),
        VariableData.CODEC.fieldOf("entity_uuid").forGetter(data -> data.entityUUID)
    ).apply(builder, EntityByUUIDVariableData::new)), EntityByUUIDVariableData::load));
    
    public static final RegistryObject<VariableDataType<EntityControlledVehicleVariableData>> ENTITY_CONTROLLED_VEHICLE = REGISTER.register("entity_controlled_vehicle", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, EntityControlledVehicleVariableData::new)), EntityControlledVehicleVariableData::load));
    
    public static final RegistryObject<VariableDataType<EntityControllingPassengerVariableData>> ENTITY_CONTROLLING_PASSENGER = REGISTER.register("entity_controlling_passenger", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, EntityControllingPassengerVariableData::new)), EntityControllingPassengerVariableData::load));
    
    public static final RegistryObject<VariableDataType<EntityRootVehicleVariableData>> ENTITY_ROOT_VEHICLE = REGISTER.register("entity_root_vehicle", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, EntityRootVehicleVariableData::new)), EntityRootVehicleVariableData::load));
        
    public static final RegistryObject<VariableDataType<EntityPassengerVariableData>> ENTITY_PASSENGER = REGISTER.register("entity_passenger", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, EntityPassengerVariableData::new)), EntityPassengerVariableData::load));
    
    public static final RegistryObject<VariableDataType<EntityLastHurtByMobVariableData>> ENTITY_LAST_HURT_BY_MOB = REGISTER.register("entity_last_hurt_by_mob", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, EntityLastHurtByMobVariableData::new)), EntityLastHurtByMobVariableData::load));
    
    public static final RegistryObject<VariableDataType<EntityLastHurtByPlayerVariableData>> ENTITY_LAST_HURT_BY_PLAYER = REGISTER.register("entity_last_hurt_by_player", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, EntityLastHurtByPlayerVariableData::new)), EntityLastHurtByPlayerVariableData::load));
    
    public static final RegistryObject<VariableDataType<EntityLastHurtMobVariableData>> ENTITY_LAST_HURT_MOB = REGISTER.register("entity_last_hurt_mob", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, EntityLastHurtMobVariableData::new)), EntityLastHurtMobVariableData::load));
    
    public static final RegistryObject<VariableDataType<EntityMobTargetVariableData>> ENTITY_MOB_TARGET = REGISTER.register("entity_mob_target", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, EntityMobTargetVariableData::new)), EntityMobTargetVariableData::load));
        
        
    // LEVEL
    
    public static final RegistryObject<VariableDataType<LevelFromEntityVariableData>> LEVEL_FROM_ENTITY = REGISTER.register("level_from_entity", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
    	VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, LevelFromEntityVariableData::new)), LevelFromEntityVariableData::load));
    
    
    // LIST
    
    public static final RegistryObject<VariableDataType<ListNewVariableData>> LIST_NEW = REGISTER.register("list_new", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
    	VariableData.CODEC.listOf().optionalFieldOf("value", Lists.newArrayList()).forGetter(data -> data.value)
    ).apply(builder, ListNewVariableData::new)), ListNewVariableData::load));
    
    public static final RegistryObject<VariableDataType<ListAddVariableData>> LIST_ADD = REGISTER.register("list_add", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("list").forGetter(data -> data.list),
        VariableData.CODEC.fieldOf("element").forGetter(data -> data.element)
    ).apply(builder, ListAddVariableData::new)), ListAddVariableData::load));
    
    public static final RegistryObject<VariableDataType<ListAddAllVariableData>> LIST_ADD_ALL = REGISTER.register("list_add_all", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, ListAddAllVariableData::new)), ListAddAllVariableData::load));
    
    public static final RegistryObject<VariableDataType<ListRemoveIfVariableData>> LIST_REMOVE_IF = REGISTER.register("list_remove_if", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("list").forGetter(data -> data.list),
        VariableData.CODEC.fieldOf("condition").forGetter(data -> data.condition),
        VariableData.CODEC.optionalFieldOf("element_key", new StringNewVariableData("remove_if_list_element")).forGetter(data -> data.elementKey)
    ).apply(builder, ListRemoveIfVariableData::new)), ListRemoveIfVariableData::load));
    
    public static final RegistryObject<VariableDataType<ListFromNBTVariableData>> LIST_FROM_NBT = REGISTER.register("list_from_nbt", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("nbt").forGetter(data -> data.nbt),
        VariableData.CODEC.fieldOf("name").forGetter(data -> data.name)
    ).apply(builder, ListFromNBTVariableData::new)), ListFromNBTVariableData::load));
    
    public static final RegistryObject<VariableDataType<ListEntityPassengersVariableData>> LIST_ENTITY_PASSENGERS = REGISTER.register("list_entity_passengers", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, ListEntityPassengersVariableData::new)), ListEntityPassengersVariableData::load));
    
    public static final RegistryObject<VariableDataType<ListTagContentsVariableData>> LIST_TAG_CONTENTS = REGISTER.register("list_tag_contents", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("level").forGetter(data -> data.level),
        VariableData.CODEC.fieldOf("registry").forGetter(data -> data.registry),
        VariableData.CODEC.fieldOf("tag").forGetter(data -> data.tag)
    ).apply(builder, ListTagContentsVariableData::new)), ListTagContentsVariableData::load));
    
    public static final RegistryObject<VariableDataType<ListTagNamesVariableData>> LIST_TAG_NAMES = REGISTER.register("list_tag_names", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("level").forGetter(data -> data.level),
        VariableData.CODEC.fieldOf("registry").forGetter(data -> data.registry)
    ).apply(builder, ListTagNamesVariableData::new)), ListTagNamesVariableData::load));
    
    public static final RegistryObject<VariableDataType<ListRegistryContentsVariableData>> LIST_REGISTRY_CONTENTS = REGISTER.register("list_registry_contents", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("level").forGetter(data -> data.level),
        VariableData.CODEC.fieldOf("registry").forGetter(data -> data.registry)
    ).apply(builder, ListRegistryContentsVariableData::new)), ListRegistryContentsVariableData::load));
    
    public static final RegistryObject<VariableDataType<ListEntitiesInBBVariableData>> LIST_ENTITIES_IN_BB = REGISTER.register("list_entities_in_bb", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("level").forGetter(data -> data.level),
        VariableData.CODEC.fieldOf("bb").forGetter(data -> data.bb),
        VariableData.CODEC.optionalFieldOf("entity", new NullVariableData()).forGetter(data -> data.entity),
        VariableData.CODEC.optionalFieldOf("condition", new BoolNewVariableData(true)).forGetter(data -> data.condition),
        VariableData.CODEC.optionalFieldOf("current_entity_key", new StringNewVariableData("current_entity")).forGetter(data -> data.currentEntityKey)
    ).apply(builder, ListEntitiesInBBVariableData::new)), ListEntitiesInBBVariableData::load));
    
    public static final RegistryObject<VariableDataType<ListAllEntitiesInLevelVariableData>> LIST_ALL_ENTITIES_IN_LEVEL = REGISTER.register("list_all_entities_in_level", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("level").forGetter(data -> data.level)
    ).apply(builder, ListAllEntitiesInLevelVariableData::new)), ListAllEntitiesInLevelVariableData::load));
    
    public static final RegistryObject<VariableDataType<ListLivingArmourVariableData>> LIST_LIVING_ARMOUR = REGISTER.register("list_living_armour", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, ListLivingArmourVariableData::new)), ListLivingArmourVariableData::load));
    
    
    // DATA OVERRIDE
    
    public static final RegistryObject<VariableDataType<DataOverrideNewVariableData>> DATA_OVERRIDE_NEW = REGISTER.register("data_override_new", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        UCMDataOverride.CODEC.fieldOf("value").forGetter(data -> data.value)
    ).apply(builder, DataOverrideNewVariableData::new)), DataOverrideNewVariableData::load));
    
    
    // KEYED DATA
    
    public static final RegistryObject<VariableDataType<KeyedDataNewVariableData>> KEYED_DATA_NEW = REGISTER.register("keyed_data_new", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
    	VariableData.CODEC.fieldOf("key").forGetter(data -> data.key),
    	VariableData.CODEC.optionalFieldOf("data", new NullVariableData()).forGetter(data -> data.data)
    ).apply(builder, KeyedDataNewVariableData::new)), KeyedDataNewVariableData::load));
      
    
    // CLASS
    
    public static final RegistryObject<VariableDataType<ClassByNameVariableData>> CLASS_BY_NAME = REGISTER.register("class_by_name", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("name").forGetter(data -> data.name)
    ).apply(builder, ClassByNameVariableData::new)), ClassByNameVariableData::load));
    
    public static final RegistryObject<VariableDataType<ClassFromDataVariableData>> CLASS_FROM_DATA = REGISTER.register("class_from_data", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("data").forGetter(data -> data.data)
    ).apply(builder, ClassFromDataVariableData::new)), ClassFromDataVariableData::load));
        
    
    // MISC
    
    public static final RegistryObject<VariableDataType<NullVariableData>> NULL = REGISTER.register("null", VariableDataType.create(() -> Codec.unit(NullVariableData::new), NullVariableData::load));
    
    public static final RegistryObject<VariableDataType<FromKeyVariableData>> FROM_KEY = REGISTER.register("from_key", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("key").forGetter(data -> data.key)
    ).apply(builder, FromKeyVariableData::new)), FromKeyVariableData::load));
    
    public static final RegistryObject<VariableDataType<FromKeyLastVariableData>> FROM_KEY_LAST = REGISTER.register("from_key_last", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("key").forGetter(data -> data.key)
    ).apply(builder, FromKeyLastVariableData::new)), FromKeyLastVariableData::load));
    
    public static final RegistryObject<VariableDataType<IfVariableData>> IF = REGISTER.register("if", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("if").forGetter(data -> data.condition),
        VariableData.CODEC.fieldOf("then").forGetter(data -> data.then),
        VariableData.CODEC.optionalFieldOf("else", new NullVariableData()).forGetter(data -> data.elze)  
    ).apply(builder, IfVariableData::new)), IfVariableData::load));
        	
    public static final RegistryObject<VariableDataType<SetVariableData>> SET = REGISTER.register("set", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("data").forGetter(data -> data.data),
        VariableData.CODEC.fieldOf("set_to").forGetter(data -> data.setTo)
    ).apply(builder, SetVariableData::new)), SetVariableData::load));
    	
    public static final RegistryObject<VariableDataType<DoMultiVariableData>> DO_MULTI = REGISTER.register("do_multi", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("do").forGetter(data -> data.doo),
        VariableData.CODEC.optionalFieldOf("break_key", new StringNewVariableData("break_do_multi")).forGetter(data -> data.breakKey)
    ).apply(builder, DoMultiVariableData::new)), DoMultiVariableData::load));
        	
    public static final RegistryObject<VariableDataType<StoreDataVariableData>> STORE_DATA = REGISTER.register("store_data", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("store_in").forGetter(data -> data.storeIn),
        VariableData.CODEC.fieldOf("storage_key").forGetter(data -> data.storageKey),
        VariableData.CODEC.optionalFieldOf("data", new NullVariableData()).forGetter(data -> data.data),
        VariableData.CODEC.optionalFieldOf("duration", new NumNewVariableData(0)).forGetter(data -> data.duration),
        VariableData.CODEC.optionalFieldOf("save", new BoolNewVariableData(false)).forGetter(data -> data.save),
        VariableData.CODEC.optionalFieldOf("crystalise", new BoolNewVariableData(false)).forGetter(data -> data.crystalise)
    ).apply(builder, StoreDataVariableData::new)), StoreDataVariableData::load));
        
    public static final RegistryObject<VariableDataType<RemoveStoredDataVariableData>> REMOVE_STORED_DATA = REGISTER.register("remove_stored_data", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("storing").forGetter(data -> data.storing),
        VariableData.CODEC.fieldOf("storage_key").forGetter(data -> data.storageKey)
    ).apply(builder, RemoveStoredDataVariableData::new)), RemoveStoredDataVariableData::load));
        
    public static final RegistryObject<VariableDataType<AddKeyedDataVariableData>> ADD_KEYED_DATA = REGISTER.register("add_keyed_data", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
    	VariableData.CODEC.fieldOf("key").forGetter(data -> data.key),
    	VariableData.CODEC.optionalFieldOf("data", new NullVariableData()).forGetter(data -> data.data),
    	VariableData.CODEC.optionalFieldOf("crystalise", new BoolNewVariableData(false)).forGetter(data -> data.crystalise)
    ).apply(builder, AddKeyedDataVariableData::new)), AddKeyedDataVariableData::load));
       
    public static final RegistryObject<VariableDataType<RemoveKeyedDataVariableData>> REMOVE_KEYED_DATA = REGISTER.register("remove_keyed_data", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("key").forGetter(data -> data.key)
    ).apply(builder, RemoveKeyedDataVariableData::new)), RemoveKeyedDataVariableData::load));
        
    public static final RegistryObject<VariableDataType<PrintDebugVariableData>> PRINT_DEBUG = REGISTER.register("print_debug", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("message").forGetter(data -> data.toLog)
    ).apply(builder, PrintDebugVariableData::new)), PrintDebugVariableData::load));
        
    public static final RegistryObject<VariableDataType<TriggerUCMEventVariableData>> TRIGGER_UCM_EVENT = REGISTER.register("trigger_ucm_event", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("trigger").forGetter(data -> data.trigger),
        VariableData.CODEC.optionalFieldOf("keyed_data", new ListNewVariableData(Lists.newArrayList())).forGetter(data -> data.keyedData),
        VariableData.CODEC.optionalFieldOf("trigger_on_current_side", new BoolNewVariableData(true)).forGetter(data -> data.triggerOnCurrentSide),
        VariableData.CODEC.optionalFieldOf("sync_to_client", new BoolNewVariableData(false)).forGetter(data -> data.syncToClient),
        VariableData.CODEC.optionalFieldOf("sync_to_server", new BoolNewVariableData(false)).forGetter(data -> data.syncToServer)
    ).apply(builder, TriggerUCMEventVariableData::new)), TriggerUCMEventVariableData::load));
        
    public static final RegistryObject<VariableDataType<ForEachVariableData>> FOR_EACH = REGISTER.register("for_each", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("list").forGetter(data -> data.list),
        VariableData.CODEC.fieldOf("do").forGetter(data -> data.doFor),
        VariableData.CODEC.optionalFieldOf("element_key", new StringNewVariableData("for_each_list_element")).forGetter(data -> data.elementKey),
        VariableData.CODEC.optionalFieldOf("index_key", new StringNewVariableData("for_each_list_index")).forGetter(data -> data.indexKey),
        VariableData.CODEC.optionalFieldOf("break_key", new StringNewVariableData("break_for_each")).forGetter(data -> data.breakKey)
    ).apply(builder, ForEachVariableData::new)), ForEachVariableData::load));
        
    public static final RegistryObject<VariableDataType<ForCountVariableData>> FOR_COUNT = REGISTER.register("for_count", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("times").forGetter(data -> data.times),
        VariableData.CODEC.fieldOf("do").forGetter(data -> data.doFor),
        VariableData.CODEC.optionalFieldOf("count_key", new StringNewVariableData("current_count")).forGetter(data -> data.countKey),
        VariableData.CODEC.optionalFieldOf("break_key", new StringNewVariableData("break_for_count")).forGetter(data -> data.breakKey)
    ).apply(builder, ForCountVariableData::new)), ForCountVariableData::load));
        
    public static final RegistryObject<VariableDataType<WhileVariableData>> WHILE = REGISTER.register("while", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("condition").forGetter(data -> data.condition),
        VariableData.CODEC.fieldOf("do").forGetter(data -> data.doo)
    ).apply(builder, WhileVariableData::new)), WhileVariableData::load));
    
    public static final RegistryObject<VariableDataType<FromNBTVariableData>> FROM_NBT = REGISTER.register("from_nbt", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("nbt").forGetter(data -> data.nbt)
    ).apply(builder, FromNBTVariableData::new)), FromNBTVariableData::load));
    
    public static final RegistryObject<VariableDataType<LoadNBTIntoEntityVariableData>> LOAD_NBT_INTO_ENTITY = REGISTER.register("load_nbt_into_entity", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity),
        VariableData.CODEC.fieldOf("nbt").forGetter(data -> data.nbt)
    ).apply(builder, LoadNBTIntoEntityVariableData::new)), LoadNBTIntoEntityVariableData::load));
    
    public static final RegistryObject<VariableDataType<DoBeforeReturnVariableData>> DO_BEFORE_RETURN = REGISTER.register("do_before_return", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("do").forGetter(data -> data.doo),
        VariableData.CODEC.fieldOf("return").forGetter(data -> data.returnn)
    ).apply(builder, DoBeforeReturnVariableData::new)), DoBeforeReturnVariableData::load));
    
    public static final RegistryObject<VariableDataType<FromListVariableData>> FROM_LIST = REGISTER.register("from_list", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("list").forGetter(data -> data.list),
        VariableData.CODEC.fieldOf("index").forGetter(data -> data.index)
    ).apply(builder, FromListVariableData::new)), FromListVariableData::load));
    
    public static final RegistryObject<VariableDataType<FromStoredDataVariableData>> FROM_STORED_DATA = REGISTER.register("from_stored_data", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("storing").forGetter(data -> data.storing),
        VariableData.CODEC.fieldOf("storage_key").forGetter(data -> data.storageKey)
    ).apply(builder, FromStoredDataVariableData::new)), FromStoredDataVariableData::load));
    
    public static final RegistryObject<VariableDataType<MoveEntityVariableData>> MOVE_ENTITY = REGISTER.register("move_entity", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity),
        VariableData.CODEC.fieldOf("motion").forGetter(data -> data.motion)
    ).apply(builder, MoveEntityVariableData::new)), MoveEntityVariableData::load));
    
    public static final RegistryObject<VariableDataType<DismountEntityVariableData>> DISMOUNT_ENTITY = REGISTER.register("dismount_entity", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, DismountEntityVariableData::new)), DismountEntityVariableData::load));
    
    public static final RegistryObject<VariableDataType<EjectEntityPassengersVariableData>> EJECT_ENTITY_PASSENGERS = REGISTER.register("eject_entity_passengers", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, EjectEntityPassengersVariableData::new)), EjectEntityPassengersVariableData::load));
    
    public static final RegistryObject<VariableDataType<ExtinguishEntityVariableData>> EXTINGUISH_ENTITY = REGISTER.register("extinguish_entity", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, ExtinguishEntityVariableData::new)), ExtinguishEntityVariableData::load));
    
    public static final RegistryObject<VariableDataType<RemoveEntityVariableData>> REMOVE_ENTITY = REGISTER.register("remove_entity", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, RemoveEntityVariableData::new)), RemoveEntityVariableData::load));
    
    public static final RegistryObject<VariableDataType<AddAttributeModifierToLivingVariableData>> ADD_ATTRIBUTE_MODIFIER_TO_LIVING = REGISTER.register("add_attribute_modifier_to_living", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity),
        VariableData.CODEC.fieldOf("attribute").forGetter(data -> data.attribute),
        VariableData.CODEC.fieldOf("modifier_uuid").forGetter(data -> data.modifierUUID),
        VariableData.CODEC.fieldOf("amount").forGetter(data -> data.amount),
        VariableData.CODEC.fieldOf("operation").forGetter(data -> data.operation)
    ).apply(builder, AddAttributeModifierToLivingVariableData::new)), AddAttributeModifierToLivingVariableData::load));
    
    public static final RegistryObject<VariableDataType<RemoveAttributeModifierFromLivingVariableData>> REMOVE_ATTRIBUTE_MODIFIER_FROM_LIVING = REGISTER.register("remove_attribute_modifier_from_living", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity),
        VariableData.CODEC.fieldOf("attribute").forGetter(data -> data.attribute),
        VariableData.CODEC.fieldOf("modifier_uuid").forGetter(data -> data.modifierUUID)
    ).apply(builder, RemoveAttributeModifierFromLivingVariableData::new)), RemoveAttributeModifierFromLivingVariableData::load));
    
    public static final RegistryObject<VariableDataType<HealLivingVariableData>> HEAL_LIVING = REGISTER.register("heal_living", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity),
        VariableData.CODEC.fieldOf("amount").forGetter(data -> data.amount)
    ).apply(builder, HealLivingVariableData::new)), HealLivingVariableData::load));
    
    public static final RegistryObject<VariableDataType<KnockbackLivingVariableData>> KNOCKBACK_LIVING = REGISTER.register("knockback_living", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity),
        VariableData.CODEC.fieldOf("motion").forGetter(data -> data.motion)
    ).apply(builder, KnockbackLivingVariableData::new)), KnockbackLivingVariableData::load));
    
    public static final RegistryObject<VariableDataType<PushEntityVariableData>> PUSH_ENTITY = REGISTER.register("push_entity", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity),
        VariableData.CODEC.fieldOf("motion").forGetter(data -> data.motion)
    ).apply(builder, PushEntityVariableData::new)), PushEntityVariableData::load));
    
    public static final RegistryObject<VariableDataType<LivingSwapHandItemsVariableData>> LIVING_SWAP_HAND_ITEMS = REGISTER.register("living_swap_hand_items", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, LivingSwapHandItemsVariableData::new)), LivingSwapHandItemsVariableData::load));
    
    public static final RegistryObject<VariableDataType<LivingSwingHandVariableData>> LIVING_SWING_HAND = REGISTER.register("living_swing_hand", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity),
        VariableData.CODEC.fieldOf("hand").forGetter(data -> data.hand)
    ).apply(builder, LivingSwingHandVariableData::new)), LivingSwingHandVariableData::load));
    
    public static final RegistryObject<VariableDataType<LivingJumpVariableData>> LIVING_JUMP = REGISTER.register("living_jump", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, LivingJumpVariableData::new)), LivingJumpVariableData::load));
    
    public static final RegistryObject<VariableDataType<LivingStopUsingItemVariableData>> LIVING_STOP_USING_ITEM = REGISTER.register("living_stop_using_item", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity)
    ).apply(builder, LivingStopUsingItemVariableData::new)), LivingStopUsingItemVariableData::load));
    
    public static final RegistryObject<VariableDataType<LookAtVariableData>> LOOK_AT = REGISTER.register("look_at", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity),
        VariableData.CODEC.fieldOf("pos").forGetter(data -> data.pos)
    ).apply(builder, LookAtVariableData::new)), LookAtVariableData::load));
    
    public static final RegistryObject<VariableDataType<LeashToVariableData>> LEASH_TO = REGISTER.register("leash_to", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("a").forGetter(data -> data.a),
        VariableData.CODEC.fieldOf("b").forGetter(data -> data.b)
    ).apply(builder, LeashToVariableData::new)), LeashToVariableData::load));
    
    public static final RegistryObject<VariableDataType<RemoveItemCooldownVariableData>> REMOVE_ITEM_COOLDOWN = REGISTER.register("remove_item_cooldown", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("entity").forGetter(data -> data.entity),
        VariableData.CODEC.fieldOf("item").forGetter(data -> data.item)
    ).apply(builder, RemoveItemCooldownVariableData::new)), RemoveItemCooldownVariableData::load));
    
    public static final RegistryObject<VariableDataType<PlaySoundVariableData>> PLAY_SOUND = REGISTER.register("play_sound", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("level").forGetter(data -> data.level),
        VariableData.CODEC.fieldOf("sound").forGetter(data -> data.sound),
        VariableData.CODEC.optionalFieldOf("volume", new NumNewVariableData(1)).forGetter(data -> data.volume),
        VariableData.CODEC.optionalFieldOf("pitch", new NumNewVariableData(1)).forGetter(data -> data.pitch),
        VariableData.CODEC.optionalFieldOf("source", new StringNewVariableData("MASTER")).forGetter(data -> data.source),
        VariableData.CODEC.fieldOf("pos").forGetter(data -> data.pos)
    ).apply(builder, PlaySoundVariableData::new)), PlaySoundVariableData::load));
    
    public static final RegistryObject<VariableDataType<SpawnCustomisableParticleVariableData>> SPAWN_CUSTOMISABLE_PARTICLE = REGISTER.register("spawn_customisable_particle", VariableDataType.create(() -> RecordCodecBuilder.create(builder -> builder.group(
        VariableData.CODEC.fieldOf("level").forGetter(data -> data.level),
        VariableData.CODEC.fieldOf("pos").forGetter(data -> data.pos),
        VariableData.CODEC.fieldOf("texture").forGetter(data -> data.texture),
        VariableData.CODEC.optionalFieldOf("on_created", new NullVariableData()).forGetter(data -> data.onCreated),
        VariableData.CODEC.optionalFieldOf("on_tick_pre", new NullVariableData()).forGetter(data -> data.onTickPre),
		VariableData.CODEC.optionalFieldOf("on_tick_post", new NullVariableData()).forGetter(data -> data.onTickPost),
		VariableData.CODEC.optionalFieldOf("on_render_pre", new NullVariableData()).forGetter(data -> data.onRenderPre),
		VariableData.CODEC.optionalFieldOf("on_render_post", new NullVariableData()).forGetter(data -> data.onRenderPost),
        VariableData.CODEC.optionalFieldOf("keyed_data", new ListNewVariableData(Lists.newArrayList())).forGetter(data -> data.keyedData)
    ).apply(builder, SpawnCustomisableParticleVariableData::new)), SpawnCustomisableParticleVariableData::load));
}