package com.github.micycle1.brush;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.DoubleSupplier;

/** The flow fields. Each is a grid of angles, that extends to half of the canvas's size beyond its edges. */
final class FieldGrids {

	private interface Generator {
		/** Fills a grid with angles in degrees, column by column. */
		void generate(Grid grid, double time);
	}

	/** Angles are in degrees, clockwise. */
	private static final class Grid {
		final int columns, rows;
		final float[] angles;

		Grid(int columns, int rows) {
			this.columns = columns;
			this.rows = rows;
			angles = new float[columns * rows];
		}

		interface Cell {
			double angle(int column, int row);
		}

		void fill(Cell cell) {
			for (int c = 0; c < columns; c++) {
				for (int r = 0; r < rows; r++) {
					angles[c * rows + r] = (float) cell.angle(c, r);
				}
			}
		}
	}

	private final Map<String, Generator> generators = new LinkedHashMap<>();
	/** Canvases of this many sizes keep their fields. */
	private static final int SIZES = 4;

	private record Size(int width, int height) {
	}

	private final Map<Size, Map<String, Grid>> sizes = new LinkedHashMap<>(16, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<Size, Map<String, Grid>> eldest) {
			return size() > SIZES;
		}
	};
	/** Those of the current size. */
	private Map<String, Grid> grids = new LinkedHashMap<>();
	/** When each field was last refreshed for. */
	private final Map<String, Double> times = new HashMap<>();
	private Rng random;
	private Simplex noise;
	private int width, height;
	private double resolution;

	FieldGrids(Rng random, Simplex noise) {
		reseed(random, noise);
		addStandard();
	}

	/** The fields are generated again when they're next used. */
	void reseed(Rng random, Simplex noise) {
		this.random = random;
		this.noise = noise;
		sizes.values().forEach(Map::clear);
	}

	void resize(int width, int height) {
		if (width != this.width || height != this.height) {
			this.width = width;
			this.height = height;
			resolution = width * 0.01;
			grids = sizes.computeIfAbsent(new Size(width, height), size -> new LinkedHashMap<>());
		}
	}

	void add(String name, FlowField field) {
		generators.put(name, (grid, time) -> grid.fill((c, r) -> Math.toDegrees(
				field.angle((float) (c * resolution - 0.5 * width), (float) (r * resolution - 0.5 * height), (float) time))));
		times.remove(name);
		sizes.values().forEach(grids -> grids.remove(name));
	}

	String[] names() {
		return generators.keySet().toArray(new String[0]);
	}

	void check(String name) {
		if (!generators.containsKey(name)) {
			throw new IllegalArgumentException("There is no field called \"" + name + "\". There are: " + String.join(", ", names()) + ".");
		}
	}

	void refresh(String name, double time) {
		times.put(name, time);
		sizes.values().forEach(grids -> grids.remove(name));
		generate(name, time);
	}

	private void generate(String name, double time) {
		final Grid grid = new Grid((int) Math.round(2 * width / resolution), (int) Math.round(2 * height / resolution));
		generators.get(name).generate(grid, time);
		grids.put(name, grid);
	}

	/** Returns the angle at a point on the canvas, in radians. It's 0 beyond the field. */
	double angle(String name, double x, double y) {
		Grid grid = grids.get(name);
		if (grid == null) {
			generate(name, times.getOrDefault(name, 0d));
			grid = grids.get(name);
		}
		final long column = Math.round((x + 0.5 * width) / resolution);
		final long row = Math.round((y + 0.5 * height) / resolution);
		return column >= 0 && row >= 0 && column < grid.columns && row < grid.rows
				? Math.toRadians(grid.angles[(int) column * grid.rows + (int) row])
				: 0;
	}

	private static double sin(double degrees) {
		return Math.sin(Math.toRadians(degrees));
	}

	private static double cos(double degrees) {
		return Math.cos(Math.toRadians(degrees));
	}

	private void addStandard() {
		// Like an unsteady hand
		generators.put(Fields.HAND.key, (grid, t) -> {
			final double frequency = random.range(0.2, 0.8);
			final int amount = random.rangeInt(5, 10);
			grid.fill((c, r) -> 0.2 * 0.5 * amount * sin(frequency * r * c + random.rangeInt(15, 25)) * cos(t)
					+ noise.at(c, r) * amount * 0.7);
		});
		// Broad smooth curves
		generators.put(Fields.CURVED.key, (grid, t) -> {
			final int range = random.rangeInt(-10, 10) * (random.rangeInt(0, 100) % 2 == 0 ? -1 : 1);
			grid.fill((c, r) -> 3 * range * (2 * noise.at(c * 0.02 + t * 0.03, r * 0.02 + t * 0.03) - 1));
		});
		// Angles that alternate, like wickerwork
		generators.put(Fields.ZIGZAG.key, (grid, t) -> {
			final double turn = (random.rangeInt(-30, -15) + Math.abs(44 * sin(t))) * (random.rangeInt(0, 100) % 2 == 0 ? -1 : 1);
			final double[] next = { turn, 0 }; // the next change of angle, and the angle
			final DoubleSupplier step = () -> {
				final double angle = next[1];
				next[1] += next[0];
				next[0] = -next[0];
				return angle;
			};
			for (int c = 0; c < grid.columns; c++) {
				for (int r = 0; r < grid.rows; r++) {
					grid.angles[c * grid.rows + r] = (float) step.getAsDouble();
				}
				step.getAsDouble();
			}
		});
		generators.put(Fields.WAVES.key, (grid, t) -> {
			final double across = random.rangeInt(10, 15) + 5 * sin(t);
			final double down = random.rangeInt(3, 6) + 3 * cos(t);
			final int amount = random.rangeInt(20, 35);
			grid.fill((c, r) -> sin(across * c) * amount * cos(r * down) + random.rangeInt(-3, 3));
		});
		// Dense ripples
		generators.put(Fields.SEABED.key, (grid, t) -> {
			final double frequency = random.range(0.4, 0.8);
			final int amount = random.rangeInt(18, 26);
			grid.fill((c, r) -> 1.1 * amount * sin(frequency * r * c + random.rangeInt(15, 20)) * cos(t));
		});
		// Whirls around several points
		generators.put(Fields.SPIRAL.key, (grid, t) -> {
			final double[] x = new double[random.rangeInt(5, 10)], y = new double[x.length];
			final int direction = random.rangeInt(0, 2) * 2 - 1;
			final double inwards = Math.toRadians(random.rangeInt(65, 80));
			final double cos = Math.cos(inwards), sin = Math.sin(inwards);
			Arrays.setAll(x, i -> {
				final double at = random.range(0.1, 0.9) * grid.columns;
				y[i] = random.range(0.1, 0.9) * grid.rows;
				return at;
			});
			grid.fill((c, r) -> {
				double sumX = 0, sumY = 0;
				for (int i = 0; i < x.length; i++) {
					final double dx = c - x[i], dy = r - y[i];
					final double weight = 1 / (dx * dx + dy * dy + 1);
					// The direction from here, turned by that angle
					final double distance = Math.sqrt(dx * dx + dy * dy);
					final double ux = distance > 0 ? dx / distance : 1, uy = distance > 0 ? dy / distance : 0;
					sumX += weight * (ux * cos - uy * sin);
					sumY += weight * direction * (uy * cos + ux * sin);
				}
				return Math.toDegrees(Math.atan2(sumY, sumX));
			});
		});
		// Stripes, as if raked
		generators.put(Fields.COLUMNS.key, (grid, t) -> {
			final int frequency = random.rangeInt(3, 8);
			final int amount = random.rangeInt(25, 45);
			grid.fill((c, r) -> sin(c * frequency) * amount);
		});
	}
}
