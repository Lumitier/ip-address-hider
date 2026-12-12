package com.lumitier.ipaddresshider.mixin;

import com.lumitier.ipaddresshider.client.LeakGuard;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Adressen im Chat verdecken, bevor die Zeile gespeichert wird.
 *
 * Am Eingang von addMessage: Alle Wege in den Chat (Server, Befehle,
 * Systemmeldungen) laufen hier durch. Der Verlauf enthaelt danach nur
 * noch die verdeckte Fassung - auch beim Hochscrollen taucht nichts auf.
 */
@Mixin(ChatComponent.class)
public class ChatHudMixin {

	@ModifyVariable(
		method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V",
		at = @At("HEAD"),
		argsOnly = true
	)
	private Component ipaddresshider$mask(Component message) {
		return LeakGuard.mask(message);
	}
}
