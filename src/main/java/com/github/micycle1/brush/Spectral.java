package com.github.micycle1.brush;

import java.util.Arrays;

/**
 * Mixes colours as paint does, rather than as light: each colour is turned into a
 * reflectance curve, and the curves are combined with the Kubelka-Munk equations. Blue
 * over yellow gives green.
 * <p>
 * Based on spectral.js by Ronald van Wijnen (MIT licence).
 */
final class Spectral {

	static final int SIZE = 38;
	private static final float EPSILON = 0.0001f;

	/** Reflectance of white, cyan, magenta, yellow, red, green and blue, per wavelength. */
	private static final float[] BASIS = {
			1.0011607f, 0.970585f, 0.99067356f, 0.021052337f, 0.031560574f, 0.0095560748f, 0.97940475f,
			1.0011607f, 0.9705925f, 0.99067152f, 0.021056463f, 0.031552072f, 0.009558158f, 0.97940071f,
			1.0011603f, 0.97062535f, 0.99066258f, 0.021074618f, 0.031514822f, 0.0095673245f, 0.9793829f,
			1.0011587f, 0.97078681f, 0.99061811f, 0.021164906f, 0.031331804f, 0.0096129126f, 0.97929436f,
			1.0011526f, 0.97136867f, 0.99045148f, 0.021502796f, 0.030672986f, 0.009783709f, 0.97896301f,
			1.0011325f, 0.97316323f, 0.98987108f, 0.02267388f, 0.028648048f, 0.010378623f, 0.97781447f,
			1.001085f, 0.97674022f, 0.98828661f, 0.025823565f, 0.024645041f, 0.012002645f, 0.97472432f,
			1.0009969f, 0.98158761f, 0.98429069f, 0.033487939f, 0.019296075f, 0.016097772f, 0.96719848f,
			1.0008653f, 0.98628027f, 0.97393491f, 0.051906966f, 0.014206661f, 0.02670619f, 0.94907966f,
			1.0006963f, 0.98994915f, 0.94181784f, 0.10074901f, 0.010294261f, 0.059555544f, 0.90085013f,
			1.000505f, 0.9924927f, 0.81739033f, 0.2391299f, 0.0076191461f, 0.18603983f, 0.76315045f,
			1.0003081f, 0.99414568f, 0.43247281f, 0.53480431f, 0.0058980411f, 0.57057982f, 0.46592217f,
			1.0001197f, 0.99518398f, 0.13845398f, 0.79780758f, 0.0048233248f, 0.86146777f, 0.20126328f,
			0.99995277f, 0.99575675f, 0.053734722f, 0.91144989f, 0.0042298748f, 0.94587909f, 0.087752441f,
			0.99982184f, 0.99591282f, 0.0292175f, 0.95379796f, 0.0040599171f, 0.97046549f, 0.045717679f,
			0.99973861f, 0.99560616f, 0.021313652f, 0.97124162f, 0.0043533696f, 0.97841363f, 0.028470605f,
			0.99970955f, 0.9945976f, 0.020134953f, 0.97930312f, 0.0053434426f, 0.97958903f, 0.020527177f,
			0.99973193f, 0.99221572f, 0.02413231f, 0.98338012f, 0.0076917201f, 0.97553354f, 0.016530279f,
			0.99979944f, 0.98623645f, 0.037223615f, 0.98546125f, 0.01359698f, 0.96228876f, 0.014513511f,
			0.99990033f, 0.96794334f, 0.076050655f, 0.98643505f, 0.031697544f, 0.92312157f, 0.013600351f,
			1.0000204f, 0.891285f, 0.20537547f, 0.98673825f, 0.1078612f, 0.79343402f, 0.013360426f,
			1.0001448f, 0.53620248f, 0.5412689f, 0.98661788f, 0.4638126f, 0.45927014f, 0.013548894f,
			1.00026f, 0.15410812f, 0.81584169f, 0.98627778f, 0.84705541f, 0.1855741f, 0.013959436f,
			1.0003558f, 0.057457509f, 0.9128177f, 0.98586059f, 0.94318541f, 0.088177496f, 0.014443426f,
			1.0004275f, 0.031534987f, 0.94633983f, 0.98547493f, 0.96886215f, 0.054363023f, 0.014885444f,
			1.0004762f, 0.022263392f, 0.9599277f, 0.98517693f, 0.97803067f, 0.040628845f, 0.01522543f,
			1.0005072f, 0.018202284f, 0.9662606f, 0.98497157f, 0.98204364f, 0.03422152f, 0.015459285f,
			1.0005252f, 0.016299056f, 0.96932597f, 0.9848463f, 0.98392362f, 0.031118579f, 0.015601803f,
			1.0005351f, 0.015365624f, 0.97085454f, 0.98477535f, 0.98484548f, 0.02957089f, 0.015682487f,
			1.0005402f, 0.014911157f, 0.97160507f, 0.98473807f, 0.98529428f, 0.028810874f, 0.015724876f,
			1.0005427f, 0.014695434f, 0.97196277f, 0.98471965f, 0.9855073f, 0.028448627f, 0.015745811f,
			1.0005439f, 0.014596415f, 0.97212727f, 0.98471102f, 0.98560507f, 0.02828203f, 0.015755612f,
			1.0005445f, 0.014547016f, 0.97220942f, 0.98470668f, 0.98565385f, 0.028198838f, 0.015760544f,
			1.0005448f, 0.014522877f, 0.97224958f, 0.98470455f, 0.98567769f, 0.028158166f, 0.015762964f,
			1.0005449f, 0.014512034f, 0.97226762f, 0.9847036f, 0.98568839f, 0.028139891f, 0.015764053f,
			1.000545f, 0.014506694f, 0.97227651f, 0.98470312f, 0.98569366f, 0.02813089f, 0.015764589f,
			1.000545f, 0.014504451f, 0.97228024f, 0.98470293f, 0.98569588f, 0.028127109f, 0.015764815f,
			1.000545f, 0.014503801f, 0.97228132f, 0.98470287f, 0.98569652f, 0.028126013f, 0.01576488f,
	};

