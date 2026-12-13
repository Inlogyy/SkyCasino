package skycasino.core;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;

/**
 * The contents of one tab.
 * <p>
 * A panel is not a screen: it builds its widgets into the host and draws into
 * the host's content area. That is what lets the settings and statistics for
 * both halves live inside one tabbed window instead of being separate screens
 * you have to navigate to.
 */
public abstract class ScreenPanel {
	protected TabbedScreen host;
	protected Font font;

	/** Full screen width; panels are free to centre themselves in it. */
	protected int width;

	protected int height;

	/** First usable y, below the tab row. */
	protected int top;

	final void attach(TabbedScreen host, int top) {
		this.host = host;
		this.font = host.font();
		this.width = host.screenWidth();
		this.height = host.screenHeight();
		this.top = top;
	}

	/** Adds this panel's widgets to the host. */
	public abstract void build();

	/** Draws anything that is not a widget. */
	public void render(GuiGraphicsExtractor graphics) {
	}

	/** Saves whatever this panel owns. Called when the tab or window changes. */
	public void onClose() {
	}

	public boolean mouseScrolled(double vertical) {
		return false;
	}

	protected <T extends AbstractWidget> T add(T widget) {
		return host.add(widget);
	}

	protected void rebuild() {
		host.rebuild();
	}

	protected static Minecraft client() {
		return Minecraft.getInstance();
	}

	protected void centred(GuiGraphicsExtractor g, String text, int y, int colour) {
		g.text(font, text, (width - font.width(text)) / 2, y, colour);
	}
}
