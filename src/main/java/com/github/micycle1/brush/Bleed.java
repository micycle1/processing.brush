package com.github.micycle1.brush;

import java.util.ArrayList;
import java.util.List;

import com.github.micycle1.brush.Spectral.Pigment;
import com.github.micycle1.brush.Watercolour.Look;
import com.github.micycle1.brush.Watercolour.Spot;

/**
 * Makes the layers of a watercolour fill: copies of its polygon, each with edges that have
 * been roughened over and over so that they spread. This is Tyler Hobbs' method.
 */
final class Bleed {

	/** The steps in which layers are roughened, and how many of these are painted. */
	private static final int SCHEDULE = 20, LAYERS = 7;
	private static final int MOST_VERTICES = 2024;
	private static final int POOL = 512;

	private final Rng random;
	private final State s;
	private final Ring shape;
	private final double mostVertices;
	/** Random amounts, by which edges spread, and by which that changes. */
	private final double[] reach, drift;
	/** The middle of the shape, moved at random. */
	private double middleX, middleY;
	private double size;
	/** Whether the edges move into the shape. */
	private final boolean shrinks;

	/** @param hole whether the shape is a hole, that paint surrounds */
	Bleed(Ring shape, boolean hole, State s, Rng random, int seedHash) {
		this.shape = shape;
		this.s = s;
		this.random = random;
		shrinks = hole != s.bleedInwards;
		final String seed = Integer.toUnsignedString(seedHash);
		reach = new Rng(seed + ":fill-reach").gaussians(POOL, 0.5, 0.2);
		drift = new Rng(seed + ":fill-drift").gaussians(POOL, 0, 0.02);
		mostVertices = MOST_VERTICES * Math.max(0.2, 2 * s.bleed);
	}

	/**
	 * Draws the layers into a mask.
	 *
	 * @param holes     rings that aren't filled
	 * @param transform to pixels
	 * @return how to paint them
	 */
	Look draw(List<Ring> holes, Affine transform, double density, int seedHash, FillMask mask) {
		final Layer first = first(shape);
		final Look look = new Look();

		final double opacity = 2 * (s.fillOpacity / 255) * (1 + s.texture / 2) * SCHEDULE / LAYERS;
		final double darker = random.range(0.15, 0.7);
		Layer layer = first.grow(1);
		final Layer sparse = first.sparse(0.1).grow(1).sparse(0.75).flipped();
		final List<Layer> holeLayers = new ArrayList<>();
		Layer[] layers = null;
		int painted = 0;
		for (int i = 0; i < SCHEDULE; i++) {
			if (i % 4 == 0) {
				layer = layer.grow(1);
			}
			if (i % 2 == 0) {
				layers = new Layer[] { layer.grow(1), layer.grow(0.7 - 0.0125 * i), layer.grow(0.4 - 0.0125 * i) };
			}
			if (i != Math.round((double) painted * SCHEDULE / LAYERS)) {
				continue;
			}
			painted++;
			if (holeLayers.isEmpty()) {
				for (Ring hole : holes) {
					// Paint spreads into it. It's split as often as the shape, or long edges would move too far.
					Layer around = new Bleed(hole, true, s, random, seedHash).first(hole).flipped();
					for (int split = 0; split < 4; split++) {
						around = around.grow(1);
					}
					holeLayers.add(around);
				}
			}
			for (int k = 0; k < 3; k++) {
				// The first is never trimmed, so it defines the edge
				mask.add(polygon(layers[k].grow(999), holeLayers), transform, opacity / 100, 2, k == 0);
			}
			if (s.scatter) {
				mask.add(polygon(sparse.grow(999).flipped(), holeLayers), transform, opacity * s.texture * 3 / 100, 2, false);
			}
			mask.add(polygon(layer.grow(darker).grow(999), holeLayers), transform, opacity / 100, 2, false);
		}
		choose(look, transform, density, opacity / 100);
		look.paperSeed = seedHash & 0xffff;
		return look;
	}

	private List<Ring> polygon(Layer layer, List<Layer> holes) {
		final List<Ring> rings = new ArrayList<>(1 + holes.size());
		rings.add(new Ring(layer.x, layer.y));
		for (Layer hole : holes) {
			final Layer grown = hole.grow(999);
			rings.add(new Ring(grown.x, grown.y));
		}
		return rings;
	}

