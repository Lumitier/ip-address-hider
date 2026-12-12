package com.lumitier.ipaddresshider.client;

import com.lumitier.ipaddresshider.IpAddressHider;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Verdeckt Adressen dort, wo Minecraft sie von selbst ausschreibt:
 * in Fehlermeldungen beim Verbinden und im Chat.
 *
 * Der klassische Leak im Stream: Der Server ist offline, und der
 * Fehlerbildschirm schreibt "Connection refused: play.example.net/1.2.3.4:25565"
 * - Adresse UND aufgeloeste IP, gross in der Mitte. Das Schloss im
 * Server-Bildschirm hilft da nicht mehr.
 *
 * Was verdeckt wird:
 *  - jede verdeckte Adresse aus der Serverliste (im Streamer-Modus alle),
 *    mit und ohne Port;
 *  - nackte IPv4-Adressen, aber nur im Streamer-Modus oder wenn der zuletzt
 *    besuchte Server selbst verdeckt ist.
 *
 * Die Haken (Tick, Bildschirm geoeffnet) haengen am Loader und stehen in
 * init(); der Rest ist fuer Fabric und NeoForge gleich.
 */
public final class LeakGuard {

	/**
	 * Vier Zahlengruppen, optional mit Port. Nicht mitten in Versionsnummern
	 * wie v1.21.11.2, aber auch am Satzende ("... 1.2.3.4.").
	 */
	private static final Pattern IPV4 = Pattern.compile(
		"(?<![\\w.])(?:\\d{1,3}\\.){3}\\d{1,3}(?::\\d{1,5})?(?!\\d|\\.\\d)");

	/** Adressen der Serverliste, klein geschrieben. Wird beim Oeffnen der Liste neu gelesen. */
	private static volatile List<String> listed = List.of();

	/** Der zuletzt besuchte oder angewaehlte Server. */
	private static volatile String last;

	private static boolean loaded;

	private LeakGuard() {}

	public static void init() {
		// NeoForge-Haken: einmal pro Tick und nach jedem Bildschirm-Aufbau.
		net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
			(net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> tick(Minecraft.getInstance()));
		net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
			(net.neoforged.neoforge.client.event.ScreenEvent.Init.Post e) ->
				screenOpened(Minecraft.getInstance(), e.getScreen(), e.getListenersList()));
	}

	static void tick(Minecraft client) {
		if (!loaded) {
			loaded = true;
			reload(client);
		}
		ServerData e = client.getCurrentServer();
		if (e != null && e.ip != null) {
			last = e.ip;
		}
	}

	static void screenOpened(Minecraft client, Screen screen, List<? extends GuiEventListener> children) {
		if (screen instanceof JoinMultiplayerScreen) {
			reload(client);
		} else if (screen instanceof DisconnectedScreen) {
			maskWidgets(children);
		}
	}

	private static void reload(Minecraft client) {
		try {
			ServerList list = new ServerList(client);
			list.load();
			List<String> out = new ArrayList<>();
			for (int i = 0; i < list.size(); i++) {
				String a = list.get(i).ip;
				if (a != null && !a.isBlank()) {
					out.add(a.trim().toLowerCase(Locale.ROOT));
				}
			}
			listed = List.copyOf(out);
		} catch (Throwable t) {
			IpAddressHider.LOGGER.warn("[IP Address Hider] Could not read the server list.", t);
		}
	}

	/** Texte auf dem Fehlerbildschirm verdecken. Die Widgets stehen erst nach init() fest. */
	private static void maskWidgets(List<? extends GuiEventListener> children) {
		if (!IpAddressHider.maskMessages()) {
			return;
		}
		for (GuiEventListener l : children) {
			if (l instanceof AbstractWidget w) {
				Component m = w.getMessage();
				Component masked = mask(m);
				if (masked != m) {
					w.setMessage(masked);
				}
			}
		}
	}

	/** Die Zeichenketten, die gerade geschuetzt werden muessen - mit und ohne Port. */
	private static List<String> secrets() {
		boolean all = IpAddressHider.streamerMode();
		List<String> out = new ArrayList<>();
		for (String a : listed) {
			if (all || IpAddressHider.isMarked(a)) {
				add(out, a);
			}
		}
		String l = last;
		if (l != null && IpAddressHider.isHidden(l)) {
			add(out, l.trim().toLowerCase(Locale.ROOT));
		}
		// Laengste zuerst: "mc.example.net:25565" vor "mc.example.net".
		out.sort((x, y) -> y.length() - x.length());
		return out;
	}

	private static void add(List<String> out, String a) {
		if (a.length() >= 3 && !out.contains(a)) {
			out.add(a);
		}
		int colon = a.lastIndexOf(':');
		if (colon > 0 && a.indexOf(':') == colon) {
			String host = a.substring(0, colon);
			if (host.length() >= 3 && !out.contains(host)) {
				out.add(host);
			}
		}
	}

	private static boolean maskIps() {
		String l = last;
		return IpAddressHider.streamerMode() || (l != null && IpAddressHider.isMarked(l));
	}

	/** Eine Zeichenkette verdecken. Gibt dieselbe Instanz zurueck, wenn nichts zu tun war. */
	public static String mask(String s) {
		if (s == null || s.isEmpty() || !IpAddressHider.maskMessages()) {
			return s;
		}
		String out = s;
		String lower = s.toLowerCase(Locale.ROOT);
		for (String secret : secrets()) {
			int i = lower.indexOf(secret);
			if (i < 0) {
				continue;
			}
			StringBuilder b = new StringBuilder();
			int from = 0;
			while (i >= 0) {
				b.append(out, from, i).append(stars());
				from = i + secret.length();
				i = lower.indexOf(secret, from);
			}
			b.append(out.substring(from));
			out = b.toString();
			lower = out.toLowerCase(Locale.ROOT);
		}
		if (maskIps()) {
			Matcher m = IPV4.matcher(out);
			if (m.find()) {
				StringBuilder b = new StringBuilder();
				do {
					m.appendReplacement(b, stars());
				} while (m.find());
				m.appendTail(b);
				out = b.toString();
			}
		}
		return out.equals(s) ? s : out;
	}

	/**
	 * Einen Text verdecken, Farben und Stil bleiben. Gibt denselben Text
	 * zurueck, wenn nichts darin steht - dann wird auch nichts umgebaut.
	 */
	public static Component mask(Component text) {
		if (text == null || !IpAddressHider.maskMessages()) {
			return text;
		}
		String plain = text.getString();
		if (mask(plain) == plain) {
			return text;
		}
		MutableComponent out = Component.empty();
		text.visit((style, part) -> {
			out.append(Component.literal(mask(part)).setStyle(style));
			return Optional.empty();
		}, Style.EMPTY);
		return out;
	}

	private static String stars() {
		// Kuerzer als in den Feldern: Im Chat soll die Zeile lesbar bleiben.
		return Mask.stars(7 + (int) (Math.random() * 8));
	}
}
