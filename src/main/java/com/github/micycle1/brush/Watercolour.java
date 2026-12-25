package com.github.micycle1.brush;

import static com.github.micycle1.brush.StrokeMask.smoothstep;

import java.util.Arrays;

import com.github.micycle1.brush.Spectral.Mixer;
import com.github.micycle1.brush.Spectral.Pigment;

/**
 * Turns the layers of a fill into watercolour paint: an edge that dries dark or feathers
 * out, pigment that settles into the paper, blooms, and so on.
 */
final class Watercolour {

	/** How one fill looks. Positions and directions are in pixels, unless otherwise mentioned. */
	static final class Look {
		/** The paint is a mix of two pigments, that separate. */
		Pigment warm, cool;
		/** The middle of the shape, and its size. */
		double x, y, radius;
		int seed, paperSeed;
		double density;
		/** Size of the blur that smooths the paint. */
		double sigma;
		/** The amount of outline paint that is the edge. */
		double level;
		double opacity;
		/** How wet the edge stays, from 0 (crisp) to 1. */
		double softness;
		/** Strengths, from 0 to 1. */
		double rim, granulation, reticulation, drift, lostEdges;
		/** Which way the paint ran. It's shorter if it hardly did. */
		double flowX, flowY;
		/** Features that a fill might have. They're placed relative to its middle, in radii. */
		Spot bloom, drop, pool;
		/** How wet the paper is left, from 0 to 1. */
		double wetness;
	}

	/** @param x position, or a direction for a pool */
	record Spot(double x, double y, double size, double strength) {
	}

	/** Size of the paper's grain, in the sketch's pixels. */
	private static final float GRAIN = 1.26f;
	/** How much of the paper's wetness is left after each fill. */
	private static final float WET_KEPT = 0.45f;

	private final int width, height;

	/** These are at half the resolution of the canvas. */
	private final int halfWidth, halfHeight;
	private final float[] blurredPaint, blurredOutline, blurredInside, scratch;
	/** How wet earlier fills have left the paper, and which fill it was (as a product, so that it can be interpolated). */
	private final float[] wetness, wetFill;
	private int fills;
	private boolean wet;

	Watercolour(int width, int height) {
		this.width = width;
		this.height = height;
		halfWidth = Math.max(1, (width + 1) / 2);
		halfHeight = Math.max(1, (height + 1) / 2);
		final int size = halfWidth * halfHeight;
		blurredPaint = new float[size];
		blurredOutline = new float[size];
		blurredInside = new float[size];
		scratch = new float[size];
		wetness = new float[size];
		wetFill = new float[size];
	}

	/** Lets the paper dry, so that the next fill doesn't run into those before it. */
	void dry() {
		if (wet) {
			Arrays.fill(wetness, 0);
			Arrays.fill(wetFill, 0);
			wet = false;
		}
		fills = 0;
	}

	/** Paints the fill in the mask. The canvas must be loaded for {@link #reach} around it. */
	void paint(FillMask mask, Look look, Canvas canvas, Rect region) {
		fills++;
		blur(mask, look, region);

		// The edge is where the blurred outline paint crosses a level, that wobbles
		final float[] field = new float[region.width() * region.height()];
		Parallel.rows(region, (y0, y1) -> {
			final Noise.Fractal fine = new Noise.Fractal(look.seed + 29), broad = new Noise.Fractal(look.seed + 73);
			final float level = (float) look.level, fineScale = (float) (1 / (look.density * 7));
			final float inverseRadius = (float) (1 / Math.max(look.radius, 1));
			for (int y = y0; y < y1; y++) {
				for (int x = region.x0, i = (y - region.y0) * region.width(); x < region.x1; x++, i++) {
					final float px = x + 0.5f, py = y + 0.5f;
					final float qx = (px - (float) look.x) * inverseRadius, qy = (py - (float) look.y) * inverseRadius;
					final float wobble = 1 + 0.3f * (fine.at(px * fineScale, py * fineScale) - 0.5f)
							+ 0.45f * (broad.at(qx * 3 + 41, qy * 3 + 41) - 0.5f);
					field[i] = sample(blurredOutline, x, y) - level * wobble;
				}
			}
		});
		Parallel.rows(region, (y0, y1) -> new Painter(mask, look, canvas, region, field).paint(y0, y1));
		wet(look, region);
	}

	/** How far paint can be from the pixels that the mask covers. */
	static int reach(Look look) {
		return (int) Math.ceil(3 * look.sigma) + 6;
	}

	// ---------------------------------------------------------------------------------------
	// Blur
	// ---------------------------------------------------------------------------------------

