package com.alexander.ucm.neoforge.compat.spells;

import com.alexander.ucm.neoforge.compat.irons_spellbooks.SpellbooksMana;
import com.alexander.ucm.neoforge.compat.irons_spellbooks.Spellbooks316Compat;
import com.alexander.ucm.neoforge.compat.skillcasting.SkillcastingCompat;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import org.apache.maven.artifact.versioning.ArtifactVersion;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;

import javax.annotation.Nullable;
import java.util.List;

public final class Spells {
	// null without Skillcasting or Spellbooks
	@Nullable
	private static SpellSystem system;
	@Nullable
	private static ManaSystem mana;

	public static void register() {
		ArtifactVersion spellbooks = ModList.get().getModContainerById("irons_spellbooks").map(mod -> mod.getModInfo().getVersion()).orElse(null);
		// 4 casts through Skillcasting, which can be there without it
		if (spellbooks != null && spellbooks.compareTo(new DefaultArtifactVersion("1.21.1-4")) < 0) {
			Spellbooks316Compat old = new Spellbooks316Compat();
			system = old;
			mana = old;
		} else if (ModList.get().isLoaded("skillcasting")) {
			system = new SkillcastingCompat();
			if (spellbooks != null) mana = new SpellbooksMana();
		}
	}

	@Nullable
	public static SpellSystem system() {
		return system;
	}

	@Nullable
	public static ManaSystem mana() {
		return mana;
	}

	public static List<ResourceLocation> ids() {
		return system == null ? List.of() : system.spells().sorted().toList();
	}

	private Spells() {
	}
}
