package com.github.micycle1.brush;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.github.micycle1.brush.BrushParams.Type;
import com.github.micycle1.brush.StrokeMask.Piece;
import com.github.micycle1.brush.StrokeMask.Setup;
import com.github.micycle1.brush.StrokeMask.Stroke;

import processing.core.PApplet;
import processing.core.PConstants;
import processing.core.PGraphics;
import processing.core.PShape;
import processing.core.PVector;

/**
 * Draws with pencils, markers, watercolour and so on. It works with any renderer that has
 * pixels: the default one, FX2D, P2D and P3D.
 *
 * <pre>
 * import com.github.micycle1.brush.*;
 *
 * Brush brush;
 *
 * void setup() {
 *   size(600, 600);
 *   background(255, 252, 240);
 *   brush = new Brush(this);
 *   brush.scaleBrushes(3);
 *   brush.set(Brushes.CHARCOAL, #002185, 1);
 *   brush.fill(#FCD300, 100);
 *   brush.circle(300, 300, 350);
 * }
 * </pre>
 *
 * Coordinates, transformations, angles, {@code rectMode()} and {@code ellipseMode()} are
 * those of the sketch. Colours are Processing's too, such as {@code #FF0000}, a grey from 0
 * to 255, or the result of {@code color()}.
 * <p>
 * What is drawn appears on the canvas at the end of {@code draw()}. Call {@link #flush()} to
 * have it appear sooner, which is needed before {@code save()}, reading pixels, or drawing
 * something over it with Processing's own functions.
 */
public final class Brush {

	private static final int MOST_STEPS = 10_000_000;

	private final PApplet sketch;
	private PGraphics target;
	private final Compositor compositor = new Compositor();
	private final Map<String, BrushParams> brushes = new LinkedHashMap<>();
	private State s = new State();
	private final Deque<State> saved = new ArrayDeque<>();

	/** For what is drawn, and for how it is laid out. */
	private Rng random, layoutRandom;
	private Simplex noise, fieldNoise;
	private final FieldGrids fields;
	private int seedHash;

	/** The shape that's being made by beginShape() and vertex(). */
	private List<double[]> vertices;
	private double curvature;
	/** The stroke that's being made by beginStroke() and move(). */
	private Plot plot;
	private double plotX, plotY;

	/** @param sketch the sketch to draw in, which is {@code this} */
	public Brush(PApplet sketch) {
		this.sketch = sketch;
		final long seed = System.nanoTime();
		noiseSeed(seed);
		seed(seed);
		fields = new FieldGrids(layoutRandom, fieldNoise);
		addStandardBrushes();
		final Lifecycle lifecycle = new Lifecycle();
		sketch.registerMethod("pre", lifecycle);
		sketch.registerMethod("draw", lifecycle);
	}

	/** Lets Processing tell this when to flush. */
	public final class Lifecycle {

		private Lifecycle() {
		}

		/** Called before each draw(), for anything drawn in setup(). */
		public void pre() {
			flush();
		}

		/** Called after each draw(). */
		public void draw() {
			flush();
		}
	}

	// ---------------------------------------------------------------------------------------
	// Canvas
	// ---------------------------------------------------------------------------------------

	/**
	 * Puts everything drawn so far on the canvas. It happens automatically at the end of
	 * {@code draw()}.
	 */
	public void flush() {
		compositor.flush();
	}

	/**
	 * Draws on something other than the sketch, made with {@code createGraphics()}. Call
	 * {@link #flush()} before its {@code endDraw()}.
	 */
	public void target(PGraphics graphics) {
		flush();
		target = graphics;
	}

	/** Draws on the sketch again, after {@link #target(PGraphics)}. */
	public void target() {
		target(null);
	}

	private PGraphics canvas() {
		final PGraphics g = target != null ? target : sketch.g;
		if (g == null) {
			throw new IllegalStateException("Brushes can't draw before the sketch has started. Draw in setup() or draw().");
		}
		fields.resize(g.width, g.height);
		return g;
	}

	/**
	 * Saves the brush, colours, fill, hatching, field and so on, until {@link #pop()}. It
	 * doesn't save the sketch's transformation, which {@code pushMatrix()} does.
	 */
	public void push() {
		saved.push(s.copy());
	}

	/** Returns to what was saved by {@link #push()}. */
	public void pop() {
		if (saved.isEmpty()) {
			throw new IllegalStateException("There is a pop() without a push() before it.");
		}
		s = saved.pop();
	}

	// ---------------------------------------------------------------------------------------
	// Randomness
	// ---------------------------------------------------------------------------------------

	/**
	 * Makes what's random the same each time. If you use wiggle(), fields or mass(), also call
	 * {@link #noiseSeed(long)}. The sketch's own randomSeed() doesn't affect brushes.
	 */
	public void seed(long seed) {
		seedHash = Rng.hash(Long.toString(seed));
		random = new Rng(Long.toString(seed));
		layoutRandom = new Rng(seed + ":2");
		if (fields != null) {
			fields.reseed(layoutRandom, fieldNoise);
		}
	}

	/** Makes the noise that's in fields and mass() the same each time. */
	public void noiseSeed(long seed) {
		noise = new Simplex(new Rng(Long.toString(seed)));
		fieldNoise = new Simplex(new Rng(seed + ":2"));
		if (fields != null) {
			fields.reseed(layoutRandom, fieldNoise);
		}
	}

	// ---------------------------------------------------------------------------------------
	// Brushes
	// ---------------------------------------------------------------------------------------

