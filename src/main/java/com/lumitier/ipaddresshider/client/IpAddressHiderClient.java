package com.lumitier.ipaddresshider.client;

import com.lumitier.ipaddresshider.IpAddressHider;

/**
 * Einstieg auf Client-Seite.
 *
 * Tut genau eine Sache: die Liste der verdeckten Adressen laden. Alles
 * Weitere passiert im Mixin, wenn der Bildschirm zum Bearbeiten eines
 * Servers aufgeht.
 */
@net.neoforged.fml.common.Mod(value = "ipaddresshider", dist = net.neoforged.api.distmarker.Dist.CLIENT)
public final class IpAddressHiderClient {

	public IpAddressHiderClient(net.neoforged.bus.api.IEventBus modBus, net.neoforged.fml.ModContainer container) {
		container.registerExtensionPoint(net.neoforged.neoforge.client.gui.IConfigScreenFactory.class,
			(net.neoforged.neoforge.client.gui.IConfigScreenFactory) (mod, parent) -> com.lumitier.ipaddresshider.client.ModMenuIntegration.create(parent));

		IpAddressHider.load();
		// Laedt einen gespeicherten Twitch-Login, falls vorhanden. Ohne
		// Login passiert hier nichts und es geht keine Anfrage raus.
		TwitchLink.start();
		// Adressen in Fehlermeldungen und im Chat.
		LeakGuard.init();
		// Eintrag im LumiLib-Hub - nur wenn LumiLib installiert ist. Der
		// Verweis steckt in einer eigenen Klasse, damit LumiLibs Klassen
		// ohne LumiLib nie geladen werden.
		if (com.lumitier.lumilib.Platform.isModLoaded("lumilib")) {
			try {
				LumiLibCompat.register();
			} catch (Throwable t) {
				IpAddressHider.LOGGER.warn("[IP Address Hider] Could not register with LumiLib.", t);
			}
		}
		IpAddressHider.LOGGER.info("[IP Address Hider] Client init done. "
			+ IpAddressHider.cfg.hidden.size() + " hidden address(es).");
	}
}