	/** The CIE colour matching functions, weighted by the D65 illuminant. */
	private static final float[] CMF_X = {
			6.4691999e-05f, 0.0002194099f, 0.0011205744f, 0.0037666134f, 0.011880554f, 0.023286442f, 0.034559418f, 0.03722379f,
			0.032418376f, 0.021233206f, 0.010490991f, 0.0032958376f, 0.00050703516f, 0.00094867421f, 0.0062737181f, 0.016864624f,
			0.028689649f, 0.042674812f, 0.056254748f, 0.069470397f, 0.083053152f, 0.086126096f, 0.090466138f, 0.085003865f,
			0.070906669f, 0.050628892f, 0.035473962f, 0.02146821f, 0.012516457f, 0.0068045816f, 0.0034645658f, 0.0014976098f,
			0.00076970048f, 0.00040736806f, 0.0001690104f, 9.5224515e-05f, 4.9030987e-05f, 1.9996149e-05f,
	};
	private static final float[] CMF_Y = {
			1.8442894e-06f, 6.2053236e-06f, 3.1009605e-05f, 0.00010474838f, 0.00035364053f, 0.00095147141f, 0.0022822632f, 0.004207329f,
			0.0066887984f, 0.009888396f, 0.015249451f, 0.021418311f, 0.03342293f, 0.051310013f, 0.070402084f, 0.087838707f,
			0.094249054f, 0.09795667f, 0.094152186f, 0.086781024f, 0.078856534f, 0.063526703f, 0.053741417f, 0.042646064f,
			0.031617349f, 0.020885206f, 0.01386011f, 0.0081026402f, 0.0046301023f, 0.00249138f, 0.0012593034f, 0.00054164652f,
			0.00027795289f, 0.00014710807f, 6.1032747e-05f, 3.4387323e-05f, 1.7705986e-05f, 7.2209749e-06f,
	};
	private static final float[] CMF_Z = {
			0.00030501715f, 0.0010368067f, 0.0053131363f, 0.017954393f, 0.057077582f, 0.11365162f, 0.17335873f, 0.19620658f,
			0.18608237f, 0.13995048f, 0.089174529f, 0.047896211f, 0.028145625f, 0.016137662f, 0.0077591019f, 0.0042961484f,
			0.0020055092f, 0.00086147111f, 0.00036903872f, 0.00019142873f, 0.00014955559f, 9.2310929e-05f, 6.8134918e-05f, 2.8826366e-05f,
			1.5767182e-05f, 3.9406041e-06f, 1.5840126e-06f, 0f, 0f, 0f, 0f, 0f,
			0f, 0f, 0f, 0f, 0f, 0f,
	};