	private void addStandardBrushes() {
		add(Brushes.PEN.key, pencil(0.3, 0.15, 0.9, 0.7, 150, 0.1).bellPressure(0.15, 0.2, 1.2, 1));
		add(Brushes.ROTRING.key, pencil(0.15, 0.05, 0.7, 0.9, 210, 0.1).bellPressure(0.35, 0.2, 1.3, 1));
		add(Brushes.PENCIL_2B.key, pencil(0.3, 0.75, 0.45, 0.8, 180, 0.1).bellPressure(0.1, 0.3, 1.1, 0.9));
		add(Brushes.PENCIL_HB.key, pencil(0.3, 0.6, 0.3, 0.7, 170, 0.1).bellPressure(0.15, 0.2, 1.1, 0.9));
		add(Brushes.PENCIL_2H.key, pencil(0.2, 0.6, 0.3, 0.75, 120, 0.1).bellPressure(0.15, 0.2, 1.1, 0.9));
		add(Brushes.CPENCIL.key, pencil(0.35, 0.55, 0.8, 0.7, 75, 0.1).bellPressure(0.15, 0.2, 0.95, 1.1));
		add(Brushes.PASTEL.key, pencil(0.7, 5, 0.91, 1, 30, 0.085 / 3).bellPressure(0.4, 0.05, 1.09, 0.93).noise(1));
		add(Brushes.CRAYON.key, pencil(0.33, 1.9, 0.75, 2, 159, 0.07).pressure(1.1, 0.9).noise(1));
		add(Brushes.CHARCOAL.key, pencil(0.35, 1.5, 0.68, 2, 120, 0.03).bellPressure(0.15, 0.4, 1.1, 0.95));
		add(Brushes.SPRAY.key, BrushParams.spray());
		add(Brushes.MARKER.key, BrushParams.marker());
	}

	private static BrushParams pencil(double weight, double scatter, double sharpness, double grain, double opacity, double spacing) {
		return new BrushParams().weight(weight).scatter(scatter).sharpness(sharpness).grain(grain).opacity(opacity).spacing(spacing);
	}

	/** Adds a brush, or replaces the one of that name. */
	public void add(String name, BrushParams params) {
		final BrushParams added = params.copy();
		if (added.tipPainter != null) {
			added.tip = Tip.draw(sketch, added.tipPainter, added);
		}
		brushes.put(name, added);
	}

	/** Returns the names of the brushes. */
	public String[] box() {
		return brushes.keySet().toArray(new String[0]);
	}

	/**
	 * Makes all of the brushes larger. The standard ones are for drawings that are about 200
	 * pixels wide, so most sketches need this. It doesn't affect brushes that are added later,
	 * and calling it again scales them further, so call it once, in {@code setup()}.
	 */
	public void scaleBrushes(double factor) {
		if (!(factor > 0) || Double.isInfinite(factor)) {
			throw new IllegalArgumentException("Brushes can't be scaled by " + factor + ".");
		}
		brushes.values().forEach(brush -> brush.scale(factor));
	}

	private void check(String brush) {
		if (!brushes.containsKey(brush)) {
			throw new IllegalArgumentException("There is no brush called \"" + brush + "\". There are: " + String.join(", ", box()) + ".");
		}
	}

	/** Chooses the brush for strokes, and its colour. */
	public void set(String brush, int color) {
		set(brush, color, 1);
	}

	/** Chooses the brush for strokes, its colour, and how large it is, where 1 is normal. */
	public void set(String brush, int color, double weight) {
		pick(brush);
		stroke(color);
		strokeWeight(weight);
	}

	/** Chooses the brush for strokes, and its colour. */
	public void set(Brushes brush, int color) {
		set(brush.key, color);
	}

	/** Chooses the brush for strokes, its colour, and how large it is, where 1 is normal. */
	public void set(Brushes brush, int color, double weight) {
		set(brush.key, color, weight);
	}

	/** Chooses the brush for strokes. */
	public void pick(Brushes brush) {
		pick(brush.key);
	}

	/** Chooses the brush for strokes. */
	public void pick(String brush) {
		check(brush);
		s.brush = brush;
	}

	/** Sets the colour of strokes. How opaque they are depends on the brush instead of the colour. */
	public void stroke(int color) {
		s.strokeColor = sketch.color(color);
		s.stroke = true;
	}

	/** @param gray from 0 to 255 */
	public void stroke(double gray) {
		stroke(gray(gray));
	}

	public void stroke(double r, double g, double b) {
		stroke(color(r, g, b));
	}

	/** Sets how large the brush is, where 1 is normal. */
	public void strokeWeight(double weight) {
		if (!(weight >= 0) || Double.isInfinite(weight)) {
			throw new IllegalArgumentException("The stroke weight can't be " + weight + ".");
		}
		s.strokeWeight = weight;
	}

	/** Draws without strokes. */
	public void noStroke() {
		s.stroke = false;
	}

	/** Confines strokes to a rectangle between two corners, where that is with the current transformation. */
	public void clip(double x1, double y1, double x2, double y2) {
		s.clip = Clip.of(x1, y1, x2, y2, Canvas.transform(canvas()));
	}

	public void noClip() {
		s.clip = null;
	}

	private int color(double r, double g, double b) {
		return sketch.color((float) r, (float) g, (float) b);
	}

	private int gray(double gray) {
		return sketch.color((float) gray);
	}

	private static double opacity(int color) {
		final int alpha = color >>> 24;
		return alpha == 255 ? 150 : alpha;
	}

	private static double clamp(double value, double min, double max) {
		return Math.min(Math.max(value, min), max);
	}

	// ---------------------------------------------------------------------------------------
	// Fills
	// ---------------------------------------------------------------------------------------

	/** Fills shapes with watercolour. It's as opaque as the colour is, or 150 if that is fully opaque. */
	public void fill(int color) {
		final int c = sketch.color(color);
		fill(c, opacity(c));
	}

	/** @param opacity from 0 to 255 */
	public void fill(int color, double opacity) {
		s.fillColor = sketch.color(color);
		s.fillOpacity = clamp(opacity, 0, 255);
		s.fill = true;
	}

	/** @param gray from 0 to 255 */
	public void fill(double gray) {
		fill(gray(gray));
	}

	public void fill(double gray, double opacity) {
		fill(gray(gray), opacity);
	}

	public void fill(double r, double g, double b) {
		fill(color(r, g, b));
	}

	public void fill(double r, double g, double b, double opacity) {
		fill(color(r, g, b), opacity);
	}

	public void noFill() {
		s.fill = false;
	}

	/** Sets how far watercolour spreads, from 0 to 1. The default is 0.07. */
	public void fillBleed(double strength) {
		fillBleed(strength, false, Double.NaN, 0.5);
	}

	/** @param inwards whether it spreads inwards from the edge, instead of outwards */
	public void fillBleed(double strength, boolean inwards) {
		fillBleed(strength, inwards, Double.NaN, 0.5);
	}

