package com.lumitier.ipaddresshider.client;

import com.lumitier.ipaddresshider.IpAddressHider;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Einstellungen dieser Mod.
 *
 * WARUM KEIN YACL:
 * Diese Mod hat zwei Schalter. YACL waere eine knapp megabytegrosse
 * Abhaengigkeit, die jeder mitinstallieren muesste, der nur seine IP
 * verdecken will - fuer einen Bildschirm, der aus drei Knoepfen
 * besteht. Die anderen Mods der Reihe benutzen YACL, weil sie
 * zwanzig Optionen haben; hier waere es Ballast.
 *
 * Erreichbar ueber Mod Menu. Ohne Mod Menu laesst sich der
 * Streamer-Modus in config/ipaddresshider.json von Hand setzen.
 */
public final class SettingsScreen extends Screen {

	private static final int WIDTH = 220;
	private static final int ROW_H = 20;
	private static final int GAP = 8;

	private final Screen parent;

	public SettingsScreen(Screen parent) {
		super(Component.translatable("ipaddresshider.settings.title"));
		this.parent = parent;
	}

	/** Weiss, deckend. Textfarben sind ARGB - ohne 0xFF waere es unsichtbar. */
	private static final int WHITE = 0xFFFFFFFF;
	private static final int GREY = 0xFFA0A0A0;
	private static final int PURPLE = 0xFFB98CFF;

	/** Zuletzt gesehener Twitch-Zustand - aendert er sich, wird neu aufgebaut. */
	private int seenVersion = -1;

	/** Zeilen, die render() zeichnet. y < 0 heisst: keine. */
	private Component statusLine;
	private int statusY = -1;
	private String codeLine;
	private int codeY = -1;