	/** sRGB byte to linear light. */
	private static final float[] LINEAR = new float[256];
	/** Linear light to sRGB byte, by the square root of the light, for precision in the darks. */
	private static final byte[] COMPANDED = new byte[8193];
	static {
		for (int i = 0; i < 256; i++) {
			LINEAR[i] = (float) uncompand(i / 255d);
		}
		for (int i = 0; i < COMPANDED.length; i++) {
			final double root = i / (COMPANDED.length - 1d);
			COMPANDED[i] = (byte) Math.round(255 * compand(root * root));
		}
	}

	private Spectral() {
	}

	static double uncompand(double x) {
		return x < 0.04045 ? x / 12.92 : Math.pow((x + 0.055) / 1.055, 2.4);
	}

	static double compand(double x) {
		return x <= 0.0031308 ? 12.92 * x : 1.055 * Math.pow(x, 1 / 2.4) - 0.055;
	}

	private static int compandToByte(float x) {
		final float root = (float) Math.sqrt(Math.min(Math.max(x, 0), 1));
		return COMPANDED[(int) (root * (COMPANDED.length - 1) + 0.5f)] & 0xff;
	}

	/** Writes a linear colour's K/S (absorption over scattering) per wavelength, and returns its luminance. */
	private static float absorption(float r, float g, float b, float[] ks) {
		final float w = Math.min(r, Math.min(g, b));
		r -= w;
		g -= w;
		b -= w;
		final float c = Math.min(g, b);
		final float m = Math.min(r, b);
		final float y = Math.min(r, g);
		final float pr = Math.min(Math.max(0, r - b), Math.max(0, r - g));
		final float pg = Math.min(Math.max(0, g - b), Math.max(0, g - r));
		final float pb = Math.min(Math.max(0, b - g), Math.max(0, b - r));

		float luminance = 0;
		for (int i = 0, k = 0; i < SIZE; i++, k += 7) {
			final float reflectance = Math.max(EPSILON, w * BASIS[k] + c * BASIS[k + 1] + m * BASIS[k + 2] + y * BASIS[k + 3]
					+ pr * BASIS[k + 4] + pg * BASIS[k + 5] + pb * BASIS[k + 6]);
			luminance += reflectance * CMF_Y[i];
			ks[i] = (1 - reflectance) * (1 - reflectance) / (2 * reflectance);
		}
		return luminance;
	}

	/** A paint: a colour's K/S and luminance. */
	static final class Pigment {

		final float[] ks = new float[SIZE];
		final float luminance;

		/** @param r red as sRGB, 0 to 1 */
		Pigment(double r, double g, double b) {
			luminance = absorption((float) uncompand(r), (float) uncompand(g), (float) uncompand(b), ks);
		}

		Pigment(int rgb) {
			this((rgb >> 16 & 0xff) / 255d, (rgb >> 8 & 0xff) / 255d, (rgb & 0xff) / 255d);
		}