	/**
	 * Sets how watercolour spreads.
	 *
	 * @param strength from 0 to 1
	 * @param inwards  whether it spreads inwards from the edge, instead of outwards
	 * @param angle    the direction that it runs in, in radians, or NaN for none
	 * @param softness from 0, for a crisp edge, to 1, for one that feathers out
	 */
	public void fillBleed(double strength, boolean inwards, double angle, double softness) {
		s.bleed = clamp(strength, 0, 1);
		s.bleedInwards = inwards;
		s.bleedAngle = Double.isFinite(angle) ? angle : Double.NaN;
		s.softness = clamp(softness, 0, 1);
	}

	/**
	 * Sets the texture of watercolour.
	 *
	 * @param texture how much the pigment settles into the paper, from 0 to 1. The default is
	 *                0.8.
	 * @param border  how dark the edge dries, from 0 to 1. The default is 0.5.
	 */
	public void fillTexture(double texture, double border) {
		fillTexture(texture, border, true, 0.15);
	}

	/**
	 * @param scatter    whether there are random patches of thicker paint
	 * @param separation how much the paint separates into two colours, from 0 to 1. The default
	 *                   is 0.15.
	 */
	public void fillTexture(double texture, double border, boolean scatter, double separation) {
		s.texture = clamp(texture, 0, 1);
		s.border = clamp(border, 0, 1);
		s.scatter = scatter;
		s.split = clamp(separation, 0, 1);
	}

	/** Fills shapes with flat colour. It's as opaque as the colour is, or 150 if that is fully opaque. */
	public void wash(int color) {
		final int c = sketch.color(color);
		wash(c, opacity(c));
	}

	/** @param opacity from 0 to 255 */
	public void wash(int color, double opacity) {
		s.washColor = sketch.color(color);
		s.washOpacity = clamp(opacity, 0, 255);
		s.wash = true;
	}

	/** @param gray from 0 to 255 */
	public void wash(double gray) {
		wash(gray(gray));
	}

	public void wash(double gray, double opacity) {
		wash(gray(gray), opacity);
	}

	public void wash(double r, double g, double b) {
		wash(color(r, g, b));
	}

	public void wash(double r, double g, double b, double opacity) {
		wash(color(r, g, b), opacity);
	}

	public void noWash() {
		s.wash = false;
	}

	// ---------------------------------------------------------------------------------------
	// Hatching
	// ---------------------------------------------------------------------------------------

	/**
	 * Fills shapes with parallel strokes. They use the current brush, so after noStroke() call
	 * {@link #hatchStyle} too.
	 */
	public void hatch(double distance, double angle) {
		hatch(distance, angle, 0, false, 0);
	}

	/**
	 * Fills shapes with parallel strokes. They use the current brush, so after noStroke() call
	 * {@link #hatchStyle} too.
	 *
	 * @param distance   between strokes
	 * @param angle      their direction, in radians
	 * @param randomness how far their ends are moved, as a proportion of the distance
	 * @param continuous whether to go back and forth, joining the ends of strokes
	 * @param gradient   how much further apart each is than the last, from 0 to 1
	 */
	public void hatch(double distance, double angle, double randomness, boolean continuous, double gradient) {
		if (!(distance > 0) || Double.isInfinite(distance) || !Double.isFinite(angle) || !Double.isFinite(randomness)
				|| !Double.isFinite(gradient)) {
			throw new IllegalArgumentException("Hatching needs a distance of more than 0, and an angle.");
		}
		s.hatch = true;
		s.hatchDistance = distance;
		s.hatchAngle = angle;
		s.hatchRandomness = randomness;
		s.hatchContinuous = continuous;
		s.hatchGradient = gradient;
	}

	/** Chooses a different brush for hatching than for strokes. */
	public void hatchStyle(String brush, int color, double weight) {
		check(brush);
		s.hatchBrush = brush;
		s.hatchColor = sketch.color(color);
		s.hatchWeight = weight;
	}

	/** Chooses a different brush for hatching than for strokes. */
	public void hatchStyle(Brushes brush, int color, double weight) {
		hatchStyle(brush.key, color, weight);
	}

	/** Stops hatching, and forgets its style. */
	public void noHatch() {
		s.hatch = false;
		s.hatchBrush = null;
	}

	/** Fills shapes by going over them loosely with a brush, like a hand would. */
	public void mass(String brush, int color) {
		mass(brush, color, new MassOptions());
	}

	public void mass(String brush, int color, MassOptions options) {
		check(brush);
		s.mass = true;
		s.massBrush = brush;
		s.massColor = sketch.color(color);
		s.massOptions = options;
	}

	/** Fills shapes by going over them loosely with a brush, like a hand would. */
	public void mass(Brushes brush, int color) {
		mass(brush.key, color);
	}

	public void mass(Brushes brush, int color, MassOptions options) {
		mass(brush.key, color, options);
	}

	public void noMass() {
		s.mass = false;
	}

	// ---------------------------------------------------------------------------------------
	// Fields
	// ---------------------------------------------------------------------------------------

	/** Bends strokes, and the edges of shapes, with one of the standard flow fields. */
	public void field(Fields field) {
		field(field.key);
	}

	/**
	 * Bends strokes, and the edges of shapes, with a flow field, such as one from
	 * {@link #addField}. The names of the standard ones are those of {@link Fields}, in lower case.
	 */
	public void field(String name) {
		fields.check(name);
		s.field = name;
		s.wiggle = 1;
	}

	public void noField() {
		s.field = null;
	}

	/** Makes strokes unsteady, by an amount that is normally about 1. */
	public void wiggle(double amount) {
		field(Fields.HAND);
		s.wiggle = amount;
	}

	/**
	 * Adds a field, or replaces the one of that name. For example:
	 *
	 * <pre>
	 * brush.addField("ripple", (x, y, t) -&gt; sin(x * 0.02 + t) * 0.5);
	 * </pre>
	 */
	public void addField(String name, FlowField field) {
		fields.add(name, field);
	}