	/** Decides how this fill looks. */
	private void choose(Look look, Affine t, double density, double opacity) {
		double flowX, flowY, flow;
		if (Double.isNaN(s.bleedAngle)) {
			final double angle = random.range(0, 2 * Math.PI);
			flowX = Math.cos(angle);
			flowY = -Math.sin(angle);
			flow = 0.4;
		} else {
			flowX = Math.cos(s.bleedAngle);
			flowY = Math.sin(s.bleedAngle);
			flow = 1;
		}
		final double tx = t.a() * flowX + t.c() * flowY, ty = t.b() * flowX + t.d() * flowY;
		final double length = Math.hypot(tx, ty) > 0 ? Math.hypot(tx, ty) : 1;

		look.level = 2.2 * LAYERS / 5 * FillMask.paint(opacity);
		look.radius = size * t.meanScale();
		look.sigma = Math.min(Math.max(look.radius * 0.07, 3 * density), 18 * density);
		look.density = density;

		// Features appear on only some fills, more often if they're wetter
		final double wet = Math.min(Math.max(s.bleed * 2, 0.15), 1);
		double poolX = tx / length, poolY = ty / length;
		if (flow < 1) {
			final double angle = random.range(0, 2 * Math.PI);
			poolX = Math.cos(angle);
			poolY = Math.sin(angle);
		}
		if (random.next() < 0.25 + 0.3 * wet) {
			look.pool = new Spot(poolX, poolY, random.range(0.1, 0.5), random.range(0.8, 2.5));
		}
		if (random.next() < 0.15 + 0.35 * wet) {
			look.drop = spot(0, 0.5, 0.15, 0.32, 0.7, 1.8);
		}
		if (random.next() < 0.5 * (wet - 0.15)) {
			look.bloom = spot(0.2, 0.6, 0.2, 0.4, 0.5, 1);
		}
		look.x = t.x(middleX, middleY);
		look.y = t.y(middleX, middleY);
		look.seed = (int) random.range(0, 65536);
		look.rim = s.border;
		look.granulation = s.texture;
		look.reticulation = random.next() < s.texture * s.texture ? random.range(0.4, 1) : 0;
		look.drift = 0.3 + 0.4 * s.bleed;
		look.softness = s.softness;
		look.opacity = Math.min(Math.max(s.fillOpacity / 255, 0), 1);
		final Pigment[] pigments = Pigment.split(s.fillColor, 30 * s.split);
		look.warm = pigments[0];
		look.cool = pigments[1];
		look.flowX = flow * tx / length;
		look.flowY = flow * ty / length;
		look.lostEdges = random.next() < 0.3 + 0.5 * wet ? random.range(0.6, 1) : 0;
		look.wetness = Math.min(0.4 + 1.2 * s.bleed, 1);
	}

	private Spot spot(double near, double far, double smallest, double largest, double weakest, double strongest) {
		final double angle = random.range(0, 2 * Math.PI);
		final double distance = random.range(near, far);
		return new Spot(distance * Math.cos(angle), distance * Math.sin(angle), random.range(smallest, largest),
				random.range(weakest, strongest));
	}

	/** Prepares a polygon to be grown. */
	private Layer first(Ring polygon) {
		final int n = polygon.size();
		final double chance = random.range(0, 75);
		final int fluid = (int) (n * 0.25 * (chance < 5 ? 1 : chance < 15 ? 2 : 3));
		// A strong bleed also reaches further
		final double strength = s.bleed * (1 + s.bleed);
		final double[] spread = new double[n];
		for (int i = 0; i < n; i++) {
			spread[i] = (i > fluid ? 1 : 0.3) * random.range(0.85, 1.4) * strength;
		}
		final int start = Double.isNaN(s.bleedAngle) ? random.rangeInt(0, n) : upstream(polygon);
		final double[] x = new double[n], y = new double[n];
		for (int i = 0; i < n; i++) {
			x[i] = polygon.x[(i + start) % n];
			y[i] = polygon.y[(i + start) % n];
		}

		// Find the centre
		double centreX = 0, centreY = 0;
		double area = 0;
		if (n >= 8) {
			for (int i = 0; i < n; i++) {
				final int j = i + 1 < n ? i + 1 : 0;
				final double cross = x[i] * y[j] - x[j] * y[i];
				area += cross;
				centreX += (x[i] + x[j]) * cross;
				centreY += (y[i] + y[j]) * cross;
			}
			centreX = area != 0 ? centreX / (3 * area) : x[0];
			centreY = area != 0 ? centreY / (3 * area) : y[0];
		} else {
			for (int i = 0; i < n; i++) {
				centreX += x[i] / n;
				centreY += y[i] / n;
			}
		}
		double left = x[0], right = x[0], top = y[0], bottom = y[0];
		for (int i = 1; i < n; i++) {
			left = Math.min(left, x[i]);
			right = Math.max(right, x[i]);
			top = Math.min(top, y[i]);
			bottom = Math.max(bottom, y[i]);
		}
		if (!(centreX >= left && centreX <= right && centreY >= top && centreY <= bottom)) {
			// Its parts go around in opposite directions, like those of a figure of eight
			centreX = (left + right) / 2;
			centreY = (top + bottom) / 2;
		}
		double sizeX = 0, sizeY = 0;
		for (int i = 0; i < n; i++) {
			sizeX = Math.max(sizeX, Math.abs(centreX - x[i]));
			sizeY = Math.max(sizeY, Math.abs(centreY - y[i]));
		}
		size = Math.max(sizeX, sizeY);

		// Which side of each edge is outside: cast a ray from it, and count what it crosses
		final boolean[] outwards = new boolean[n];
		Parallel.run(n, n > 300, i -> {
			final int next = i + 1 < n ? i + 1 : 0;
			final double edgeX = x[next] - x[i], edgeY = y[next] - y[i];
			final double fromX = x[i] + edgeX / 2, fromY = y[i] + edgeY / 2;
			int crossed = 0;
			for (int j = 0; j < n; j++) {
				final int k = j + 1 < n ? j + 1 : 0;
				final double sideX = polygon.x[k] - polygon.x[j], sideY = polygon.y[k] - polygon.y[j];
				final double cross = sideY * edgeY + sideX * edgeX;
				if (cross == 0) {
					continue;
				}
				// The ray is in the direction (edgeY, -edgeX)
				final double gapX = fromX - polygon.x[j], gapY = fromY - polygon.y[j];
				final double alongSide = (edgeY * gapY + edgeX * gapX) / cross;
				final double alongRay = (sideX * gapY - sideY * gapX) / cross;
				if (alongSide >= 0 && alongSide <= 1 && alongRay < -1e-9) {
					crossed++;
				}
			}
			outwards[i] = crossed % 2 == 0;
		});
		middleX = centreX + random.range(-0.6, 0.6) * sizeX;
		middleY = centreY + random.range(-0.6, 0.6) * sizeY;
		return new Layer(x, y, spread, outwards);
	}

