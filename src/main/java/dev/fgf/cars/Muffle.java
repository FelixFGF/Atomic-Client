package dev.fgf.cars;

import dev.fgf.mixin.SoundAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.sounds.SoundSource;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.lwjgl.openal.EXTEfx;

import java.util.Map;
import java.util.function.Predicate;

/** Glass and metal between the ear and a sound: a low pass on single sounds. Without that part of OpenAL they only get quieter. */
final class Muffle {
	private static int filter; // only the sound thread touches it
	private static float world = 1;

	private Muffle() {
	}

	private static Map<SoundInstance, ChannelAccess.ChannelHandle> playing() {
		return ((SoundAccess.Engine) ((SoundAccess.Manager) Minecraft.getInstance().getSoundManager()).fgf$engine()).fgf$channels();
	}

	/** bright: 1 = clear, 0 = only what comes through a wall. False: the sound does not play yet. */
	static boolean set(SoundInstance s, float gain, float bright) {
		var handle = playing().get(s);
		if (handle != null) set(handle, gain, bright);
		return handle != null;
	}

	private static void set(ChannelAccess.ChannelHandle handle, float gain, float bright) {
		handle.execute(channel -> {
			if (AL.getCapabilities().alGenFilters == 0) return;
			int source = ((SoundAccess.Source) channel).fgf$source();
			if (gain > 0.99f && bright > 0.99f) {
				AL10.alSourcei(source, EXTEfx.AL_DIRECT_FILTER, EXTEfx.AL_FILTER_NULL);
				return;
			}
			if (filter == 0 || !EXTEfx.alIsFilter(filter)) { // another sound device knows nothing of the old one
				filter = EXTEfx.alGenFilters();
				EXTEfx.alFilteri(filter, EXTEfx.AL_FILTER_TYPE, EXTEfx.AL_FILTER_LOWPASS);
			}
			EXTEfx.alFilterf(filter, EXTEfx.AL_LOWPASS_GAIN, Math.clamp(gain, 0, 1));
			EXTEfx.alFilterf(filter, EXTEfx.AL_LOWPASS_GAINHF, Math.clamp(bright, 0.001f, 1));
			AL10.alSourcei(source, EXTEfx.AL_DIRECT_FILTER, filter); // the source keeps a copy of the numbers
		});
	}

	/** Moves a loop that has begun to this second. done runs on the sound thread. */
	static void seek(SoundInstance s, float second, Runnable done) {
		var handle = playing().get(s);
		if (handle != null) handle.execute(channel -> {
			int source = ((SoundAccess.Source) channel).fgf$source();
			if (AL10.alGetSourcei(source, AL10.AL_BUFFER) == 0 || AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) != AL10.AL_PLAYING) return;
			AL10.alSourcef(source, AL11.AL_SEC_OFFSET, second);
			done.run();
		});
	}

	/** Rain, mobs and all the rest of the world, heard from inside a car. open: 1 = no car around the ear. */
	static void world(float open, Predicate<SoundInstance> ours) {
		boolean was = world < 0.99f;
		world += (open - world) * 0.3f;
		if (open > 0.99f && world > 0.98f) world = 1;
		if (!was && world >= 0.99f) return;
		playing().forEach((s, handle) -> {
			SoundSource kind = s.getSource();
			if (s.isRelative() || kind == SoundSource.MASTER || kind == SoundSource.MUSIC || kind == SoundSource.UI || kind == SoundSource.VOICE || ours.test(s)) return;
			set(handle, 0.45f + 0.55f * world, 0.10f + 0.90f * world * world);
		});
	}
}