	/**
	 * Generates the current field again, to animate it. For the standard ones the time can be
	 * {@code frameCount}, but they also choose new random settings, so call {@link #seed(long)}
	 * with the same number just before this for smooth movement. The spiral and columns fields
	 * don't change with time.
	 */
	public void refreshField(float time) {
		if (s.field == null) {
			throw new IllegalStateException("There is no field to refresh. Choose one first, with field().");
		}
		canvas();
		fields.refresh(s.field, time);
	}

	/** Returns the names of the fields. */
	public String[] listFields() {
		return fields.names();
	}

	/** Returns how far the current field turns a stroke at a point, in radians. */
	public float fieldAngle(double x, double y) {
		return (float) turnAt(x, y, Canvas.transform(canvas()));
	}

	/** @param transform to pixels */
	private double turnAt(double x, double y, Affine transform) {
		if (s.field == null) {
			return 0;
		}
		final double density = canvas().pixelDensity;
		return s.wiggle * fields.angle(s.field, transform.x(x, y) / density, transform.y(x, y) / density);
	}

	// ---------------------------------------------------------------------------------------
	// Lines
	// ---------------------------------------------------------------------------------------

	/** Draws a stroke between two points. If there's a field it will end up somewhere else. */
	public void line(double x1, double y1, double x2, double y2) {
		flowLine(x1, y1, Math.hypot(x2 - x1, y2 - y1), Math.atan2(y2 - y1, x2 - x1));
	}

	/** Draws a stroke from a point, in a direction in radians. */
	public void flowLine(double x, double y, double length, double angle) {
		if (length < 0) {
			length = -length;
			angle += Math.PI;
		}
		if (s.stroke) {
			stroke(List.of(new Path(x, y, angle, 0, 0, length, 1, 0)));
		}
	}

	/** Draws a curved stroke through points. */
	public void spline(float[][] points) {
		spline(points, 0.5);
	}

	/**
	 * Draws a stroke through points.
	 *
	 * @param points    each is x and y, and optionally the pressure, where 1 is normal
	 * @param curvature how rounded the corners are, from 0 to 1
	 */
	public void spline(float[][] points, double curvature) {
		final double[][] copy = new double[points.length][];
		for (int i = 0; i < copy.length; i++) {
			copy[i] = new double[] { points[i][0], points[i][1], points[i].length > 2 ? points[i][2] : 1 };
		}
		spline(copy, curvature, false);
	}

	public void spline(List<PVector> points, double curvature) {
		final double[][] copy = new double[points.size()][];
		for (int i = 0; i < copy.length; i++) {
			copy[i] = new double[] { points.get(i).x, points.get(i).y, 1 };
		}
		spline(copy, curvature, false);
	}

	private void spline(double[][] points, double curvature, boolean closed) {
		if (points.length < 2) {
			throw new IllegalArgumentException("A line needs at least 2 points.");
		}
		final Plot.Spline spline = new Plot.Spline(points, clamp(curvature, 0, 1), closed, unit(Canvas.transform(canvas())));
		show(spline.plot.paths(spline.startX, spline.startY, 1), closed);
	}

	/** Begins a stroke that's made by calling {@link #move} for each part, then {@link #endStroke}. Its parts are curves. */
	public void beginStroke(double x, double y) {
		beginStroke(PlotType.CURVE, x, y);
	}

	/** @param type whether its parts are curves or straight */
	public void beginStroke(PlotType type, double x, double y) {
		plot = new Plot(type);
		plotX = x;
		plotY = y;
	}

	/** Continues a stroke in a direction in radians, for a distance, starting with a pressure. */
	public void move(double angle, double length, double pressure) {
		if (plot == null) {
			throw new IllegalStateException("Call beginStroke() before move().");
		}
		plot.addSegment(angle, length, pressure);
	}

	/** Draws the stroke. Its last part ends in a direction, with a pressure. */
	public void endStroke(double angle, double pressure) {
		if (plot == null) {
			throw new IllegalStateException("Call beginStroke() before endStroke().");
		}
		final List<Path> paths = plot.end(angle, pressure).paths(plotX, plotY, 1);
		plot = null;
		if (s.stroke) {
			stroke(paths);
		}
	}

	/** Draws a path, starting at a point. It's also filled and so on, if that is set. */
	public void plot(Plot plot, double x, double y) {
		plot(plot, x, y, 1);
	}

	public void plot(Plot plot, double x, double y, double scale) {
		if (!(scale > 0) || Double.isInfinite(scale)) {
			throw new IllegalArgumentException("A plot can't be scaled by " + scale + ".");
		}
		show(plot.paths(x, y, scale), false);
	}

	// ---------------------------------------------------------------------------------------
	// Shapes
	// ---------------------------------------------------------------------------------------

	/** Draws a rectangle. */
	public void rect(double x, double y, double w, double h) {
		switch (canvas().rectMode) {
			case PConstants.CORNERS -> {
				w -= x;
				h -= y;
			}
			case PConstants.CENTER -> {
				x -= w / 2;
				y -= h / 2;
			}
			case PConstants.RADIUS -> {
				x -= w;
				y -= h;
				w *= 2;
				h *= 2;
			}
			default -> {
			}
		}
		spline(new double[][] { { x, y, 1 }, { x + w, y, 1 }, { x + w, y + h, 1 }, { x, y + h, 1 } }, 0, true);
	}

	/** Draws a circle, by its diameter. */
	public void circle(double x, double y, double diameter) {
		circle(x, y, diameter, 0);
	}

	/** @param irregularity how much less than perfect it is, normally from 0 to 1 */
	public void circle(double x, double y, double diameter, double irregularity) {
		final double radius = radius(x, diameter);
		final double toCentre = toCentre(x, diameter);
		x += toCentre;
		y += toCentre;
		final double start = -layoutRandom.range(0, 2 * Math.PI);
		final Plot circle = new Plot(PlotType.CURVE);
		for (int i = 0; i < 4; i++) {
			final double wobble = irregularity == 0 ? 0 : irregularity * layoutRandom.range(-0.15, 0.15);
			final double stretch = irregularity == 0 ? 1 : 1 + irregularity * layoutRandom.range(0, 0.2);
			circle.addSegment(start + i * Math.PI / 2 + wobble, Math.PI / 2 * radius * stretch, 1);
		}
		if (irregularity != 0) {
			// Go a little past the start
			final double extra = Math.abs(irregularity) * layoutRandom.range(0, Math.toRadians(5));
			circle.addSegment(start, extra * radius, 1);
			circle.end(start + extra, 1);
		} else {
			circle.end(start, 1);
		}
		show(circle.paths(x + radius * Math.sin(start), y - radius * Math.cos(start), 1), true);
	}

