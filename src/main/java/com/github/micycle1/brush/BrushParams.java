package com.github.micycle1.brush;

import java.util.Objects;
import java.util.function.Consumer;

import processing.core.PGraphics;
import processing.core.PImage;

/**
 * Describes a brush, for {@link Brush#add(String, BrushParams)}. For example:
 *
 * <pre>
 * brush.add("soft", new BrushParams().weight(0.4).scatter(2).sharpness(0.6).opacity(90));
 * brush.add("leaf", BrushParams.stamp(pg -&gt; pg.ellipse(0, 0, 8, 3)).spacing(4).rotate(Rotation.NATURAL));
 * </pre>
 *
 * Sizes are in pixels at a stroke weight of 1, unless otherwise mentioned. They aren't changed
 * by an earlier {@link Brush#scaleBrushes(double)}.
 */
public final class BrushParams implements Cloneable {

	/** The same as {@link Rotation#FIXED}. */
	public static final Rotation FIXED = Rotation.FIXED;
	/** The same as {@link Rotation#RANDOM}. */
	public static final Rotation RANDOM = Rotation.RANDOM;
	/** The same as {@link Rotation#NATURAL}. */
	public static final Rotation NATURAL = Rotation.NATURAL;

	enum Type {
		PENCIL, SPRAY, MARKER, STAMP
	}

	final Type type;
	double weight = 0.3;
	double scatter = 0.6;
	double sharpness = 0.3;
	double grain = 0.7;
	double opacity = 170;
	double spacing = 0.1;
	double noise = 0.3;
	Pressure pressure = Pressure.bell(0.15, 0.2, 1.1, 0.9);
	Rotation rotation = Rotation.FIXED;
	boolean endCaps = true;
	double nibAngle;
	double nibThickness = 1;
	Tip tip;
	Consumer<PGraphics> tipPainter;

	/** Creates a pencil-like brush, that draws with specks of pigment. */
	public BrushParams() {
		this(Type.PENCIL);
	}

	private BrushParams(Type type) {
		this.type = type;
	}

	/** Creates a brush that sprays dots. Its grain is the number of dots in each step. */
	public static BrushParams spray() {
		final BrushParams p = new BrushParams(Type.SPRAY);
		p.weight = 0.2;
		p.scatter = 6;
		p.grain = 40;
		p.opacity = 90;
		p.spacing = 0.5;
		p.pressure = Pressure.bell(0.2, 0.35, 0.7, 1);
		return p;
	}

	/** Creates a brush that draws a translucent solid line. */
	public static BrushParams marker() {
		final BrushParams p = new BrushParams(Type.MARKER);
		p.weight = 2;
		p.scatter = 0.2;
		p.opacity = 1;
		p.spacing = 0.03;
		p.pressure = Pressure.bell(0.35, 0.25, 1.2, 0.85);
		return p;
	}

	/**
	 * Creates a brush that stamps an image. Dark pixels are ink, and white or transparent
	 * ones are not. The image is made square, if it isn't, by adding space around it. The
	 * brush's weight is the size of the stamp.
	 */
	public static BrushParams stamp(PImage image) {
		final BrushParams p = new BrushParams(Type.STAMP);
		p.tip = Tip.of(image);
		p.weight = 20;
		p.stampDefaults();
		return p;
	}

	/**
	 * Creates a brush that stamps a drawing, made with Processing's functions. The drawing is
	 * around (0, 0), within 50 pixels of it, and is filled black without a stroke unless
	 * changed. The brush's weight comes from the size of the drawing.
	 */
	public static BrushParams stamp(Consumer<PGraphics> drawing) {
		final BrushParams p = new BrushParams(Type.STAMP);
		p.tipPainter = drawing;
		p.stampDefaults();
		return p;
	}

	private void stampDefaults() {
		scatter = 0.15;
		opacity = 30;
		spacing = 1;
		pressure = Pressure.linear(1, 1, 1);
	}

	/** Sets the size of the brush's specks, dots, line or stamps. */
	public BrushParams weight(double weight) {
		this.weight = checked(weight, "weight");
		return this;
	}