	/** Whether a point doesn't leave the shape as it moves. */
	private boolean staysInside(double x, double y, double moveX, double moveY) {
		if ((shape.winding(x + moveX, y + moveY) & 1) == 0) {
			return false;
		}
		for (int i = 0, j = shape.size() - 1; i < shape.size(); j = i++) {
			final double sideX = shape.x[i] - shape.x[j], sideY = shape.y[i] - shape.y[j];
			final double cross = moveX * sideY - moveY * sideX;
			if (cross != 0) {
				final double gapX = shape.x[j] - x, gapY = shape.y[j] - y;
				final double alongMove = (gapX * sideY - gapY * sideX) / cross;
				final double alongSide = (gapX * moveY - gapY * moveX) / cross;
				// It might start on the edge
				if (alongMove > 1e-6 && alongMove < 1 && alongSide >= 0 && alongSide <= 1) {
					return false;
				}
			}
		}
		return true;
	}

	/** The point that paint runs away from. */
	private int upstream(Ring polygon) {
		int best = 0;
		double least = Double.MAX_VALUE;
		for (int i = 0; i < polygon.size(); i++) {
			final double along = polygon.x[i] * Math.cos(s.bleedAngle) + polygon.y[i] * Math.sin(s.bleedAngle);
			if (along < least) {
				least = along;
				best = i;
			}
		}
		return best;
	}

	/** A polygon, with how far each of its edges spreads, and to which side. */
	private final class Layer {

		final double[] x, y, spread;
		final boolean[] outwards;

		Layer(double[] x, double[] y, double[] spread, boolean[] outwards) {
			this.x = x;
			this.y = y;
			this.spread = spread;
			this.outwards = outwards;
		}

		Layer flipped() {
			final boolean[] flipped = new boolean[outwards.length];
			for (int i = 0; i < flipped.length; i++) {
				flipped[i] = !outwards[i];
			}
			return new Layer(x, y, spread, flipped);
		}