	private Rect half(Rect region) {
		return new Rect(region.x0 / 2, region.y0 / 2, (region.x1 + 1) / 2, (region.y1 + 1) / 2).padded(1, halfWidth, halfHeight);
	}

	/**
	 * Halves the mask and blurs it. Paint is only counted inside of the shape, and its share
	 * of each pixel's surroundings is found too. The outline is blurred less than the rest.
	 */
	private void blur(FillMask mask, Look look, Rect region) {
		final Rect r = half(region);
		final float level = (float) look.level;
		Parallel.rows(r, (y0, y1) -> {
			for (int y = y0; y < y1; y++) {
				final int top = Math.min(2 * y, height - 1) * width, bottom = Math.min(2 * y + 1, height - 1) * width;
				for (int x = r.x0; x < r.x1; x++) {
					final int left = Math.min(2 * x, width - 1), right = Math.min(2 * x + 1, width - 1);
					final float outline = (mask.outline[top + left] + mask.outline[top + right] + mask.outline[bottom + left]
							+ mask.outline[bottom + right]) / 4;
					final float paint = (mask.paint[top + left] + mask.paint[top + right] + mask.paint[bottom + left]
							+ mask.paint[bottom + right]) / 4;
					final float inside = smoothstep(level * 0.7f, level * 1.4f, outline);
					final int i = y * halfWidth + x;
					blurredPaint[i] = paint * inside;
					blurredOutline[i] = outline;
					blurredInside[i] = inside;
				}
			}
		});
		blur(blurredPaint, r, look.sigma / 2);
		blur(blurredInside, r, look.sigma / 2);
		blur(blurredOutline, r, look.sigma / 4);
	}

	private void blur(float[] image, Rect r, double sigma) {
		final int radius = (int) Math.ceil(3 * sigma);
		final float[] kernel = new float[radius + 1];
		double total = 0;
		for (int i = 0; i <= radius; i++) {
			kernel[i] = (float) Math.exp(-0.5 * i * i / (sigma * sigma));
			total += i == 0 ? kernel[i] : 2 * kernel[i];
		}
		for (int i = 0; i <= radius; i++) {
			kernel[i] /= (float) total;
		}
		// The weight of everything further away than each distance
		final float[] beyond = new float[radius + 1];
		for (int i = radius; i > 0; i--) {
			beyond[i - 1] = beyond[i] + kernel[i];
		}
		// The region only ends within paint at the edge of the canvas. That is taken to continue
		// beyond it, or else the shape would seem to have an edge there.
		Parallel.rows(r, (y0, y1) -> {
			for (int y = y0; y < y1; y++) {
				final int row = y * halfWidth;
				final float first = image[row + r.x0], last = image[row + r.x1 - 1];
				for (int x = r.x0; x < r.x1; x++) {
					final int left = Math.min(radius, x - r.x0), right = Math.min(radius, r.x1 - 1 - x);
					float sum = image[row + x] * kernel[0] + first * beyond[left] + last * beyond[right];
					for (int i = 1; i <= left; i++) {
						sum += image[row + x - i] * kernel[i];
					}
					for (int i = 1; i <= right; i++) {
						sum += image[row + x + i] * kernel[i];
					}
					scratch[row + x] = sum;
				}
			}
		});
		Parallel.rows(r, (y0, y1) -> {
			for (int y = y0; y < y1; y++) {
				final int row = y * halfWidth;
				for (int x = r.x0; x < r.x1; x++) {
					image[row + x] = scratch[row + x] * kernel[0];
				}
				for (int i = 1; i <= radius; i++) {
					final float k = kernel[i];
					final int above = Math.max(r.y0, y - i) * halfWidth, below = Math.min(r.y1 - 1, y + i) * halfWidth;
					for (int x = r.x0; x < r.x1; x++) {
						image[row + x] += (scratch[above + x] + scratch[below + x]) * k;
					}
				}
			}
		});
	}

	/** Reads a half-size image at a pixel of the canvas. */
	private float sample(float[] image, int x, int y) {
		// The pixel is a quarter of a half-size pixel from the centre of the one it's in
		final int ix = x >> 1, iy = y >> 1;
		final int nx = Math.min(Math.max((x & 1) == 0 ? ix - 1 : ix + 1, 0), halfWidth - 1);
		final int ny = Math.min(Math.max((y & 1) == 0 ? iy - 1 : iy + 1, 0), halfHeight - 1);
		final int row = iy * halfWidth, nextRow = ny * halfWidth;
		return (9 * image[row + ix] + 3 * (image[row + nx] + image[nextRow + ix]) + image[nextRow + nx]) / 16;
	}