	/** Returns the radius of a circle, that is given in the way that ellipseMode() says. */
	private double radius(double x, double diameter) {
		return Math.abs(switch (canvas().ellipseMode) {
			case PConstants.RADIUS -> diameter;
			case PConstants.CORNERS -> (diameter - x) / 2;
			default -> diameter / 2;
		});
	}

	/** Returns how far from its position a circle's centre is, in both directions. */
	private double toCentre(double x, double diameter) {
		return switch (canvas().ellipseMode) {
			case PConstants.CORNER -> diameter / 2;
			case PConstants.CORNERS -> (diameter - x) / 2;
			default -> 0;
		};
	}

	/** Draws an ellipse. */
	public void ellipse(double x, double y, double w, double h) {
		switch (canvas().ellipseMode) {
			case PConstants.RADIUS -> {
				w *= 2;
				h *= 2;
			}
			case PConstants.CORNER -> {
				x += w / 2;
				y += h / 2;
			}
			case PConstants.CORNERS -> {
				w -= x;
				h -= y;
				x += w / 2;
				y += h / 2;
			}
			default -> {
			}
		}
		final double[][] points = new double[32][];
		// The curve touches the sides between the points, so those are a little further out
		w /= Math.cos(Math.PI / points.length);
		h /= Math.cos(Math.PI / points.length);
		final double start = layoutRandom.range(0, 2 * Math.PI);
		for (int i = 0; i < points.length; i++) {
			final double angle = start + 2 * Math.PI * i / points.length;
			points[i] = new double[] { x + w / 2 * Math.cos(angle), y + h / 2 * Math.sin(angle), 1 };
		}
		spline(points, 1, true);
	}

	/** Draws a stroke that's part of a circle, clockwise between two angles in radians. */
	public void arc(double x, double y, double diameter, double start, double stop) {
		if (stop > start) {
			final double toCentre = toCentre(x, diameter);
			arcStroke(x + toCentre, y + toCentre, radius(x, diameter), start, Math.min(stop - start, 2 * Math.PI));
		}
	}

	private void arcStroke(double x, double y, double radius, double start, double sweep) {
		if (s.stroke) {
			stroke(List.of(new Path(x + radius * Math.cos(start), y + radius * Math.sin(start), start + Math.PI / 2, 1 / radius, 0,
					radius * sweep, 1, 0)));
		}
	}

	/** Draws a polygon. Unlike with other shapes, each of its sides is a separate stroke. */
	public void polygon(float[][] points) {
		polygon(Ring.of(points));
	}

	public void polygon(List<PVector> points) {
		polygon(Ring.of(points));
	}

	private void polygon(Ring ring) {
		if (ring.size() < 3) {
			throw new IllegalArgumentException("A polygon needs at least 3 points.");
		}
		final List<Ring> shape = List.of(ring);
		fill(shape);
		hatch(shape);
		sides(ring, true);
	}

	private void sides(Ring ring, boolean closed) {
		for (int i = closed ? 0 : 1; i < ring.size(); i++) {
			final int from = closed ? i : i - 1;
			final int to = (from + 1) % ring.size();
			line(ring.x[from], ring.y[from], ring.x[to], ring.y[to]);
		}
	}

	/**
	 * Draws a shape, including its holes, with the brush's own style instead of the shape's. It
	 * can be one from {@code loadShape()}, {@code createShape()} or {@code PFont.getShape()},
	 * but not an arc, or one made with {@code curveVertex()} or of separate triangles and so on.
	 */
	public void shape(PShape shape) {
		shape(shape, 0, 0);
	}

	/** Draws a shape at a position. */
	public void shape(PShape shape, double x, double y) {
		for (List<Shapes.Outline> outlines : Shapes.outlines(shape, x, y)) {
			final List<Ring> rings = areas(outlines);
			final Map<Ring, List<Path>> paths = paths(outlines);
			if (!rings.isEmpty()) {
				for (List<Ring> polygon : Shapes.polygons(rings)) {
					if (s.wash) {
						wash(bent(polygon, paths, 3));
					}
					if (s.fill) {
						watercolour(bent(polygon, paths, fillSpacing()));
					}
				}
				hatch(bent(rings, paths, 3));
			}
			if (s.stroke) {
				for (Shapes.Outline outline : outlines) {
					stroke(paths.get(outline.ring()));
				}
			}
		}
	}

	/** Returns the outlines that aren't just a line. */
	private static List<Ring> areas(List<Shapes.Outline> outlines) {
		final List<Ring> rings = new ArrayList<>();
		for (Shapes.Outline outline : outlines) {
			if (outline.ring().size() > 2) {
				rings.add(outline.ring());
			}
		}
		return rings;
	}

	private static Map<Ring, List<Path>> paths(List<Shapes.Outline> outlines) {
		final Map<Ring, List<Path>> paths = new IdentityHashMap<>();
		for (Shapes.Outline outline : outlines) {
			final Ring ring = outline.ring();
			final double[][] points = new double[ring.size()][];
			for (int i = 0; i < points.length; i++) {
				points[i] = new double[] { ring.x[i], ring.y[i], 1 };
			}
			final Plot.Spline spline = new Plot.Spline(points, 0, outline.closed() && points.length > 2, 1);
			paths.put(ring, spline.plot.paths(spline.startX, spline.startY, 1));
		}
		return paths;
	}

	/** Returns rings as they are bent by the field, if there is one. */
	private List<Ring> bent(List<Ring> rings, Map<Ring, List<Path>> paths, double spacing) {
		if (s.field == null) {
			return rings;
		}
		final List<Ring> bent = new ArrayList<>();
		for (Ring ring : rings) {
			bent.add(ring(paths.get(ring), spacing));
		}
		return bent;
	}