		/** Cuts off part of the polygon, leaving a proportion of its points. */
		private Layer trimmed(double proportion) {
			final int n = x.length;
			if (proportion >= 1 || proportion < 0 || n <= 8) {
				return this;
			}
			final int cut = (int) ((1 - proportion) * n);
			final int start = (int) (n / 2d - cut / 2d);
			final int end = start + cut;
			final int before = (start - 1 + n) % n, after = end % n;
			final double cutX = x[after] - x[before], cutY = y[after] - y[before];
			final double length = Math.hypot(cutX, cutY);

			// Points along the cut are about as far apart as others, bowed and jittered so that
			// it isn't straight
			final int sampled = start >= 2 ? (int) random.range(0, start - 1) : end < n - 1 ? end : 0;
			final double spacing = Math.max(1, Math.hypot(x[(sampled + 1) % n] - x[sampled], y[(sampled + 1) % n] - y[sampled]));
			final int added = (int) Math.max(2, Math.ceil(length / spacing * 0.05));
			final int size = n - cut + added;
			final Layer trimmed = new Layer(new double[size], new double[size], new double[size], new boolean[size]);
			copyTo(trimmed, 0, 0, start);
			copyTo(trimmed, end, start + added, n - end);
			final double jitter = length * 0.06;
			final double bow = random.range(0, 0.2) * Math.signum(cutX * (middleY - y[before]) - cutY * (middleX - x[before]));
			for (int k = 0; k < added; k++) {
				final double t = (k + 1d) / (added + 1);
				final double sag = bow * Math.sin(Math.PI * t);
				final int i = start + k;
				trimmed.x[i] = x[before] + cutX * t - cutY * sag + random.range(-jitter, jitter);
				trimmed.y[i] = y[before] + cutY * t + cutX * sag + random.range(-jitter, jitter);
				trimmed.spread[i] = random.range(0.3, 0.5);
				trimmed.outwards[i] = outwards[start % n];
			}
			return trimmed;
		}

		private void copyTo(Layer other, int from, int to, int count) {
			System.arraycopy(x, from, other.x, to, count);
			System.arraycopy(y, from, other.y, to, count);
			System.arraycopy(spread, from, other.spread, to, count);
			System.arraycopy(outwards, from, other.outwards, to, count);
		}

		/** Returns a polygon with a proportion of the points, moving in any that are outside of the shape. */
		Layer sparse(double proportion) {
			final int n = x.length;
			final int kept = Math.max(3, (int) (n * proportion));
			final double step = (double) n / kept;
			final Layer sparse = new Layer(new double[kept], new double[kept], new double[kept], new boolean[kept]);
			for (int i = 0; i < kept; i++) {
				final int j = (int) (i * step + random.range(0, step * 0.8)) % n;
				sparse.x[i] = x[j];
				sparse.y[i] = y[j];
				if ((shape.winding(x[j], y[j]) & 1) == 0) {
					sparse.x[i] = middleX + (x[j] - middleX) * random.range(0.3, 0.6);
					sparse.y[i] = middleY + (y[j] - middleY) * random.range(0.3, 0.6);
				}
				sparse.spread[i] = spread[j];
				sparse.outwards[i] = !outwards[j];
			}
			return sparse;
		}

		/**
		 * Splits every edge in two, moving the new point to one side.
		 *
		 * @param proportion of the points to trim the polygon to first. 999 is for a layer's
		 *                   last growth, which is by the same amount everywhere.
		 */
		Layer grow(double proportion) {
			final Layer from = trimmed(proportion);
			final int n = from.x.length;
			final double sideways = s.bleedInwards ? 90 : -90;
			final boolean last = proportion == 999;
			final double lastAmount = last ? random.range(0.6, 0.8) : 0;
			// The polygon's own points are always kept, as they might be corners
			final int step = 2 * n > mostVertices ? 2 : 1;
			final int points = 2 * n / step;
			final Layer grown = new Layer(new double[points], new double[points], new double[points], new boolean[points]);
			for (int i = 0; i < n; i++) {
				final int next = i + 1 < n ? i + 1 : 0;
				final double amount = last ? lastAmount : from.spread[i];
				final double sideX = from.x[next] - from.x[i], sideY = from.y[next] - from.y[i];
				double newX = from.x[i] + sideX / 2, newY = from.y[i] + sideY / 2;
				double newSpread = from.spread[i];
				if (amount >= 0.05) {
					final double angle = Math.toRadians((from.outwards[i] ? sideways : -sideways) + random.range(-1, 1) * 5);
					final double cos = Math.cos(angle), sin = Math.sin(angle);
					final double distance = reach[(int) (random.next() * POOL)] * random.range(0.65, 1.35) * amount;
					newSpread += drift[(int) (random.next() * POOL)];
					final double moveX = (cos * sideX + sin * sideY) * distance, moveY = (cos * sideY - sin * sideX) * distance;
					// If it goes into the shape it mustn't come out on the other side. Small steps can't.
					if (!shrinks || Math.hypot(moveX, moveY) < 0.02 * size || staysInside(newX, newY, moveX, moveY)) {
						newX += moveX;
						newY += moveY;
					}
				}
				grown.set(2 * i / step, from.x[i], from.y[i], from.spread[i], from.outwards[i]);
				if (step == 1) {
					grown.set(2 * i + 1, newX, newY, newSpread, from.outwards[i]);
				}
			}
			return grown;
		}

		private void set(int i, double px, double py, double amount, boolean out) {
			x[i] = px;
			y[i] = py;
			spread[i] = amount;
			outwards[i] = out;
		}
	}
}
