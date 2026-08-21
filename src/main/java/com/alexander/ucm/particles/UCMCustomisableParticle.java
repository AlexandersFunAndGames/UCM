package com.alexander.ucm.particles;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.alexander.ucm.init.ParticleTypeInit;
import com.alexander.ucm.interfaces.HasStoredData;
import com.alexander.ucm.variable_data.StoredDataInstance;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.bool.BoolNewVariableData;
import com.alexander.ucm.variable_data.keyed_data.KeyedData;
import com.alexander.ucm.variable_data.list.ListAddAllVariableData;
import com.alexander.ucm.variable_data.list.ListNewVariableData;
import com.alexander.ucm.variable_data.misc.CodeLinkVariableData;
import com.alexander.ucm.variable_data.number.NumNewVariableData;
import com.alexander.ucm.variable_data.vec3.Vec3NewVariableData;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

public class UCMCustomisableParticle<T extends UCMCustomisableParticle.Options> extends SingleQuadParticle implements HasStoredData {
	  
	public static final Map<ResourceLocation, ParticleRenderType> PARTICLE_RENDER_TYPES = Maps.newHashMap();
	public static final Map<ResourceLocation, Pair<Integer, Boolean>> FRAMES = Maps.newHashMap();
	
	public final ResourceLocation texture;

	public final VariableData onCreated;
	public final VariableData onTickPre;
	public final VariableData onTickPost;
	public final VariableData onRenderPre;
	public final VariableData onRenderPost;
	public final VariableData keyedData;
	
	public float scaleO;
	public float scale;
	public float brightness = -1;
	public float currentTexture = 0;
	public final int frameCount;
	public final boolean verticalTexture;
	
	public UCMCustomisableParticle(ClientLevel level, double x, double y, double z, T options) {
		super(level, x, y, z, 0, 0, 0);
		
		this.scale = quadSize;
		
		this.texture = options.texture;
		Pair<Integer, Boolean> framesAssessed = assessFrames();
		this.frameCount = framesAssessed.getFirst();
		this.verticalTexture = framesAssessed.getSecond();
		this.onCreated = options.onCreated;
		this.onTickPre = options.onTickPre;
		this.onTickPost = options.onTickPost;
		this.onRenderPre = options.onRenderPre;
		this.onRenderPost = options.onRenderPost;
		this.keyedData = options.keyedData;
		
		performTask(onCreated);

	}
	
	@Override
	public void tick() {
		performTask(onTickPre);
		
		this.scaleO = scale;
		this.oRoll = roll;
		super.tick();
		
		performTask(onTickPost);
	}
	