	/** Leaves the paper under the fill wet. */
	private void wet(Look look, Rect region) {
		final Rect r = half(region);
		final float level = (float) look.level;
		for (int y = r.y0; y < r.y1; y++) {
			for (int i = y * halfWidth + r.x0, end = y * halfWidth + r.x1; i < end; i++) {
				final float inside = smoothstep(0.3f * level, 1.3f * level, blurredOutline[i]);
				if (inside >= 0.3f) {
					wetness[i] = (float) look.wetness * inside;
					wetFill[i] = wetness[i] * fills;
				}
			}
		}
		wet = true;
	}

	// ---------------------------------------------------------------------------------------
	// Paint
	// ---------------------------------------------------------------------------------------

	/** Paints some rows of a fill. */
	private final class Painter {

		private final FillMask mask;
		private final Look look;
		private final Canvas canvas;
		private final Rect region;
		private final float[] field;
		private final Mixer mixer = new Mixer();

		private final Noise.Paper edgePaper, paper;
		private final Noise.Fractal lostNoise, roughNoise, fingerNoise, alongNoise, driftNoise, poolNoise, branchNoise, twigNoise,
				warpNoise, laceNoise, paleNoise, frontNoise, clumpNoise, patchNoise, cellNoiseX, cellNoiseY, wallNoise;
		private final Noise zoneNoise, fineZoneNoise;

		Painter(FillMask mask, Look look, Canvas canvas, Rect region, float[] field) {
			this.mask = mask;
			this.look = look;
			this.canvas = canvas;
			this.region = region;
			this.field = field;
			edgePaper = new Noise.Paper(look.paperSeed);
			paper = new Noise.Paper(look.paperSeed);
			lostNoise = noise(67);
			roughNoise = noise(59);
			fingerNoise = noise(71);
			alongNoise = noise(83);
			driftNoise = noise(7);
			poolNoise = noise(31);
			branchNoise = noise(37);
			twigNoise = noise(39);
			warpNoise = noise(11);
			laceNoise = noise(13);
			paleNoise = noise(17);
			frontNoise = noise(19);
			clumpNoise = noise(23);
			patchNoise = noise(53);
			cellNoiseX = noise(43);
			cellNoiseY = noise(47);
			wallNoise = noise(79);
			zoneNoise = new Noise(look.seed + 89);
			fineZoneNoise = new Noise(look.seed + 97);
		}

		private Noise.Fractal noise(int offset) {
			return new Noise.Fractal(look.seed + offset);
		}

		void paint(int y0, int y1) {
			for (int y = y0; y < y1; y++) {
				for (int x = region.x0; x < region.x1; x++) {
					pixel(x, y);
				}
			}
		}