	@Override
	protected void init() {
		this.seenVersion = TwitchLink.version();
		this.statusLine = null;
		this.statusY = -1;
		this.codeLine = null;
		this.codeY = -1;

		int x = this.width / 2 - WIDTH / 2;
		int y = this.height / 4 + 24;

		// Zeigt NUR den von Hand gesetzten Schalter. Dass Twitch den Modus
		// gerade zusaetzlich einschaltet, steht darunter in der Statuszeile
		// - sonst wuerde dieser Knopf "an" zeigen und beim Klick scheinbar
		// nichts tun.
		addRenderableWidget(CycleButton.onOffBuilder(
				IpAddressHider.manualStreamerMode())
			.withTooltip(value -> Tooltip.create(
				Component.translatable("ipaddresshider.option.streamer_mode.desc")))
			.create(x, y, WIDTH, ROW_H,
				Component.translatable("ipaddresshider.option.streamer_mode"),
				(button, value) -> IpAddressHider.setStreamerMode(value)));

		y += ROW_H + GAP;

		// Nur sinnvoll mit verbundenem Twitch - ohne ist er ausgegraut, und
		// der Tooltip sagt warum.
		boolean connected = TwitchLink.state() == TwitchLink.State.CONNECTED;
		CycleButton<Boolean> onlyLive = CycleButton.onOffBuilder(
				IpAddressHider.streamerOnlyWhileLive())
			.withTooltip(value -> Tooltip.create(Component.translatable(connected
				? "ipaddresshider.option.only_live.desc"
				: "ipaddresshider.option.only_live.needs_twitch")))
			.create(x, y, WIDTH, ROW_H,
				Component.translatable("ipaddresshider.option.only_live"),
				(button, value) -> IpAddressHider.setStreamerOnlyWhileLive(value));
		onlyLive.active = connected;
		addRenderableWidget(onlyLive);

		y += ROW_H + GAP;

		addRenderableWidget(CycleButton.onOffBuilder(
				IpAddressHider.maskMessages())
			.withTooltip(value -> Tooltip.create(
				Component.translatable("ipaddresshider.option.mask_messages.desc")))
			.create(x, y, WIDTH, ROW_H,
				Component.translatable("ipaddresshider.option.mask_messages"),
				(button, value) -> IpAddressHider.setMaskMessages(value)));

		y += ROW_H + GAP;

		switch (TwitchLink.state()) {
			case DISCONNECTED, FAILED -> {
				this.statusLine = Component.translatable(TwitchLink.state() == TwitchLink.State.FAILED
					? "ipaddresshider.twitch.failed"
					: "ipaddresshider.twitch.not_connected");
				this.statusY = y;
				y += 12;
				addRenderableWidget(Button.builder(
						Component.translatable("ipaddresshider.option.twitch"),
						b -> TwitchLink.connect())
					.bounds(x, y, WIDTH, ROW_H)
					.tooltip(Tooltip.create(Component.translatable("ipaddresshider.option.twitch.desc")))
					.build());
				y += ROW_H;
			}
			case REQUESTING -> {
				Button wait = Button.builder(
						Component.translatable("ipaddresshider.twitch.requesting"), b -> {})
					.bounds(x, y, WIDTH, ROW_H).build();
				wait.active = false;
				addRenderableWidget(wait);
				y += ROW_H;
			}
			case WAITING_FOR_USER -> {
				this.statusLine = Component.translatable("ipaddresshider.twitch.enter_code");
				this.statusY = y;
				y += 12;
				this.codeLine = TwitchLink.userCode();
				this.codeY = y;
				y += 14;
				int half = (WIDTH - GAP) / 2;
				addRenderableWidget(Button.builder(
						Component.translatable("ipaddresshider.twitch.open"),
						b -> com.mojang.blaze3d.Blaze3D.openUri(java.net.URI.create("https://www.twitch.tv/activate")))
					.bounds(x, y, half, ROW_H).build());
				addRenderableWidget(Button.builder(
						Component.translatable("ipaddresshider.twitch.copy"),
						b -> {
							String code = TwitchLink.userCode();
							if (code != null && this.minecraft != null) {
								this.minecraft.keyboardHandler.setClipboard(code);
							}
						})
					.bounds(x + half + GAP, y, half, ROW_H).build());
				y += ROW_H + GAP;
				addRenderableWidget(Button.builder(
						net.minecraft.network.chat.CommonComponents.GUI_CANCEL,
						b -> TwitchLink.disconnect())
					.bounds(x, y, WIDTH, ROW_H).build());
				y += ROW_H;
			}
			case CONNECTED -> {
				this.statusLine = Component.translatable(TwitchLink.live()
						? "ipaddresshider.twitch.connected_live"
						: "ipaddresshider.twitch.connected_offline",
					TwitchLink.login() == null ? "?" : TwitchLink.login());
				this.statusY = y;
				y += 12;
				addRenderableWidget(Button.builder(
						Component.translatable("ipaddresshider.twitch.disconnect"),
						b -> TwitchLink.disconnect())
					.bounds(x, y, WIDTH, ROW_H).build());
				y += ROW_H;
			}
		}

		y += GAP * 2;

		addRenderableWidget(Button.builder(net.minecraft.network.chat.CommonComponents.GUI_DONE,
				b -> onClose())
			.bounds(x, y, WIDTH, ROW_H)
			.build());
	}

	/**
	 * Die Anmeldung laeuft im Hintergrund. Aendert sich dort etwas - Code
	 * da, verbunden, live -, wird der Bildschirm neu aufgebaut. Abgefragt
	 * wird eine Zahl pro Tick, sonst nichts.
	 */
	@Override
	public void tick() {
		super.tick();
		if (TwitchLink.version() != this.seenVersion) {
			rebuildWidgets();
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
		super.extractRenderState(ctx, mouseX, mouseY, delta);
		int cx = this.width / 2;
		ctx.centeredText(this.font, this.title,
			cx, this.height / 4, WHITE);
		if (this.statusLine != null && this.statusY >= 0) {
			ctx.centeredText(this.font, this.statusLine,
				cx, this.statusY, GREY);
		}
		if (this.codeLine != null && this.codeY >= 0) {
			ctx.centeredText(this.font, Component.literal(this.codeLine),
				cx, this.codeY, PURPLE);
		}
	}

	@Override
	public void onClose() {
		if (this.minecraft != null) {
			this.minecraft.gui.setScreen(this.parent);
		}
	}
}
