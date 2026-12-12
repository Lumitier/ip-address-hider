package com.lumitier.ipaddresshider.mixin;

import com.lumitier.ipaddresshider.client.LeakGuard;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.text.Text;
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
@Mixin(ChatHud.class)
public class ChatHudMixin {

	@ModifyVariable(
		method = "addMessage(Lnet/minecraft/text/Text;Lnet/minecraft/network/message/MessageSignatureData;Lnet/minecraft/client/gui/hud/MessageIndicator;)V",
		at = @At("HEAD"),
		argsOnly = true
	)
	private Text ipaddresshider$mask(Text message) {
		return LeakGuard.mask(message);
	}
}
