package skycasino.dice.config;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import skycasino.dice.detect.DiceType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Editor for the party-chat announce messages.
 * <p>
 * Kept on its own screen rather than crammed into the settings list, which is
 * already full. Each template gets a field and a live preview of exactly what
 * would be sent, so there is no guessing at what the placeholders expand to.
 */
public class AnnounceScreen extends Screen {
	private static final int PANEL_W = 340;
	private static final int MARGIN = 16;
	private static final int FIELD_H = 20;
	private static final int BLOCK_H = 46;

	private static final int TITLE_Y = 9;
	private static final int WARNING_Y = 24;
	private static final int FIRST_BLOCK_Y = 50;
	private static final int FOOTER_H = 34;

	private static final int PANEL_BG = 0xD0101018;
	private static final int PANEL_EDGE = 0xFFF2C14E;
	private static final int TEXT = 0xFFE8E2D2;
	private static final int TEXT_DIM = 0xFF8A90A0;
	private static final int PREVIEW = 0xFF7EE08C;
	private static final int WARNING = 0xFFFFC46B;

	@Nullable
	private final Screen parent;

	private final List<TemplateField> fields = new ArrayList<>();

	/** One editable template plus the label and preview drawn around it. */
	private static final class TemplateField {
		private final String label;
		private final DiceType type;
		private final boolean dye;
		private EditBox box;
		private int y;

		TemplateField(String label, DiceType type, boolean dye) {
			this.label = label;
			this.type = type;
			this.dye = dye;
		}
	}

	public AnnounceScreen(@Nullable Screen parent) {
		super(Component.literal("Announce Messages"));
		this.parent = parent;

		fields.add(new TemplateField("Archfiend jackpot (6)", DiceType.ARCHFIEND, false));
		fields.add(new TemplateField("High Class jackpot (6)", DiceType.HIGH_CLASS_ARCHFIEND,
				false));
		fields.add(new TemplateField("Archfiend Dye (7)", DiceType.ARCHFIEND, true));
	}

	@Override
	protected void init() {
		DiceConfig config = ConfigManager.get();
		int left = panelLeft();
		int top = panelTop();

		for (int i = 0; i < fields.size(); i++) {
			TemplateField field = fields.get(i);
			field.y = top + FIRST_BLOCK_Y + i * BLOCK_H;

			EditBox box = new EditBox(this.font, left + MARGIN, field.y + 10,
					PANEL_W - MARGIN * 2, FIELD_H, Component.literal(field.label));
			box.setMaxLength(180);
			box.setValue(templateOf(config, field));
			box.setResponder(value -> applyTemplate(config, field, value));

			field.box = box;
			addRenderableWidget(box);
		}

		int footerY = top + panelHeight() - FOOTER_H + 6;

		addRenderableWidget(Button.builder(Component.literal("Reset to defaults"),
				button -> resetDefaults()).bounds(left + MARGIN, footerY, 130, 20).build());

		addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
				.bounds(left + PANEL_W - MARGIN - 96, footerY, 96, 20).build());
	}

	private static String templateOf(DiceConfig config, TemplateField field) {
		if (field.dye) {
			return config.announceDye;
		}

		return field.type == DiceType.HIGH_CLASS_ARCHFIEND
				? config.announceHighClassJackpot
				: config.announceArchfiendJackpot;
	}

	private static void applyTemplate(DiceConfig config, TemplateField field, String value) {
		if (field.dye) {
			config.announceDye = value;
		} else if (field.type == DiceType.HIGH_CLASS_ARCHFIEND) {
			config.announceHighClassJackpot = value;
		} else {
			config.announceArchfiendJackpot = value;
		}
	}

	private void resetDefaults() {
		DiceConfig defaults = new DiceConfig();
		DiceConfig config = ConfigManager.get();

		config.announceArchfiendJackpot = defaults.announceArchfiendJackpot;
		config.announceHighClassJackpot = defaults.announceHighClassJackpot;
		config.announceDye = defaults.announceDye;

		for (TemplateField field : fields) {
			field.box.setValue(templateOf(config, field));
		}
	}

	/**
	 * Expands the placeholders the same way the announcer does, so the preview
	 * is what would actually be sent.
	 */
	private String preview(TemplateField field) {
		String template = templateOf(ConfigManager.get(), field);
		long payout = field.dye ? 0 : field.type.coinPayout();

		String filled = template
				.replace("{coins}", String.format("%,d", payout))
				.replace("{dice}", field.type.displayName())
				.replace("{face}", field.dye ? "7" : "6");

		return "/pc " + filled;
	}

	private int panelHeight() {
		return FIRST_BLOCK_Y + fields.size() * BLOCK_H + FOOTER_H;
	}

	private int panelLeft() {
		return (this.width - PANEL_W) / 2;
	}

	private int panelTop() {
		return Math.max(6, (this.height - panelHeight()) / 2);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY,
			float delta) {
		super.extractRenderState(graphics, mouseX, mouseY, delta);

		int left = panelLeft();
		int top = panelTop();
		int height = panelHeight();

		graphics.fill(left, top, left + PANEL_W, top + height, PANEL_BG);
		graphics.fill(left, top, left + PANEL_W, top + 1, PANEL_EDGE);
		graphics.fill(left, top + height - 1, left + PANEL_W, top + height, PANEL_EDGE);

		centred(graphics, this.title.getString(), left, top + TITLE_Y, 0xFFFFFFFF);
		centred(graphics, "Placeholders: {coins}  {dice}  {face}", left, top + WARNING_Y, TEXT_DIM);

		String state = ConfigManager.get().announceEnabled
				? "Announcing is ON - these are sent to party chat, max one a minute."
				: "Announcing is OFF - nothing is sent.";
		centred(graphics, state, left, top + WARNING_Y + 11,
				ConfigManager.get().announceEnabled ? WARNING : TEXT_DIM);

		for (TemplateField field : fields) {
			graphics.text(this.font, field.label, left + MARGIN, field.y, TEXT);
			graphics.text(this.font, trimToWidth(preview(field)), left + MARGIN,
					field.y + 10 + FIELD_H + 3, PREVIEW);
		}
	}

	/** Keeps a long preview inside the panel instead of running off the edge. */
	private String trimToWidth(String text) {
		int limit = PANEL_W - MARGIN * 2;

		if (this.font.width(text) <= limit) {
			return text;
		}

		String trimmed = text;

		while (trimmed.length() > 1 && this.font.width(trimmed + "...") > limit) {
			trimmed = trimmed.substring(0, trimmed.length() - 1);
		}

		return trimmed + "...";
	}

	private void centred(GuiGraphicsExtractor g, String text, int left, int y, int colour) {
		g.text(this.font, text, left + (PANEL_W - this.font.width(text)) / 2, y, colour);
	}

	@Override
	public void onClose() {
		ConfigManager.get().sanitise();
		ConfigManager.save();
		Minecraft.getInstance().gui.setScreen(parent);
	}
}
