package com.github.micycle1.brush;

import static org.junit.Assert.assertTrue;

import java.awt.image.BufferedImage;
import java.util.function.BiConsumer;

import javax.imageio.ImageIO;

import org.junit.Test;

import processing.core.PApplet;
import processing.core.PConstants;

/** Compares drawings with those that p5.brush makes with the same seeds. */
public class ReferenceTest {

	private static final int SIZE = 600;

	@Test
	public void lines() throws Exception {
		compare("lines", 0.3, (sketch, brush) -> {
			final String[] names = brush.box();
			for (int i = 0; i < names.length; i++) {
				brush.set(names[i], 0xff002185, 1);
				brush.line(40, 40 + i * 50, 560, 40 + i * 50 + 10);
			}
		});
	}

	@Test
	public void crossing() throws Exception {
		compare("cross", 0.4, (sketch, brush) -> {
			brush.set("marker", 0xff002185, 6);
			brush.line(60, 120, 540, 120);
			brush.set("marker", 0xffff2702, 6);
			brush.line(300, 40, 300, 560);
			brush.set("marker", 0xfffcd300, 12);
			brush.line(80, 300, 520, 480);
		});
	}

	@Test
	public void fill() throws Exception {
		compare("fill", 0.6, (sketch, brush) -> {
			brush.fill(0xff002185, 150);
			brush.fillBleed(0.1);
			brush.polygon(new float[][] { { 100, 100 }, { 300, 80 }, { 500, 120 }, { 520, 300 }, { 480, 500 }, { 300, 520 },
					{ 120, 480 }, { 80, 300 } });
		});
	}

	@Test
	public void wash() throws Exception {
		compare("wash", 0.2, (sketch, brush) -> {
			brush.wash(0xffff2702, 150);
			brush.polygon(new float[][] { { 100, 100 }, { 400, 140 }, { 300, 400 } });
			brush.wash(0xff002185, 100);
			brush.polygon(new float[][] { { 200, 200 }, { 500, 240 }, { 400, 500 } });
			brush.wash(0xfffcd300, 255);
			brush.polygon(new float[][] { { 50, 400 }, { 250, 450 }, { 100, 560 } });
		});
	}

	@Test
	public void transformationsAndClip() throws Exception {
		compare("transform", 0.25, (sketch, brush) -> {
			sketch.pushMatrix();
			sketch.translate(150, 150);
			sketch.rotate(PConstants.PI / 6);
			sketch.scale(1.5f, 0.5f);
			brush.push();
			brush.set("marker", 0xff002185, 5);
			brush.line(-60, 0, 60, 0);
			brush.line(0, -60, 0, 60);
			brush.noStroke();
			brush.fill(0xffff2702, 120);
			brush.polygon(new float[][] { { -60, -60 }, { 60, -60 }, { 60, 60 }, { -60, 60 } });
			brush.pop();
			sketch.popMatrix();
			sketch.pushMatrix();
			sketch.translate(420, 150);
			sketch.scale(2);
			brush.set("charcoal", 0xff003c32, 1);
			brush.line(-50, -30, 50, 30);
			brush.set("marker", 0xff6b9404, 3);
			brush.line(-50, 30, 50, -30);
			sketch.popMatrix();
			brush.clip(80, 350, 520, 450);
			brush.set("marker", 0xfffcd300, 10);
			brush.line(60, 300, 540, 560);
			brush.noClip();
		});
	}

	/** @param allowed the average difference of a channel, out of 255 */
	private static void compare(String name, double allowed, BiConsumer<PApplet, Brush> drawing) throws Exception {
		final PApplet sketch = Headless.sketch(SIZE, SIZE);
		final Brush brush = Headless.brush(sketch);
		drawing.accept(sketch, brush);
		final int[] pixels = Headless.pixels(sketch, brush);
		final BufferedImage expected = ImageIO.read(ReferenceTest.class.getResource(name + ".png"));
		long difference = 0;
		for (int i = 0; i < pixels.length; i++) {
			final int rgb = expected.getRGB(i % SIZE, i / SIZE);
			for (int shift = 0; shift < 24; shift += 8) {
				difference += Math.abs((rgb >> shift & 0xff) - (pixels[i] >> shift & 0xff));
			}
		}
		final double average = difference / 3d / pixels.length;
		assertTrue(name + " differs by " + average, average < allowed);
	}
}