	/** Sets how far marks stray from the line. */
	public BrushParams scatter(double scatter) {
		this.scatter = checked(scatter, "scatter");
		return this;
	}

	/** Sets how crisp the edge of a pencil's line is, from 0 (soft) to 1. */
	public BrushParams sharpness(double sharpness) {
		this.sharpness = checked(sharpness, "sharpness");
		return this;
	}

	/** Sets how dense a pencil's line is, with 1 the most, or how many dots a spray has. */
	public BrushParams grain(double grain) {
		this.grain = checked(grain, "grain");
		return this;
	}

	/** Sets the opacity of each mark, from 0 to 255. Marks overlap a lot, so markers need about 1. */
	public BrushParams opacity(double opacity) {
		this.opacity = checked(opacity, "opacity");
		return this;
	}

	/** Sets the distance between marks. */
	public BrushParams spacing(double spacing) {
		if (!(spacing > 0) || Double.isInfinite(spacing)) {
			throw new IllegalArgumentException("A brush's spacing must be more than 0.");
		}
		this.spacing = spacing;
		return this;
	}

	/** Sets how much the opacity varies from stroke to stroke, from 0 to 1. */
	public BrushParams noise(double noise) {
		this.noise = Math.min(Math.max(noise, 0), 1);
		return this;
	}

	/** Sets the pressure at the start and end of strokes. 1 is the normal pressure. */
	public BrushParams pressure(double start, double end) {
		return pressure(start, (start + end) / 2, end);
	}

	/** Sets the pressure at the start, middle and end of strokes. 1 is the normal pressure. */
	public BrushParams pressure(double start, double middle, double end) {
		pressure = Pressure.linear(checked(start, "pressure"), checked(middle, "pressure"), checked(end, "pressure"));
		return this;
	}

	/** Sets the pressure along strokes with a function. */
	public BrushParams pressure(PressureCurve curve) {
		return pressure(curve, 0, 1);
	}

	/** Sets the pressure along strokes with a function, the result of which is scaled to be from min to max. */
	public BrushParams pressure(PressureCurve curve, double min, double max) {
		pressure = Pressure.custom(curve, checked(min, "pressure"), checked(max, "pressure"));
		return this;
	}

	/**
	 * Sets the pressure to change in a bell-shaped curve, as it does for most of the standard
	 * brushes.
	 *
	 * @param shift     how far the middle of the bell can be from the middle of the stroke, as
	 *                  a proportion of the stroke's length
	 * @param narrowing how narrow the bell is, from 0 to 1
	 * @param ends      the pressure away from the middle of the bell
	 * @param middle    the pressure in the middle of the bell
	 */
	public BrushParams bellPressure(double shift, double narrowing, double ends, double middle) {
		pressure = Pressure.bell(shift, narrowing, checked(ends, "pressure"), checked(middle, "pressure"));
		return this;
	}

	/** Sets how stamps are turned. */
	public BrushParams rotate(Rotation rotation) {
		this.rotation = Objects.requireNonNull(rotation, "rotation");
		return this;
	}

	/** Sets whether markers and stamps leave more ink at the ends of strokes. They do by default. */
	public BrushParams endCaps(boolean endCaps) {
		this.endCaps = endCaps;
		return this;
	}

	/**
	 * Gives a marker a flat nib, for calligraphy.
	 *
	 * @param angle     angle that the nib is held at, in radians
	 * @param thickness the nib's thickness as a proportion of its width, up to 1 (round)
	 */
	public BrushParams nib(double angle, double thickness) {
		nibAngle = angle;
		nibThickness = Math.min(Math.max(thickness, 0.05), 1);
		return this;
	}

	void scale(double factor) {
		weight *= factor;
		scatter *= factor;
		spacing *= factor;
	}

	BrushParams copy() {
		try {
			return (BrushParams) clone();
		} catch (CloneNotSupportedException e) {
			throw new AssertionError(e);
		}
	}

	private static double checked(double value, String name) {
		if (!(value >= 0) || Double.isInfinite(value)) {
			throw new IllegalArgumentException("A brush's " + name + " can't be " + value + ".");
		}
		return value;
	}
}
