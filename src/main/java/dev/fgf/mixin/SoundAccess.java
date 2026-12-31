package dev.fgf.mixin;

import com.mojang.blaze3d.audio.Channel;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/** The way from a sound that plays to its source in OpenAL. */
public final class SoundAccess {
	private SoundAccess() {
	}

	@Mixin(SoundManager.class)
	public interface Manager {
		@Accessor("soundEngine")
		SoundEngine fgf$engine();
	}

	@Mixin(SoundEngine.class)
	public interface Engine {
		@Accessor("instanceToChannel")
		Map<SoundInstance, ChannelAccess.ChannelHandle> fgf$channels();
	}

	@Mixin(Channel.class)
	public interface Source {
		@Accessor("source")
		int fgf$source();
	}
}