	public void performTask(VariableData task) {
		if (!Minecraft.getInstance().isPaused()) {
			List<VariableData> l = Lists.newArrayList();
			l.addAll(keyedData.getFlex());
	 		KeyedData.performTask(task, new ListAddAllVariableData(new ListNewVariableData(l), new ListNewVariableData(List.of(
	 				KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("colour", new Vec3NewVariableData(new Vec3(rCol, gCol, bCol)))),
					KeyedData.variable(new KeyedData("opacity", new NumNewVariableData(alpha))),
					KeyedData.variable(new KeyedData("pos", new Vec3NewVariableData(new Vec3(x, y, z)))),
					KeyedData.variable(new KeyedData("pos_last_tick", new Vec3NewVariableData(new Vec3(xo, yo, zo)))),
					KeyedData.variable(new KeyedData("motion", new Vec3NewVariableData(new Vec3(xd, yd, zd)))),
					KeyedData.variable(new KeyedData("current_texture", new NumNewVariableData(currentTexture))),
					KeyedData.variable(new KeyedData("scale", new NumNewVariableData(scale))),
					KeyedData.variable(new KeyedData("scale_last_tick", new NumNewVariableData(scaleO))),
					KeyedData.variable(new KeyedData("roll", new NumNewVariableData(roll))),
					KeyedData.variable(new KeyedData("roll_last_tick", new NumNewVariableData(oRoll))),
					KeyedData.variable(new KeyedData("age", new NumNewVariableData((float)age / 20.0F))),
					KeyedData.variable(new KeyedData("lifetime", new NumNewVariableData((float)lifetime / 20.0F))),
					KeyedData.variable(new KeyedData("on_ground", new BoolNewVariableData(onGround))),
					KeyedData.variable(new KeyedData("has_physics", new BoolNewVariableData(hasPhysics))),
					KeyedData.variable(new KeyedData("removed", new BoolNewVariableData(removed))),
					KeyedData.variable(new KeyedData("gravity", new NumNewVariableData(gravity))),
					KeyedData.variable(new KeyedData("friction", new NumNewVariableData(friction))),
					KeyedData.variable(new KeyedData("brightness", new NumNewVariableData(brightness))),
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level))),
					KeyedData.variable(new KeyedData("on_created", new CodeLinkVariableData(level)))
			))));
			Vec3 rgb = KeyedData.getLast("colour").getFlex();
			rCol = (float) rgb.x;
			gCol = (float) rgb.y;
			bCol = (float) rgb.z;
			alpha = Mth.clamp(KeyedData.getLast("opacity").<Number>getFlex().floatValue(), 0.0F, 1.0F);
			Vec3 pos = KeyedData.getLast("pos").getFlex();
			setPos(pos.x, pos.y, pos.z);
			Vec3 posO = KeyedData.getLast("pos_last_tick").getFlex();
			xo = posO.x;
			yo = posO.y;
			zo = posO.z;
			Vec3 motion = KeyedData.getLast("motion").getFlex(); 
			xd = motion.x;
			yd = motion.y;
			zd = motion.z;
			currentTexture = KeyedData.getLast("current_texture").<Number>getFlex().floatValue() % frameCount;
			scale = KeyedData.getLast("scale").<Number>getFlex().floatValue();
			scaleO = KeyedData.getLast("scale_last_tick").<Number>getFlex().floatValue();
			roll = KeyedData.getLast("roll").<Number>getFlex().floatValue();
			oRoll = KeyedData.getLast("roll_last_tick").<Number>getFlex().floatValue();
			age = (int)(KeyedData.getLast("age").<Number>getFlex().floatValue() * 20.0F);
			lifetime = (int)(KeyedData.getLast("lifetime").<Number>getFlex().floatValue() * 20.0F);
			if (lifetime <= 0) {
				lifetime = Integer.MAX_VALUE;
			}
			onGround = KeyedData.getLast("on_ground").<Boolean>getFlex().booleanValue();
			hasPhysics = KeyedData.getLast("has_physics").<Boolean>getFlex().booleanValue();
			if (KeyedData.getLast("removed").<Boolean>getFlex().booleanValue()) {
				remove();
			}
			gravity = KeyedData.getLast("gravity").<Number>getFlex().floatValue();
			friction = KeyedData.getLast("friction").<Number>getFlex().floatValue();
			brightness = KeyedData.getLast("brightness").<Number>getFlex().floatValue();
		}
	}
	
	@Override
	public void render(VertexConsumer p_107678_, Camera p_107679_, float p_107680_) {
		performTask(onRenderPre);
		super.render(p_107678_, p_107679_, p_107680_);
		performTask(onRenderPost);
	}
	
	@Override
	protected int getLightColor(float partialTick) {
	    if (brightness < 0) {
	        return super.getLightColor(partialTick);
	    }

	    int i = Mth.clamp((int)(brightness * 15.0F), 0, 15);
	    
	    return LightTexture.pack(i, i);
	}
	
	@Override
	public float getQuadSize(float p_107681_) {
		return Mth.lerp(p_107681_, this.scaleO, this.scale);
	}
	
	@Override
	public ParticleRenderType getRenderType() {
		return PARTICLE_RENDER_TYPES.computeIfAbsent(texture, TexturedParticleRenderType::new);
	}
	
	@Override
	protected float getU0() {
		return verticalTexture ? 0 : Uv0();
	}

	@Override
	protected float getU1() {
		return verticalTexture ? 1 : Uv1();
	}

	@Override
	protected float getV0() {
		return verticalTexture ? Uv0() : 0;
	}

	@Override
	protected float getV1() {
		return verticalTexture ? Uv1() : 1;
	}
	
	public float Uv0() {
		return Mth.floor(currentTexture) / (float)frameCount;
	}
	
	public float Uv1() {
		return (Mth.floor(currentTexture) + 1) / (float)frameCount;
	}
	
	public Pair<Integer, Boolean> assessFrames() {
		return FRAMES.computeIfAbsent(texture, tex -> {
			int texWidth = 0;
			int texHeight = 0;
			Resource resource = Minecraft.getInstance().getResourceManager().getResource(tex).orElseThrow();
			try (NativeImage image = NativeImage.read(resource.open())) {
				texWidth = image.getWidth();
				texHeight = image.getHeight();
			} catch (IOException e) {
				e.printStackTrace();
			}
			if (texHeight > texWidth) {
				return Pair.of(texHeight / texWidth, true);
			} else {
				return Pair.of(texWidth / texHeight, false);
			}
		});
	}
	
	private final Map<String, StoredDataInstance> storedData = Maps.newHashMap();
	
	@Override
	public Map<String, StoredDataInstance> storedData() {
		return storedData;
	}

	@Override
	public void syncStoredDataUpdated(String name, StoredDataInstance data) { }
	
	public static class TexturedParticleRenderType implements ParticleRenderType {
		public final ResourceLocation texture;
		
		public TexturedParticleRenderType(ResourceLocation texture) {
			this.texture = texture;
		}
		
		public void begin(BufferBuilder builder, TextureManager textureManager) {
			RenderSystem.depthMask(true);
			RenderSystem.setShader(GameRenderer::getParticleShader);
			RenderSystem.setShaderTexture(0, texture);
			RenderSystem.enableBlend();
			RenderSystem.defaultBlendFunc();
			builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
		}

		public void end(Tesselator tesselator) {
			tesselator.end();
		}

		public String toString() {
			return "UCM_CUSTOMISABLE_PARTICLE_" + texture;
		}
	}
	
	public static class ReloadListener implements ResourceManagerReloadListener {
		
		public static final ReloadListener INSTANCE = new ReloadListener();
		
		@Override
		public void onResourceManagerReload(ResourceManager manager) {
			PARTICLE_RENDER_TYPES.clear();
			FRAMES.clear();
		}
	}

	@OnlyIn(Dist.CLIENT)
	public static class Provider implements ParticleProvider<UCMCustomisableParticle.Options> {

		public Particle createParticle(UCMCustomisableParticle.Options options, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
			return new UCMCustomisableParticle<>(level, x, y, z, options);
		}
		
	}
	
	public static class Options implements ParticleOptions {

		public final ResourceLocation texture;
		public final VariableData onCreated;
		public final VariableData onTickPre;
		public final VariableData onTickPost;
		public final VariableData onRenderPre;
		public final VariableData onRenderPost;
		public final VariableData keyedData;
		
		public static Codec<Options> CODEC() {
			return RecordCodecBuilder.create(builder -> builder
				.group(ResourceLocation.CODEC.fieldOf("texture").forGetter(data -> data.texture),
						VariableData.CODEC.fieldOf("on_created").forGetter(data -> data.onCreated),
						VariableData.CODEC.fieldOf("on_tick_pre").forGetter(data -> data.onTickPre),
						VariableData.CODEC.fieldOf("on_tick_post").forGetter(data -> data.onTickPost),
						VariableData.CODEC.fieldOf("on_render_pre").forGetter(data -> data.onRenderPre),
						VariableData.CODEC.fieldOf("on_render_post").forGetter(data -> data.onRenderPost),
						VariableData.CODEC.fieldOf("keyed_data").forGetter(data -> data.keyedData))
				.apply(builder, Options::new));
		}

		public static final ParticleOptions.Deserializer<Options> DESERIALIZER = new ParticleOptions.Deserializer<Options>() {
			public Options fromCommand(ParticleType<Options> type, StringReader reader) throws CommandSyntaxException {
				reader.expect(' ');
				return new Options(ResourceLocation.parse(reader.readString()), VariableData.fromReg(TagParser.parseTag(reader.readString())), VariableData.fromReg(TagParser.parseTag(reader.readString())), VariableData.fromReg(TagParser.parseTag(reader.readString())), VariableData.fromReg(TagParser.parseTag(reader.readString())), VariableData.fromReg(TagParser.parseTag(reader.readString())), VariableData.fromReg(TagParser.parseTag(reader.readString())));
			}

			public Options fromNetwork(ParticleType<Options> type, FriendlyByteBuf buf) {
				return new Options(ResourceLocation.parse(buf.readUtf()), VariableData.fromReg(buf.readNbt()), VariableData.fromReg(buf.readNbt()), VariableData.fromReg(buf.readNbt()), VariableData.fromReg(buf.readNbt()), VariableData.fromReg(buf.readNbt()), VariableData.fromReg(buf.readNbt()));
			}
		};

		public Options(ResourceLocation texture, VariableData onCreated, VariableData onTickPre, VariableData onTickPost, VariableData onRenderPre, VariableData onRenderPost, VariableData keyedData) {
			this.texture = texture;
			this.onCreated = onCreated; 
			this.onTickPre = onTickPre;
			this.onTickPost = onTickPost;
			this.onRenderPre = onRenderPre;
			this.onRenderPost = onRenderPost;
			this.keyedData = keyedData;
		}

		public void writeToNetwork(FriendlyByteBuf buf) {
			buf.writeUtf(texture.toString());
			buf.writeNbt(onCreated.save());
			buf.writeNbt(onTickPre.save());
			buf.writeNbt(onTickPost.save());
			buf.writeNbt(onRenderPre.save());
			buf.writeNbt(onRenderPost.save());
			buf.writeNbt(keyedData.save());
		}

		public String writeToString() {
			return String.format(Locale.ROOT, "%s %s %s %s %s %s %s", texture, onCreated, onTickPre, onTickPost, onRenderPre, onRenderPost, keyedData);
		}

		public ParticleType<Options> getType() {
			return ParticleTypeInit.CUSTOMISABLE.get();
		}	
	}
}