	/**
	 * Hatches several polygons as if they were one, so that the lines continue from one to the
	 * next. Where they overlap is left empty, so one that's inside of another is a hole. Nothing
	 * else is drawn, and it's done in the way that was last chosen with {@link #hatch}, even
	 * after noHatch(). A field bends the lines, but not the edges of the polygons.
	 *
	 * @param polygons each is a list of points, that are x and y
	 */
	public void hatchArray(float[][][] polygons) {
		hatchArray(polygons, false);
	}

	/**
	 * @param overlaps whether to also hatch where polygons overlap. One that goes around the other
	 *                 way to those that it overlaps still makes a hole.
	 */
	public void hatchArray(float[][][] polygons, boolean overlaps) {
		hatchTogether(rings(polygons), overlaps);
	}

	/** @see #hatchArray(float[][][]) */
	public void hatchArray(List<? extends List<PVector>> polygons) {
		hatchArray(polygons, false);
	}

	/** @see #hatchArray(float[][][], boolean) */
	public void hatchArray(List<? extends List<PVector>> polygons, boolean overlaps) {
		hatchTogether(rings(polygons), overlaps);
	}

	/**
	 * Hatches all of a shape's children as if they were one, instead of one by one as
	 * {@link #shape(PShape)} does. As there, a field bends their edges.
	 */
	public void hatchArray(PShape shape) {
		hatchArray(shape, false);
	}

	/** @see #hatchArray(float[][][], boolean) */
	public void hatchArray(PShape shape, boolean overlaps) {
		hatchTogether(rings(shape), overlaps);
	}

	/**
	 * Shades several polygons as if they were one, so that strokes sweep across all of them.
	 * Where they overlap is left empty, so one that's inside of another is a hole. Nothing else
	 * is drawn, and it's done in the way that was last chosen with {@link #mass}, even after
	 * noMass(). A field doesn't bend the edges of the polygons.
	 *
	 * @param polygons each is a list of points, that are x and y
	 */
	public void massArray(float[][][] polygons) {
		massArray(polygons, false);
	}

	/**
	 * @param overlaps whether to also shade where polygons overlap. One that goes around the other
	 *                 way to those that it overlaps still makes a hole.
	 */
	public void massArray(float[][][] polygons, boolean overlaps) {
		massTogether(rings(polygons), overlaps);
	}

	/** @see #massArray(float[][][]) */
	public void massArray(List<? extends List<PVector>> polygons) {
		massArray(polygons, false);
	}

	/** @see #massArray(float[][][], boolean) */
	public void massArray(List<? extends List<PVector>> polygons, boolean overlaps) {
		massTogether(rings(polygons), overlaps);
	}

	/**
	 * Shades all of a shape's children as if they were one, instead of one by one as
	 * {@link #shape(PShape)} does. As there, a field bends their edges.
	 */
	public void massArray(PShape shape) {
		massArray(shape, false);
	}

	/** @see #massArray(float[][][], boolean) */
	public void massArray(PShape shape, boolean overlaps) {
		massTogether(rings(shape), overlaps);
	}

	private void hatchTogether(List<Ring> rings, boolean overlaps) {
		if (!rings.isEmpty()) {
			hatchLines(rings, overlaps);
		}
	}

	private void massTogether(List<Ring> rings, boolean overlaps) {
		if (s.massBrush == null) {
			throw new IllegalStateException("Choose a brush with mass() before massArray().");
		}
		if (!rings.isEmpty()) {
			mass(rings, overlaps);
		}
	}

	private static List<Ring> rings(float[][][] polygons) {
		final List<Ring> rings = new ArrayList<>();
		for (float[][] points : polygons) {
			rings.add(checked(Ring.of(points)));
		}
		return rings;
	}

	private static List<Ring> rings(List<? extends List<PVector>> polygons) {
		final List<Ring> rings = new ArrayList<>();
		for (List<PVector> points : polygons) {
			rings.add(checked(Ring.of(points)));
		}
		return rings;
	}

	/** Returns the outlines of all of the shapes in a shape, as they are bent by the field. */
	private List<Ring> rings(PShape shape) {
		final List<Ring> rings = new ArrayList<>();
		for (List<Shapes.Outline> outlines : Shapes.outlines(shape, 0, 0)) {
			rings.addAll(bent(areas(outlines), paths(outlines), 3));
		}
		return rings;
	}

	/** One bad point would otherwise stop all of the polygons from being drawn. */
	private static Ring checked(Ring ring) {
		if (ring.size() < 3) {
			throw new IllegalArgumentException("A polygon needs at least 3 points.");
		}
		for (int i = 0; i < ring.size(); i++) {
			if (!Double.isFinite(ring.x[i]) || !Double.isFinite(ring.y[i])) {
				throw new IllegalArgumentException("A polygon can't have a point at (" + ring.x[i] + ", " + ring.y[i] + ").");
			}
		}
		return ring;
	}

	/** Begins a shape that's made by calling {@link #vertex} for each point, then {@link #endShape}. */
	public void beginShape() {
		beginShape(0);
	}

	/** @param curvature how rounded the corners are, from 0 to 1 */
	public void beginShape(double curvature) {
		vertices = new ArrayList<>();
		this.curvature = curvature;
	}

	public void vertex(double x, double y) {
		vertex(x, y, 1);
	}

	/** Adds a point to a shape, with the pressure of the stroke there, where 1 is normal. */
	public void vertex(double x, double y, double pressure) {
		if (vertices == null) {
			throw new IllegalStateException("Call beginShape() before vertex().");
		}
		vertices.add(new double[] { x, y, pressure });
	}

	/** Draws the shape. Its last point isn't joined to its first. */
	public void endShape() {
		endShape(PConstants.OPEN);
	}

	/** @param mode CLOSE, to join the last point to the first */
	public void endShape(int mode) {
		if (vertices == null) {
			throw new IllegalStateException("Call beginShape() before endShape().");
		}
		final double[][] points = vertices.toArray(new double[0][]);
		vertices = null;
		spline(points, curvature, mode == PConstants.CLOSE);
	}

	// ---------------------------------------------------------------------------------------
	// Drawing
	// ---------------------------------------------------------------------------------------

