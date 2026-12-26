package com.github.micycle1.brush;

/**
 * The standard brushes, for {@link Brush#set(Brushes, int, double)} and so on. Those that you
 * add yourself are chosen by name instead.
 */
public enum Brushes {

	PEN("pen"),
	ROTRING("rotring"),
	PENCIL_2B("2B"),
	PENCIL_HB("HB"),
	PENCIL_2H("2H"),
	/** A coloured pencil. */
	CPENCIL("cpencil"),
	PASTEL("pastel"),
	CRAYON("crayon"),
	CHARCOAL("charcoal"),
	SPRAY("spray"),
	MARKER("marker");

	final String key;

	Brushes(String key) {
		this.key = key;
	}

	/** Returns the brush's name, as {@link Brush#box()} gives it, such as "charcoal". */
	@Override
	public String toString() {
		return key;
	}
}
