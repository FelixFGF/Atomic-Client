package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.fgf.hud.Chat;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.GuiMessageTag;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Time, counted repeats, mentions, longer history, motion and place of the chat. */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin implements Chat.Lines {
	@Shadow
	@Final
	private List<GuiMessage> allMessages;
	@Shadow
	@Final
	private List<GuiMessage.Line> trimmedMessages;
	@Shadow
	private int chatScrollbarPos;

	@Shadow
	private void refreshTrimmedMessages() {
	}

	@Shadow
	private int getLineHeight() {
		return 0;
	}

	@Shadow
	public abstract int getLinesPerPage();

	@ModifyVariable(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V", at = @At("HEAD"), argsOnly = true)
	private GuiMessageTag fgf$mention(GuiMessageTag tag, Component c) {
		return Chat.tag(c, tag);
	}

	@ModifyVariable(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V", at = @At("HEAD"), argsOnly = true)
	private Component fgf$decorate(Component c) {
		return Chat.decorate(dev.fgf.media.Gallery.shotLine(c), () -> {
			if (allMessages.isEmpty()) return;
			allMessages.removeFirst();
			refreshTrimmedMessages();
		});
	}

	@Inject(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V", at = @At("TAIL"))
	private void fgf$arrived(Component c, MessageSignature s, GuiMessageTag tag, CallbackInfo ci) {
		if (chatScrollbarPos > 0) return; // someone reads older messages, nothing may move
		for (int i = 0; i < trimmedMessages.size() && (i == 0 || !trimmedMessages.get(i).endOfEntry()); i++) Chat.arrived(trimmedMessages.get(i).content(), getLineHeight());
	}

	@ModifyConstant(method = {"addMessageToDisplayQueue", "addMessageToQueue"}, constant = @Constant(intValue = 100))
	private int fgf$history(int vanilla) {
		return Chat.self != null && Chat.self.on() ? Chat.self.history.i() : vanilla;
	}

	@WrapMethod(method = "render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/Font;IIIZZ)V")
	private void fgf$rise(GuiGraphics g, Font font, int ticks, int mx, int my, boolean focused, boolean insert, Operation<Void> original) {
		float up = Chat.shift();
		g.pose().pushMatrix();
		g.pose().translate(0, up);
		original.call(g, font, ticks, mx, my, focused, insert);
		g.pose().popMatrix();
	}

	/** Drawing and clicking both use this height, so a raised chat stays clickable. */
	@ModifyVariable(method = "render(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IIZ)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private int fgf$lift(int height) {
		return height - Chat.lift();
	}

	@Override
	public String fgf$at(double x, double y) {
		var mc = Minecraft.getInstance();
		double scale = mc.options.chatScale().get();
		int bottom = (int) Math.floor((mc.getWindow().getGuiScaledHeight() - Chat.lift() - 40) / scale);
		int row = (int) Math.floor((bottom - y / scale) / getLineHeight()), i = row + chatScrollbarPos;
		if (row < 0 || row >= getLinesPerPage() || i >= trimmedMessages.size() || x / scale > ChatComponent.getWidth(mc.options.chatWidth().get()) / scale + 8) return null;
		while (i > 0 && !trimmedMessages.get(i).endOfEntry()) i--; // lines are stored from the last to the first
		var parts = new java.util.ArrayDeque<String>();
		do {
			var b = new StringBuilder();
			trimmedMessages.get(i).content().accept((at, style, code) -> {
				b.appendCodePoint(code);
				return true;
			});
			parts.addFirst(b.toString().strip());
		} while (++i < trimmedMessages.size() && !trimmedMessages.get(i).endOfEntry());
		return String.join(" ", parts).replace("\uFFFC ", "").replace("\uFFFC", "");
	}

	@Override
	public boolean fgf$jump(String who, String words) {
		for (int i = 0; i < trimmedMessages.size();) {
			int end = i + 1;
			while (end < trimmedMessages.size() && !trimmedMessages.get(end).endOfEntry()) end++;
			var text = new StringBuilder();
			for (int k = end - 1; k >= i; k--) {
				var line = new StringBuilder();
				trimmedMessages.get(k).content().accept((at, style, code) -> {
					line.appendCodePoint(code);
					return true;
				});
				text.append(text.isEmpty() ? "" : " ").append(line.toString().strip());
			}
			if (Chat.written(text.toString(), who, words)) {
				chatScrollbarPos = Math.max(0, Math.min(i - getLinesPerPage() / 2, trimmedMessages.size() - getLinesPerPage()));
				for (int k = i; k < end; k++) Chat.point(trimmedMessages.get(k).content());
				return true;
			}
			i = end;
		}
		return false;
	}
}