	/** Fills and draws a path. */
	private void show(List<Path> paths, boolean closed) {
		if (s.wash) {
			wash(List.of(ring(paths, 3)));
		}
		if (s.fill) {
			watercolour(List.of(ring(paths, fillSpacing())));
		}
		if (s.mass) {
			mass(List.of(ring(paths, -0.15)), false);
		}
		if (s.hatch) {
			hatchLines(List.of(ring(paths, 3)), false);
		}
		if (s.stroke) {
			stroke(paths);
		}
	}

	/**
	 * How far apart to have the points of a watercolour's outline. There are fewer if it
	 * bleeds more, as they spread by a proportion of the distance between them.
	 */
	private double fillSpacing() {
		return s.bleed < 0.06 ? 8 : -clamp(0.2 + 0.4 * s.bleed / 0.6, 0.2, 0.6);
	}

	private void fill(List<Ring> polygon) {
		if (s.wash) {
			wash(polygon);
		}
		if (s.fill) {
			watercolour(polygon);
		}
	}

	private void hatch(List<Ring> shape) {
		if (s.mass) {
			mass(shape, false);
		}
		if (s.hatch) {
			hatchLines(shape, false);
		}
	}

	/**
	 * Returns the points of a path. If there's a field, it's bent by that.
	 *
	 * @param spacing how far apart to have points on curves. If it's negative, it's a
	 *                proportion of each segment, varied at random, and is for straight lines too.
	 */
	private Ring ring(List<Path> paths, double spacing) {
		final Affine transform = Canvas.transform(canvas());
		final double unit = unit(transform);
		if (spacing >= 8 && !paths.isEmpty()) {
			// Enough for any shape, as most of one with a longer outline is off the canvas
			final Path last = paths.get(paths.size() - 1);
			spacing = Math.max(spacing, (last.start() + last.length()) / unit / 2000);
		}
		final List<double[]> points = new ArrayList<>();
		double x = paths.isEmpty() ? 0 : paths.get(0).x();
		double y = paths.isEmpty() ? 0 : paths.get(0).y();
		for (Path path : paths) {
			if (path.length() == 0) {
				continue;
			}
			points.add(new double[] { x, y });
			final boolean bent = s.field != null;
			final int steps = (int) Math.min(MOST_STEPS, bent ? Math.ceil(path.length() / unit) : 1);
			final double step = path.length() / steps;
			double next = nextPoint(path, spacing, unit, bent);
			double since = 0;
			for (int i = 0; i < steps; i++) {
				if (!bent) {
					for (double at = next; at < path.length() - next / 4; at += nextPoint(path, spacing, unit, false)) {
						points.add(new double[] { path.xAt(at), path.yAt(at) });
					}
					x = path.xAt(path.length());
					y = path.yAt(path.length());
					break;
				}
				final double angle = path.heading() + path.turn() * step * (i + 0.5) + turnAt(x, y, transform);
				x += step * Math.cos(angle);
				y += step * Math.sin(angle);
				since += step;
				if (since >= next && i < steps - 1) {
					points.add(new double[] { x, y });
					since = 0;
					next = nextPoint(path, spacing, unit, true);
				}
			}
		}
		if (points.isEmpty() || Math.hypot(x - points.get(0)[0], y - points.get(0)[1]) > 0.5 * unit) {
			points.add(new double[] { x, y });
		}
		final double[] xs = new double[points.size()], ys = new double[points.size()];
		for (int i = 0; i < xs.length; i++) {
			xs[i] = points.get(i)[0];
			ys[i] = points.get(i)[1];
		}
		return new Ring(xs, ys);
	}

	private double nextPoint(Path path, double spacing, double unit, boolean bent) {
		final double turn = Math.abs(path.turn());
		// On a small curve points are closer, so that it doesn't become a square
		final double most = turn == 0 ? Double.MAX_VALUE : 0.4 / turn;
		if (spacing < 0) {
			return Math.max(-spacing * path.length() * layoutRandom.range(0.7, 1.3), Math.min(20 * unit, most));
		}
		if (spacing < 8) {
			// Within a tenth of a pixel of the curve
			return turn == 0 && !bent ? Double.MAX_VALUE : Math.min(spacing * unit, turn == 0 ? most : Math.sqrt(0.8 * unit / turn));
		}
		return Math.min(spacing * unit, most);
	}

	/** Returns a distance that's no more than a pixel, before any pixel density. It's 1 unless the sketch is scaled up. */
	private double unit(Affine transform) {
		return 1 / Math.max(1, transform.maxScale() / canvas().pixelDensity);
	}

	private void wash(List<Ring> polygon) {
		final PGraphics g = canvas();
		compositor.washes(g, s.washColor).add(polygon, Canvas.transform(g), s.washOpacity / 255, 4, false);
	}

	private void watercolour(List<Ring> polygon) {
		final Ring ring = polygon.get(0);
		if (ring.size() < 3 || s.fillOpacity == 0) {
			return;
		}
		final PGraphics g = canvas();
		final FillMask mask = compositor.fill(g);
		try {
			compositor.paint(new Bleed(ring, false, s, random, seedHash).draw(polygon.subList(1, polygon.size()), Canvas.transform(g),
					g.pixelDensity, seedHash, mask));
		} finally {
			mask.clear();
		}
	}

	private void hatchLines(List<Ring> shape, boolean overlaps) {
		final List<Hatching.Line> lines = Hatching.lines(shape, overlaps, s.hatchDistance, s.hatchAngle, s.hatchRandomness,
				s.hatchContinuous, s.hatchGradient, random);
		final State before = s;
		s = s.copy();
		s.stroke = before.stroke || s.hatchBrush != null;
		if (s.hatchBrush != null) {
			s.brush = s.hatchBrush;
			s.strokeColor = s.hatchColor;
		}
		try {
			for (Hatching.Line line : lines) {
				if (s.hatchBrush != null) {
					s.strokeWeight = s.hatchWeight * random.range(0.9, 1.1);
				}
				line(line.x1(), line.y1(), line.x2(), line.y2());
			}
		} finally {
			s = before;
		}
	}

	private void mass(List<Ring> shape, boolean overlaps) {
		final State before = s;
		s = s.copy();
		s.stroke = true;
		s.brush = s.massBrush;
		s.strokeColor = s.massColor;
		s.strokeWeight = 1;
		try {
			mass(shape, overlaps, s.massOptions);
		} finally {
			s = before;
		}
	}

