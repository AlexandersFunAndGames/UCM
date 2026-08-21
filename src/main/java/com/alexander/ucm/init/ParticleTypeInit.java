package com.alexander.ucm.init;

import java.util.function.Function;

import com.alexander.ucm.UCM;
import com.alexander.ucm.particles.UCMCustomisableParticle;
import com.mojang.serialization.Codec;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public class ParticleTypeInit {

	public static final DeferredRegister<ParticleType<?>> REGISTER = DeferredRegister.create(Registries.PARTICLE_TYPE, UCM.MODID);
	
	public static final RegistryObject<ParticleType<UCMCustomisableParticle.Options>> CUSTOMISABLE = registerWithOptions("customisable", true, UCMCustomisableParticle.Options.DESERIALIZER, codec -> UCMCustomisableParticle.Options.CODEC());
	
	private static <T extends ParticleOptions> RegistryObject<ParticleType<T>> registerWithOptions(String name, boolean overrideLimiter, ParticleOptions.Deserializer<T> deserializer, final Function<ParticleType<T>, Codec<T>> codec) {
		return REGISTER.register(name,
				() -> new ParticleType<T>(overrideLimiter, deserializer) {
					public Codec<T> codec() {
						return codec.apply(this);
					}
				});
	}
}