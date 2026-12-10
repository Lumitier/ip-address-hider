package com.lumitier.ipaddresshider.client;

import com.lumitier.ipaddresshider.IpAddressHider;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.DisconnectedScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.ServerList;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;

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
 *    besuchte Server selbst verdeckt ist. Sonst wuerde jede Zahlenfolge
 *    im Chat zu Sternchen, ohne dass etwas zu schuetzen waere.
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

	private LeakGuard() {}

	public static void init() {
		// Die Serverliste einmal beim Start, danach bei jedem Oeffnen des
		// Mehrspieler-Bildschirms - dort wird sie ja auch bearbeitet.
		ClientTickEvents.END_CLIENT_TICK.register(LeakGuard::tick);
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (screen instanceof MultiplayerScreen) {
				reload(client);
			} else if (screen instanceof DisconnectedScreen) {
				maskWidgets(screen);
			}
		});
	}

	private static boolean loaded;

	private static void tick(MinecraftClient client) {
		if (!loaded) {
			loaded = true;
			reload(client);
		}
		ServerInfo e = client.getCurrentServerEntry();
		if (e != null && e.address != null) {
			last = e.address;
		}
	}

	private static void reload(MinecraftClient client) {
		try {
			ServerList list = new ServerList(client);
			list.loadFile();
			List<String> out = new ArrayList<>();
			for (int i = 0; i < list.size(); i++) {
				String a = list.get(i).address;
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
	private static void maskWidgets(net.minecraft.client.gui.screen.Screen screen) {
		if (!IpAddressHider.maskMessages()) {
			return;
		}
		for (ClickableWidget w : Screens.getButtons(screen)) {
			Text m = w.getMessage();
			Text masked = mask(m);
			if (masked != m) {
				w.setMessage(masked);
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
	public static Text mask(Text text) {
		if (text == null || !IpAddressHider.maskMessages()) {
			return text;
		}
		String plain = text.getString();
		if (mask(plain) == plain) {
			return text;
		}
		MutableText out = Text.empty();
		text.visit((style, part) -> {
			out.append(Text.literal(mask(part)).setStyle(style));
			return Optional.empty();
		}, net.minecraft.text.Style.EMPTY);
		return out;
	}

	private static String stars() {
		// Kuerzer als in den Feldern: Im Chat soll die Zeile lesbar bleiben.
		return Mask.stars(7 + (int) (Math.random() * 8));
	}
}