		/**
		 * Splits a colour into two pigments of the same lightness and chroma whose hues are
		 * turned the given angle either way (in OKLab), so that their mix is the original.
		 */
		static Pigment[] split(int rgb, double degrees) {
			final double r = LINEAR[rgb >> 16 & 0xff], g = LINEAR[rgb >> 8 & 0xff], b = LINEAR[rgb & 0xff];
			final double l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b);
			final double m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b);
			final double s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
			final double L = 0.2104542553 * l + 0.793617785 * m - 0.0040720468 * s;
			final double A = 1.9779984951 * l - 2.428592205 * m + 0.4505937099 * s;
			final double B = 0.0259040371 * l + 0.7827717662 * m - 0.808675766 * s;
			final double turn = Math.toRadians(degrees);
			final double boost = 1 / Math.max(Math.cos(turn), 0.5);
			final Pigment[] split = new Pigment[2];
			for (int i = 0; i < 2; i++) {
				final double cos = Math.cos(turn), sin = i == 0 ? -Math.sin(turn) : Math.sin(turn);
				final double a2 = (A * cos - B * sin) * boost, b2 = (A * sin + B * cos) * boost;
				final double l2 = Math.pow(L + 0.3963377774 * a2 + 0.2158037573 * b2, 3);
				final double m2 = Math.pow(L - 0.1055613458 * a2 - 0.0638541728 * b2, 3);
				final double s2 = Math.pow(L - 0.0894841775 * a2 - 1.291485548 * b2, 3);
				split[i] = new Pigment(channel(4.0767416621 * l2 - 3.3077115913 * m2 + 0.2309699292 * s2),
						channel(-1.2684380046 * l2 + 2.6097574011 * m2 - 0.3413193965 * s2),
						channel(-0.0041960863 * l2 - 0.7034186147 * m2 + 1.707614701 * s2));
			}
			return split;
		}

		private static double channel(double linear) {
			return compand(Math.min(Math.max(linear, 0), 1));
		}
	}

	/** Mixes pigments into canvas colours. Each thread needs its own, as it remembers the last colour. */
	static final class Mixer {

		private final float[] canvasKs = new float[SIZE];
		private final float[] reflectance = new float[SIZE];
		private float canvasLuminance;
		private int canvas = -1;

		private void setCanvas(int rgb) {
			rgb &= 0xffffff;
			if (rgb != canvas) {
				canvas = rgb;
				canvasLuminance = absorption(LINEAR[rgb >> 16], LINEAR[rgb >> 8 & 0xff], LINEAR[rgb & 0xff], canvasKs);
			}
		}

		/** Returns the canvas colour mixed with a proportion (0 to 1) of the pigment. */
		int mix(int rgb, Pigment pigment, float proportion) {
			setCanvas(rgb);
			final float c1 = (1 - proportion) * (1 - proportion) * canvasLuminance;
			final float c2 = proportion * proportion * pigment.luminance;
			final float k1 = c1 / (c1 + c2), k2 = c2 / (c1 + c2);
			final float[] ks = pigment.ks;
			for (int i = 0; i < SIZE; i++) {
				final float mixed = canvasKs[i] * k1 + ks[i] * k2;
				reflectance[i] = 1 + mixed - (float) Math.sqrt(mixed * mixed + 2 * mixed);
			}
			return colour();
		}

		/**
		 * As {@link #mix(int, Pigment, float)}, with a mix of two pigments.
		 *
		 * @param ratio    0 is all pigment a, 1 all b
		 * @param strength above 1, the paint is denser than the pigment itself
		 */
		int mix(int rgb, Pigment a, Pigment b, float ratio, float proportion, float strength) {
			setCanvas(rgb);
			final float c1 = (1 - proportion) * (1 - proportion) * canvasLuminance;
			final float c2 = proportion * proportion * (a.luminance + (b.luminance - a.luminance) * ratio);
			final float k1 = c1 / (c1 + c2), k2 = strength * c2 / (c1 + c2);
			final float ka = k2 * (1 - ratio), kb = k2 * ratio;
			final float[] ksA = a.ks, ksB = b.ks;
			for (int i = 0; i < SIZE; i++) {
				final float mixed = canvasKs[i] * k1 + ksA[i] * ka + ksB[i] * kb;
				reflectance[i] = 1 + mixed - (float) Math.sqrt(mixed * mixed + 2 * mixed);
			}
			return colour();
		}

		private int colour() {
			float x = 0, y = 0, z = 0;
			for (int i = 0; i < SIZE; i++) {
				final float r = reflectance[i];
				x += r * CMF_X[i];
				y += r * CMF_Y[i];
				z += r * CMF_Z[i];
			}
			return compandToByte(3.24096994f * x - 1.53738318f * y - 0.49861076f * z) << 16
					| compandToByte(-0.96924364f * x + 1.8759675f * y + 0.04155506f * z) << 8
					| compandToByte(0.05563008f * x - 0.20397696f * y + 1.05697151f * z);
		}
	}

	/** Remembers the mixes of one pigment by coverage, as most of a canvas is the same few colours. */
	static final class Memo {

		private final int[] canvas = new int[256];
		private final int[] mixed = new int[256];

		Memo() {
			Arrays.fill(canvas, -1);
		}

		/** Returns the mix last stored for the coverage, if it was over the same colour, or else -1. */
		int get(int coverage, int rgb) {
			return canvas[coverage] == rgb ? mixed[coverage] : -1;
		}

		int put(int coverage, int rgb, int mix) {
			canvas[coverage] = rgb;
			return mixed[coverage] = mix;
		}
	}
}
