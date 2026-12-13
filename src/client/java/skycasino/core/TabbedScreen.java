package skycasino.core;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * A window with a row of tabs, where each tab's contents are a
 * {@link ScreenPanel} built straight into this screen.
 * <p>
 * Every tab button stays enabled. The selected one is shown by dimming the
 * others and underlining it, rather than by disabling it - a disabled vanilla
 * button greys its own label, which would make the tab you are looking at the
 * hardest one to read.
 */
public abstract class TabbedScreen extends Screen {
	protected static final int ACCENT = 0xFFF2C14E;
	protected static final int TEXT_DIM = 0xFF8A90A0;

	/** Dropped over unselected tabs so the active one reads as lit. */
	private static final int INACTIVE_DIM = 0x99101018;

	private static final int TAB_Y = 28;
	private static final int TAB_H = 20;
	private static final int TAB_GAP = 6;
	private static final int TAB_W = 104;

	/** First usable row, clear of the tabs and their underline. */
	protected static final int CONTENT_Y = TAB_Y + TAB_H + 12;

	@Nullable
	private final Screen parent;

	private int selected;

	private final List<int[]> tabBounds = new ArrayList<>();

	@Nullable
	private ScreenPanel panel;

	protected TabbedScreen(Component title, @Nullable Screen parent) {
		super(title);
		this.parent = parent;
	}

	/** Tab labels, left to right. */
	protected abstract String[] tabs();

	/** A fresh panel for the given tab. */
	protected abstract ScreenPanel panelFor(int index);

	@Override
	protected void init() {
		tabBounds.clear();

		String[] labels = tabs();
		int total = labels.length * TAB_W + (labels.length - 1) * TAB_GAP;
		int startX = (this.width - total) / 2;

		for (int i = 0; i < labels.length; i++) {
			int index = i;
			int x = startX + i * (TAB_W + TAB_GAP);

			add(Button.builder(Component.literal(labels[i]), button -> select(index))
					.bounds(x, TAB_Y, TAB_W, TAB_H).build());

			tabBounds.add(new int[] { x, TAB_W });
		}

		panel = panelFor(selected);
		panel.attach(this, CONTENT_Y);
		panel.build();
	}

	private void select(int index) {
		if (index == selected) {
			return;
		}

		if (panel != null) {
			panel.onClose();
		}

		selected = index;
		rebuild();
	}

	void rebuild() {
		clearWidgets();
		init();
	}

	// Accessors so panels can lay themselves out without subclassing Screen.

	public <T extends AbstractWidget> T add(T widget) {
		return addRenderableWidget(widget);
	}

	public Font font() {
		return this.font;
	}

	public int screenWidth() {
		return this.width;
	}

	public int screenHeight() {
		return this.height;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY,
			float delta) {
		super.extractRenderState(graphics, mouseX, mouseY, delta);

		int titleW = this.font.width(this.title);
		graphics.text(this.font, this.title, (this.width - titleW) / 2, 11, 0xFFFFFFFF);

		// Drawn after the widgets so it sits over the buttons themselves.
		for (int i = 0; i < tabBounds.size(); i++) {
			int[] bounds = tabBounds.get(i);

			if (i == selected) {
				graphics.fill(bounds[0], TAB_Y + TAB_H, bounds[0] + bounds[1], TAB_Y + TAB_H + 2,
						ACCENT);
			} else {
				graphics.fill(bounds[0], TAB_Y, bounds[0] + bounds[1], TAB_Y + TAB_H, INACTIVE_DIM);
			}
		}

		if (panel != null) {
			panel.render(graphics);
		}
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		if (panel != null && panel.mouseScrolled(vertical)) {
			return true;
		}

		return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
	}

	@Override
	public void onClose() {
		if (panel != null) {
			panel.onClose();
		}

		Minecraft.getInstance().gui.setScreen(parent);
	}
}
