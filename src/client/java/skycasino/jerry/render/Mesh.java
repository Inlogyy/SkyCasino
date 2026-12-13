package skycasino.jerry.render;

import java.util.Arrays;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.jspecify.annotations.Nullable;

/**
 * A batch of coloured quads submitted to the GUI as one element (vanilla GUI pipeline, QUADS, position + colour).
 * Triangles are emitted as quads with a repeated vertex. Coordinates are absolute GUI coordinates; angles are screen
 * degrees clockwise from the top.
 */
public final class Mesh implements GuiElementRenderState {
	private static final Matrix3x2fc IDENTITY = new Matrix3x2f();

	private float[] xy = new float[256];
	private int[] colors = new int[128];
	private int vertices;
	private float minX = Float.MAX_VALUE;
	private float minY = Float.MAX_VALUE;
	private float maxX = -Float.MAX_VALUE;
	private float maxY = -Float.MAX_VALUE;

	public void submit(GuiGraphicsExtractor graphics) {
		if (vertices > 0) {
			graphics.guiRenderState.addGuiElement(this);
		}
	}

	private void vertex(float x, float y, int color) {
		if (vertices == colors.length) {
			colors = Arrays.copyOf(colors, colors.length * 2);
			xy = Arrays.copyOf(xy, xy.length * 2);
		}
		xy[vertices * 2] = x;
		xy[vertices * 2 + 1] = y;
		colors[vertices] = color;
		vertices++;
		minX = Math.min(minX, x);
		minY = Math.min(minY, y);
		maxX = Math.max(maxX, x);
		maxY = Math.max(maxY, y);
	}

	/**
	 * Adds a quad in any winding. The GUI pipeline culls back faces, so quads whose signed area is positive (the
	 * opposite winding to vanilla's fills) are emitted in reverse order.
	 */
	public void quad(float x1, float y1, int c1, float x2, float y2, int c2, float x3, float y3, int c3, float x4, float y4, int c4) {
		float area = (x1 * y2 - x2 * y1) + (x2 * y3 - x3 * y2) + (x3 * y4 - x4 * y3) + (x4 * y1 - x1 * y4);
		if (area > 0) {
			vertex(x1, y1, c1);
			vertex(x4, y4, c4);
			vertex(x3, y3, c3);
			vertex(x2, y2, c2);
		} else {
			vertex(x1, y1, c1);
			vertex(x2, y2, c2);
			vertex(x3, y3, c3);
			vertex(x4, y4, c4);
		}
	}

	public void triangle(float x1, float y1, int c1, float x2, float y2, int c2, float x3, float y3, int c3) {
		quad(x1, y1, c1, x2, y2, c2, x3, y3, c3, x3, y3, c3);
	}

	public void rect(float x0, float y0, float x1, float y1, int color) {
		quad(x0, y0, color, x0, y1, color, x1, y1, color, x1, y0, color);
	}

	public void verticalGradient(float x0, float y0, float x1, float y1, int top, int bottom) {
		quad(x0, y0, top, x0, y1, bottom, x1, y1, bottom, x1, y0, top);
	}

	/** Rectangle outline of the given thickness (drawn inside the rectangle). */
	public void frame(float x0, float y0, float x1, float y1, float t, int color) {
		rect(x0, y0, x1, y0 + t, color);
		rect(x0, y1 - t, x1, y1, color);
		rect(x0, y0 + t, x0 + t, y1 - t, color);
		rect(x1 - t, y0 + t, x1, y1 - t, color);
	}

	/**
	 * Part of a ring between radii r0 and r1 and screen angles a0..a1 (degrees clockwise from the top), with separate
	 * colours at the inner and outer edge.
	 */
	public void arc(float cx, float cy, float r0, float r1, double a0, double a1, int inner, int outer) {
		if (a1 <= a0) {
			return;
		}
		int steps = Math.max(1, (int) Math.ceil((a1 - a0) / 2.0));
		double step = (a1 - a0) / steps;
		for (int i = 0; i < steps; i++) {
			double s = Math.toRadians(a0 + i * step);
			double e = Math.toRadians(a0 + (i + 1) * step);
			float sx = (float) Math.sin(s);
			float sy = (float) -Math.cos(s);
			float ex = (float) Math.sin(e);
			float ey = (float) -Math.cos(e);
			quad(cx + sx * r0, cy + sy * r0, inner,
					cx + sx * r1, cy + sy * r1, outer,
					cx + ex * r1, cy + ey * r1, outer,
					cx + ex * r0, cy + ey * r0, inner);
		}
	}

	public void ring(float cx, float cy, float r0, float r1, int inner, int outer) {
		arc(cx, cy, r0, r1, 0, 360, inner, outer);
	}

	public void disc(float cx, float cy, float r, int center, int edge) {
		arc(cx, cy, 0, r, 0, 360, center, edge);
	}

	/** A straight band from (x1,y1) to (x2,y2). */
	public void line(float x1, float y1, float x2, float y2, float width, int color) {
		float dx = x2 - x1;
		float dy = y2 - y1;
		float len = (float) Math.sqrt(dx * dx + dy * dy);
		if (len < 1e-4f) {
			return;
		}
		float nx = -dy / len * width / 2;
		float ny = dx / len * width / 2;
		quad(x1 + nx, y1 + ny, color, x1 - nx, y1 - ny, color, x2 - nx, y2 - ny, color, x2 + nx, y2 + ny, color);
	}

	/** A small rotated square (confetti / sparkle). */
	public void diamond(float cx, float cy, float halfW, float halfH, double rotationDeg, int color) {
		double r = Math.toRadians(rotationDeg);
		float c = (float) Math.cos(r);
		float s = (float) Math.sin(r);
		quad(cx + (-halfW * c - -halfH * s), cy + (-halfW * s + -halfH * c), color,
				cx + (-halfW * c - halfH * s), cy + (-halfW * s + halfH * c), color,
				cx + (halfW * c - halfH * s), cy + (halfW * s + halfH * c), color,
				cx + (halfW * c - -halfH * s), cy + (halfW * s + -halfH * c), color);
	}

	public static float px(float cx, float r, double angleDeg) {
		return cx + r * (float) Math.sin(Math.toRadians(angleDeg));
	}

	public static float py(float cy, float r, double angleDeg) {
		return cy - r * (float) Math.cos(Math.toRadians(angleDeg));
	}

	// ------------------------------------------------------------------ GuiElementRenderState

	@Override
	public void buildVertices(VertexConsumer consumer) {
		for (int i = 0; i < vertices; i++) {
			consumer.addVertexWith2DPose(IDENTITY, xy[i * 2], xy[i * 2 + 1]).setColor(colors[i]);
		}
	}

	@Override
	public RenderPipeline pipeline() {
		return RenderPipelines.GUI;
	}

	@Override
	public TextureSetup textureSetup() {
		return TextureSetup.noTexture();
	}

	@Override
	public @Nullable ScreenRectangle scissorArea() {
		return null;
	}

	@Override
	public @Nullable ScreenRectangle bounds() {
		if (vertices == 0) {
			return null;
		}
		int x0 = (int) Math.floor(minX);
		int y0 = (int) Math.floor(minY);
		return new ScreenRectangle(x0, y0, Math.max(1, (int) Math.ceil(maxX) - x0), Math.max(1, (int) Math.ceil(maxY) - y0));
	}
}
