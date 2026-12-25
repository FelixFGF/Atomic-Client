package dev.fgf.mixin;

import com.mojang.authlib.minecraft.MinecraftProfileTextures;
import net.minecraft.client.resources.SkinManager;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

@Mixin(SkinManager.class)
public interface SkinManagerInvoker {
	@Invoker("registerTextures")
	CompletableFuture<PlayerSkin> fgf$register(UUID id, MinecraftProfileTextures textures);
}