	private void mass(List<Ring> shape, boolean overlaps, MassOptions options) {
		if (options.scribble) {
			s.field = null; // these are wobbly enough
		} else {
			wiggle(2 - options.precision);
		}
		if (options.outline) {
			for (Ring ring : shape) {
				sides(ring, true);
			}
		}
		new Mass(options, overlaps, layoutRandom, noise, new Mass.Pen() {
			@Override
			public void arc(double x, double y, double radius, double start, double sweep) {
				arcStroke(x, y, radius, start, sweep);
			}

			@Override
			public void line(List<double[]> points) {
				final Plot.Spline spline = new Plot.Spline(points.toArray(new double[0][]), 0, false, 1);
				stroke(spline.plot.paths(spline.startX, spline.startY, 1));
			}
		}).fill(shape, brushes.get(s.brush).scatter, random);
	}

	/** Draws a path with the current brush. */
	private void stroke(List<Path> paths) {
		if (paths.isEmpty()) {
			return;
		}
		final Path last = paths.get(paths.size() - 1);
		final double length = last.start() + last.length();
		final BrushParams brush = brushes.get(s.brush);
		final double spacing = brush.spacing;
		if (length == 0) {
			return;
		}
		if (!(length / spacing <= MOST_STEPS) || !Double.isFinite(paths.get(0).x()) || !Double.isFinite(paths.get(0).y())) {
			throw new IllegalArgumentException("A stroke can't be drawn from (" + paths.get(0).x() + ", " + paths.get(0).y()
					+ ") with a length of " + length + ".");
		}
		final PGraphics g = canvas();
		final Affine transform = Canvas.transform(g);
		final int steps = (int) Math.round(length / spacing);

		final int seed = (int) (long) (random.next() * 999999 * 4294.967);
		final Pressure.Along pressure = brush.pressure.vary(random, length);
		double alpha = brush.opacity;
		if (brush.type == Type.MARKER || brush.type == Type.STAMP) {
			alpha /= Math.min(s.strokeWeight, 1.3);
		}
		if (brush.noise > 0) {
			alpha *= Math.max(0, 1 + random.gaussian(0, 0.1 * brush.noise));
		}
		final Stroke stroke = new Stroke(seed, alpha, s.strokeWeight, brush.weight, brush.scatter, brush.sharpness, brush.grain, pressure);
		final Setup setup = new Setup(brush.type, brush.rotation, brush.tip, brush.nibAngle, brush.nibThickness, transform, s.clip,
				g.pixelDensity, seedHash & 0xffff);
		final StrokeMask mask = compositor.strokes(g, s.strokeColor);

		final List<Path> pieces = s.field != null ? bent(paths, steps, spacing, transform) : paths;
		final boolean caps = brush.endCaps && setup.type() != Type.PENCIL && setup.type() != Type.SPRAY;
		int hash = 0;
		if (caps) {
			// These are drawn first, as they're for ink that soaks in rather than covering the line
			final Path end = pieces.get(pieces.size() - 1);
			hash = cap(mask, setup, stroke, pieces.get(0), 0, 0, hash);
			cap(mask, setup, stroke, end, steps * spacing, steps * spacing - end.start(), hash + steps);
		}
		for (int i = 0; i < pieces.size(); i++) {
			final Path piece = pieces.get(i);
			final int from = stepAt(piece.start(), spacing);
			final int to = i == pieces.size() - 1 ? steps : Math.min(steps, stepAt(piece.start() + piece.length(), spacing));
			if (to > from) {
				mask.add(setup, new Piece(stroke, piece, from, to - from, spacing, hash + from, 1, 0, 0));
			}
		}
	}

	private static int stepAt(double distance, double spacing) {
		return (int) Math.ceil(distance / spacing - 1e-6);
	}

	/**
	 * Leaves more ink at an end of a stroke, where the brush rests.
	 *
	 * @param distance from the start of the stroke
	 * @param along    the distance from the start of the path
	 * @return the number of marks
	 */
	private static int cap(StrokeMask mask, Setup setup, Stroke stroke, Path path, double distance, double along, int hash) {
		final double pressure = stroke.pressure().at(distance) * path.pressureAt(along);
		final Path point = new Path(path.xAt(along), path.yAt(along), path.heading() + path.turn() * along, 0, 0, 0, 1, 0);
		final boolean marker = setup.type() == Type.MARKER;
		final int marks = marker ? 9 : 4;
		mask.add(setup, new Piece(stroke, point, 0, marks, 0, hash, marker ? 8 : 2, pressure * (marker ? 0.85 : 0.1),
				pressure * (marker ? 1.15 : 0.5)));
		return marks;
	}

	/** Returns a path as it is bent by the field, in short lines. */
	private List<Path> bent(List<Path> paths, int steps, double spacing, Affine transform) {
		final int each = (int) Math.max(1, Math.min(40, Math.round(4 * unit(transform) / spacing)));
		final List<Path> bent = new ArrayList<>(steps / each + 1);
		double x = paths.get(0).x(), y = paths.get(0).y();
		double pressure = paths.get(0).pressure();
		int p = 0;
		for (int step = 0; step == 0 || step < steps; step += each) {
			final double start = step * spacing;
			final double length = Math.max(1, Math.min(each, steps - step)) * spacing;
			final double middle = start + length / 2;
			while (p + 1 < paths.size() && paths.get(p + 1).start() <= middle) {
				p++;
			}
			final Path path = paths.get(p);
			final double along = middle - path.start();
			final double angle = path.heading() + path.turn() * along + turnAt(x, y, transform);
			// Which path the end is on, as the pressure there is what matters
			int q = p;
			while (q + 1 < paths.size() && paths.get(q + 1).start() <= start + length) {
				q++;
			}
			final Path last = paths.get(q);
			final double end = last.pressureAt(Math.min(start + length - last.start(), last.length()));
			bent.add(new Path(x, y, angle, 0, start, length, pressure, (end - pressure) / length));
			pressure = end;
			x += length * Math.cos(angle);
			y += length * Math.sin(angle);
		}
		return bent;
	}
}
