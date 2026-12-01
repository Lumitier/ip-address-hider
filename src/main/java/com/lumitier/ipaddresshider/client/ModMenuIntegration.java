package com.lumitier.ipaddresshider.client;



/**
 * NeoForge: Mod Menu gibt es hier nicht. Der Bildschirm, den Mod Menu auf
 * Fabric oeffnet, kommt hier ueber "Konfigurieren" in NeoForges Mod-Liste.
 */
public final class ModMenuIntegration {

	private ModMenuIntegration() {}

	public static net.minecraft.client.gui.screens.Screen create(net.minecraft.client.gui.screens.Screen parent) {
		java.util.function.UnaryOperator<net.minecraft.client.gui.screens.Screen> f = SettingsScreen::new;
		return f.apply(parent);
	}
}