		private void pixel(int x, int y) {
			final float level = (float) look.level;
			final float outline = sample(blurredOutline, x, y);
			if (outline < 0.01f * level) {
				return;
			}
			final float density = (float) look.density;
			final float px = x + 0.5f, py = y + 0.5f;
			final float radius = (float) Math.max(look.radius, 1);
			final float qx = (px - (float) look.x) / radius, qy = (py - (float) look.y) / radius;
			final float flowX = (float) look.flowX, flowY = (float) look.flowY;

			// Distance inside of the edge, from the slope of the field
			final int f = (y - region.y0) * region.width() + x - region.x0;
			final int left = x > region.x0 ? f - 1 : f, right = x + 1 < region.x1 ? f + 1 : f;
			final int above = y > region.y0 ? f - region.width() : f, below = y + 1 < region.y1 ? f + region.width() : f;
			final float slopeX = (field[right] - field[left]) / Math.max(1, right - left);
			final float slopeY = (field[below] - field[above]) / Math.max(1, (below - above) / region.width());
			final float distance = field[f] / Math.max((float) Math.sqrt(slopeX * slopeX + slopeY * slopeY), 1e-5f);

			// Along lost edges the wash was still wet and feathered out, with no dried line. The
			// edge is always lost where it meets paint that's wet, which the pigment creeps into.
			final float wetHere = wet ? sample(wetness, x, y) : 0;
			float wetEdge = 0;
			if (wetHere > 1e-3f) {
				final float age = fills - sample(wetFill, x, y) / wetHere;
				wetEdge = smoothstep(0.1f, 0.5f, wetHere * (float) Math.pow(WET_KEPT, Math.max(age - 1, 0)));
			}
			float lost = Math.max((float) look.softness, wetEdge);
			if (look.lostEdges > 0) {
				lost = Math.max(lost, (float) look.lostEdges * smoothstep(0.45f, 0.75f, lostNoise.at(qx * 1.8f + 23, qy * 1.8f + 23)));
			}

			// Elsewhere the wash was stopped by the paper, so the edge follows its hills
			final float grain = density * GRAIN;
			final float hill = edgePaper.at(px / (grain * 3), py / (grain * 3)) - 0.5f;
			final float rough = 0.4f + 0.9f * smoothstep(0.45f, 0.7f, roughNoise.at(qx * 2.5f + 11, qy * 2.5f + 11));
			final float edge = distance - hill * rough * 2.5f * density;
			final float hard = clamp(edge + 0.5f);
			final float feather = smoothstep((0.1f - 0.09f * (float) look.softness) * level, 2.5f * level, outline);
			float soft = feather * feather;
			if (wetEdge > 0) {
				final float fingers = fingerNoise.at(px / (density * 3), py / (density * 3)) - 0.5f;
				final float creep = smoothstep(0.05f, 0.9f, outline / level + 0.8f * fingers) * smoothstep(0, 0.1f, outline / level);
				soft += (creep - soft) * wetEdge;
			}
			final float inside = hard + (soft - hard) * lost;
			if (inside <= 0) {
				return;
			}

			// The rim, where pigment was carried to the edge as the wash dried. It varies in width
			// and strength along the edge.
			final float insideShare = sample(blurredInside, x, y);
			final float along = alongNoise.at(qx * 2.2f + 3, qy * 2.2f + 3);
			final float downstream = (qx * flowX + qy * flowY) / Math.max((float) Math.sqrt(qx * qx + qy * qy), 1e-3f);
			final float strength = (0.3f + 0.7f * smoothstep(0.3f, 0.7f, along)) * Math.max(0, 1 + 0.8f * downstream);
			final float outside = clamp(2 * (1 - insideShare));
			final float band = outside > 0 ? (float) Math.pow(outside, 4 - 2.8f * along) : 0;
			final float pinned = 1 - smoothstep(0, 1.2f * density, Math.max(edge, 0));
			final float rim = strength * (0.8f * band + 0.2f * pinned * strength) * (1 - lost);
			final float depleted = strength * smoothstep(0.05f, 0.25f, outside) * (1 - smoothstep(0.3f, 0.6f, outside)) * (1 - lost);

			// The body of the paint comes from how thick the layers are, mostly blurred
			final float coverage = 1 - (float) Math.exp(-mask.paint[y * width + x]);
			final float mean = insideShare > 1e-3f ? 1 - (float) Math.exp(-sample(blurredPaint, x, y) / insideShare) : coverage;
			final float nearEdge = 1 - smoothstep(0, 4 * density, edge);
			final float blend = coverage + (mean - coverage) * Math.max(0.8f, nearEdge);
			final float paint = -(float) Math.log(Math.max(1 - blend, 1e-4f));
			final float body = 0.6f * Math.max(paint, 0.2f * (float) look.opacity);

			// It drifts from thick to thin across the shape
			final float drift = driftNoise.at(qx * 1.1f + 5.3f, qy * 1.1f + 5.3f) - 0.5f;
			float thick = 1 + (float) look.drift * (1.1f * drift + 0.45f * (qx * flowX + qy * flowY));

			// A pool of pigment, that has collected on one side
			float pooled = 0;
			if (look.pool != null) {
				final float ax = qx + (float) look.pool.x * 1.2f, ay = qy + (float) look.pool.y * 1.2f;
				final float reach = (float) Math.sqrt(ax * ax + ay * ay) - 1.2f - (float) look.pool.size
						+ 0.3f * (poolNoise.at(qx * 2.2f, qy * 2.2f) - 0.5f);
				pooled = smoothstep(-0.2f, 0.15f, reach);
				thick *= 1 + (float) look.pool.strength * pooled;
			}

			// A drop of paint that fell in while it was wet, and branched out
			float drop = 0;
			if (look.drop != null) {
				final float dx = (qx - (float) look.drop.x) / (float) look.drop.size;
				final float dy = (qy - (float) look.drop.y) / (float) look.drop.size;
				final float r = (float) Math.sqrt(dx * dx + dy * dy);
				if (r < 4) {
					final float branch = branchNoise.at(dx * 4 + 3.1f, dy * 4 + 3.1f) - 0.5f;
					final float twig = twigNoise.at(dx * 13, dy * 13) - 0.5f;
					final float d = r + (0.3f + 0.7f * smoothstep(0.3f, 1.2f, r)) * branch + 0.25f * twig * r;
					drop = 1 - smoothstep(0.3f, 1, d);
					thick *= 1 + (float) look.drop.strength * drop * (float) Math.sqrt(drop);
				}
			}

			// A bloom, where water ran back into the drying wash. It's paler, with a dark ragged front.
			if (look.bloom != null) {
				final float bx = (qx - (float) look.bloom.x) / (float) look.bloom.size;
				final float by = (qy - (float) look.bloom.y) / (float) look.bloom.size;
				final float warp = warpNoise.at(bx * 1.6f, by * 1.6f) - 0.5f;
				final float lace = laceNoise.at(bx * 7, by * 7) - 0.5f;
				final float d = (float) Math.sqrt(bx * bx + 0.5625f * by * by) + 0.9f * warp + 0.3f * lace;
				final float pale = (1 - smoothstep(0.9f, 1, d)) * (0.55f + 0.45f * paleNoise.at(bx * 3, by * 3)) * (1 - rim);
				final float front = smoothstep(0.97f, 1, d) * (1 - smoothstep(1, 1.03f, d))
						* smoothstep(0.35f, 0.6f, frontNoise.at(bx * 6, by * 6));
				thick *= 1 - 0.5f * (float) look.bloom.strength * pale;
				thick *= 1 + 0.9f * (float) look.bloom.strength * front;
			}

			final float rimStrength = (float) look.rim;
			thick *= (1 + rimStrength * 1.8f * rim) * (1 - 0.15f * rimStrength * depleted);
			float amount = 1 - (float) Math.exp(-body * thick);

			// Granulation, where pigment settled into the paper and clumped together
			if (look.granulation > 0) {
				final float h = paper.at(px / (grain * 1.3f), py / (grain * 1.3f));
				final float clumps = clumpNoise.at((0.8f * px - 0.6f * py) / (grain * 9), (0.6f * px + 0.8f * py) / (grain * 9));
				float settled = (0.5f - h) * 0.7f + (clumps - 0.5f) * 1.1f;
				if (look.reticulation > 0) {
					// In patches, it gathers along the walls of irregular cells
					final float patches = smoothstep(0.45f, 0.75f, patchNoise.at(qx * 2, qy * 2));
					if (patches > 0) {
						float cx = px / (grain * 7), cy = py / (grain * 7);
						final float nx = cellNoiseX.at(cx * 0.25f, cy * 0.25f), ny = cellNoiseY.at(cx * 0.25f + 5, cy * 0.25f + 5);
						cx += 1.8f * nx;
						cy += 1.8f * ny;
						final float walls = cellWalls(cx, cy, look.seed + 41) * (0.5f + wallNoise.at(cx * 0.7f, cy * 0.7f));
						settled += 0.7f * (float) look.reticulation * patches * (walls - 0.4f);
					}
				}
				thick *= Math.max(0, 1 + (float) look.granulation * settled * (1.3f - amount) * (1 - 0.7f * rim) * (1 - drop));
				amount = 1 - (float) Math.exp(-body * thick);
			}

			// The two pigments separate in broad zones. One travels further, to the rim and pools.
			final float zones = 0.75f * zoneNoise.at(qx * 1.2f + 61, qy * 1.2f + 61)
					+ 0.25f * fineZoneNoise.at(qx * 2.7f + 13, qy * 2.7f + 13) - 0.5f;
			float ratio = 0.5f + zones * 1.8f + 0.3f * (rim - 0.3f) + 0.2f * pooled;
			ratio = clamp(ratio + (0.5f - ratio) * drop);

			final float proportion = amount * inside;
			final int i = canvas.origin + y * canvas.stride + x;
			final int before = canvas.pixels[i];
			final int mixed = mixer.mix(Compositor.overWhite(before), look.warm, look.cool, ratio, proportion, 1 + rimStrength * 1.1f * rim);
			canvas.pixels[i] = Compositor.withAlpha(mixed, before, proportion);
		}
	}

	private static float clamp(float x) {
		return Math.min(Math.max(x, 0), 1);
	}

	/** 1 on the walls between irregular cells, down to 0 inside of them. */
	private static float cellWalls(float x, float y, int seed) {
		final int ix = Noise.floor(x), iy = Noise.floor(y);
		float nearest = 9, second = 9;
		for (int cy = iy - 1; cy <= iy + 1; cy++) {
			for (int cx = ix - 1; cx <= ix + 1; cx++) {
				final float dx = cx + 0.15f + 0.7f * Noise.cell(cx, cy, seed) - x;
				final float dy = cy + 0.15f + 0.7f * Noise.cell(cx, cy, seed + 1) - y;
				final float d = (float) Math.sqrt(dx * dx + dy * dy);
				if (d < nearest) {
					second = nearest;
					nearest = d;
				} else if (d < second) {
					second = d;
				}
			}
		}
		return 1 - smoothstep(0, 0.35f, second - nearest);
	}
}
