[![](https://jitpack.io/v/micycle1/processing.brush.svg)](https://jitpack.io/#micycle1/processing.brush)

# processing.brush

Draws with pencils, charcoal, markers, watercolour and hatching in [Processing](https://processing.org/). It's a Java port of [p5.brush](https://github.com/acamposuribe/p5.brush), by Alejandro Campos Uribe.

p5.brush draws with shaders. This does the same work on the processor, using all of its cores, and puts the result in the sketch's pixels. So it works with **every renderer: the default one, FX2D, P2D and P3D**, and with `createGraphics()`.

## Requirements
* Processing 4 (tested with 4.3.1 and 4.5.8, on Windows)

## Installation
Run `mvn package`, unzip `target/brush.zip` into the `libraries` folder of your sketchbook, and restart Processing. The examples are in *File → Examples → Contributed Libraries → Brush*.

## Usage

```java
import com.github.micycle1.brush.*;

void setup() {
  size(600, 600);
  background(#FFFCF0);

  Brush brush = new Brush(this);
  brush.scaleBrushes(3);

  brush.set(Brushes.CHARCOAL, #002185, 1); // brush, colour, weight
  brush.fill(#FCD300, 120);                // colour, opacity
  brush.circle(300, 300, 350);
}
```

For FX2D also add `import processing.javafx.*;`, as for any sketch.

Everything follows Processing's conventions: coordinates start at the top left, angles are in radians and clockwise, `circle()` and `arc()` take a diameter, and `translate()`, `rotate()`, `scale()`, `rectMode()` and `ellipseMode()` have their usual effect.

### How it works
**Only methods called on the `Brush` object draw with brushes.** Processing's own functions aren't changed by it: `circle(…)` still draws an ordinary circle, and `brush.circle(…)` draws a brushed one.

```java
brush.set(Brushes.CHARCOAL, #002185, 1);
brush.circle(200, 200, 100); // charcoal
circle(400, 200, 100);       // an ordinary circle, with the sketch's own fill() and stroke()
```

A `Brush` isn't a single pencil or marker, but the whole box of them, with its own current settings. You normally make one in `setup()`, and keep it in a global variable if `draw()` uses it too.

It works as Processing does: you choose settings, then draw shapes.
* **Settings stay until you change them**, including from one frame to the next. After `brush.set(Brushes.MARKER, …)`, everything that `brush` strokes is in marker, until the next `set()` or `pick()`. (`mass()` and `hatchStyle()` choose their own brushes.) `brush.push()` and `brush.pop()` save and restore them.
* **Each shape uses all the settings that are on.** With a stroke, fill and hatching on, `brush.circle()` does all three. Turn them off with `noStroke()`, `noFill()`, `noHatch()` and so on. `line()`, `flowLine()` and `arc()` only use the stroke. To begin with, there's only a black `HB` pencil stroke.
* **They are separate from the sketch's settings.** `fill(#FF0000)` doesn't affect brushes, and `brush.fill(#FF0000)` doesn't affect Processing's shapes. Only the transformation, `rectMode()`, `ellipseMode()` and `colorMode()` are shared.
* **Stroke weight is a multiplier, not a number of pixels.** `brush.strokeWeight(2)` makes a brush twice its normal size, which is different for each: a marker is normally about 2 pixels wide, or 6 after `scaleBrushes(3)`. Use `scaleBrushes()` once to suit the size of your canvas, and the weight to make some strokes thicker than others.

### When things are drawn
Brushes appear on the canvas at the end of `draw()`, because strokes of the same colour are blended together. Call `brush.flush()` to have them appear sooner. **It's needed before**:
* drawing over brushes with Processing's own functions, including `background()`
* `save()`, `get()` or `loadPixels()`
* the `endDraw()` of a `PGraphics`
* drawing with another `Brush` object on the same canvas

```java
PGraphics layer = createGraphics(400, 400);
layer.beginDraw();
brush.target(layer);
brush.circle(200, 200, 300);
brush.flush();
layer.endDraw();
brush.target(); // back to the sketch
image(layer, 0, 0);
```

Processing's own `clip()` and `blendMode()` don't affect brushes.

### Functions
These are all methods of `Brush`, so call them as `brush.set(…)`, `brush.line(…)` and so on. The exception is `Plot`, a class: make one with `new Plot(PlotType.CURVE)` or `new Plot(PlotType.SEGMENTS)`, and draw it with `brush.plot(…)`.

Brushes and fields that you add yourself are chosen by name, as in `brush.set("leaves", …)`. That works for the standard ones too: `"charcoal"` is the same as `Brushes.CHARCOAL`, and `"2B"` as `Brushes.PENCIL_2B`.

| | |
|---|---|
| **Strokes** | |
| `set(brush, color, weight)` | Choose a brush: `Brushes.PEN`, `ROTRING`, `PENCIL_2B`, `PENCIL_HB`, `PENCIL_2H`, `CPENCIL`, `PASTEL`, `CRAYON`, `CHARCOAL`, `SPRAY` or `MARKER`. Also `pick(brush)`, `stroke(color)`, `strokeWeight(weight)` and `noStroke()`. The weight [isn't in pixels](#how-it-works). |
| `scaleBrushes(factor)` | Make all brushes larger. The standard ones suit a drawing about 200 pixels wide, so most sketches need about 3. Call it once, in `setup()`; it doesn't affect brushes added later. |
| `clip(x1, y1, x2, y2)`, `noClip()` | Confine strokes to a rectangle |
| `add(name, params)`, `box()` | Add a brush; list them |
| **Fills** | |
| `fill(color, opacity)`, `noFill()` | Watercolour |
| `fillBleed(strength, inwards, angle, softness)` | How far it spreads, and in which direction it runs |
| `fillTexture(texture, border, scatter, separation)` | How the pigment settles |
| `wash(color, opacity)`, `noWash()` | Flat colour |
| `hatch(distance, angle, randomness, continuous, gradient)`, `noHatch()` | Parallel strokes with the current brush. `hatchStyle(brush, color, weight)` gives them a different one, which they need after `noStroke()`. |
| `mass(brush, color, options)`, `noMass()` | Shade loosely, as if by hand. The options can be left out, or are such as `new MassOptions().strength(0.5).outline(true)`. |
| `hatchArray(polygons, overlaps)`, `massArray(polygons, overlaps)` | Hatch or shade several polygons as if they were one |
| **Fields** | |
| `field(field)`, `noField()` | Bend strokes and shapes: `Fields.HAND`, `CURVED`, `ZIGZAG`, `WAVES`, `SEABED`, `SPIRAL` or `COLUMNS` |
| `addField(name, (x, y, t) -> angle)`, `listFields()` | Add a field; list them |
| `fieldAngle(x, y)` | The direction of the field at a point |
| `refreshField(time)` | Animate it. Call `seed(n)` just before, or the standard fields change at random. |
| `wiggle(amount)` | Make strokes unsteady |
| **Shapes** | |
| `line`, `flowLine`, `arc`, `spline` | Strokes. `flowLine(x, y, length, angle)` starts at a point and follows the field. `spline` is also filled and so on, if that's on. |
| `rect`, `circle`, `ellipse`, `polygon` | Drawn with the current stroke, fill, wash, hatching and mass |
| `beginShape(curvature)`, `vertex(x, y, pressure)`, `endShape(CLOSE)` | Shapes with rounded corners |
| `shape(PShape)` | A `PShape` with its holes, such as an SVG, or a letter: `font.getShape('A')` |
| `beginStroke`, `move`, `endStroke`, `Plot` | Strokes described by direction and length |
| **Other** | |
| `flush()` | Put what's been drawn on the canvas now (see [above](#when-things-are-drawn)) |
| `target(graphics)`, `target()` | Draw on a `PGraphics`; draw on the sketch again |
| `seed(n)`, `noiseSeed(n)` | Draw the same thing each time. The second is for fields and `mass()`. |
| `push()`, `pop()` | Save the brush, fill and so on, but not the transformation |

Many have shorter versions.

### Hatching several shapes as one
Normally each shape is hatched by itself. `hatchArray()` hatches several together, so that the lines continue from one to the next, and `massArray()` does the same for shading. They take an array or list of polygons, or a `PShape`, whose children are combined. That can be a group of circles, or an SVG.

```java
float[][][] polygons = {
  { {50, 50}, {350, 50}, {350, 350}, {50, 350} },
  { {200, 200}, {500, 200}, {500, 500}, {200, 500} }
};

brush.hatch(8, QUARTER_PI);
brush.hatchArray(polygons);       // where they overlap is empty
brush.hatchArray(polygons, true); // where they overlap is hatched too
```

With `true`, a polygon whose points go around the other way (anticlockwise instead of clockwise) still makes a hole in those that it overlaps. If your polygons are random, some of them will.

A field bends the edges of a `PShape` here, as it does with `shape()`, but not those of polygons, as with `polygon()`.

### Your own brushes

```java
// Specks of pigment, like a pencil
brush.add("soft", new BrushParams().weight(0.4).scatter(2).sharpness(0.6).opacity(90));

// A marker with a flat nib
brush.add("nib", BrushParams.marker().weight(6).opacity(3).nib(-QUARTER_PI, 0.15));

// A drawing or a PImage, stamped along the stroke
brush.add("leaves", BrushParams.stamp(pg -> pg.ellipse(0, 0, 12, 5)).spacing(14).opacity(200).rotate(Rotation.NATURAL));

brush.set("leaves", #6B9404, 1);
```

`Rotation.NATURAL` turns stamps to follow the stroke, `RANDOM` turns each at random, and `FIXED` keeps them upright.

## Speed
With 8 logical cores a long stroke takes 2 to 5 ms, a watercolour fill that's 300 pixels wide about 25 ms, and one that covers most of an 800 × 800 canvas about 100 ms. With a `pixelDensity()` of 2 there are four times as many pixels. This suits pictures that build up, or that are drawn once with `noLoop()`, more than ones that are redrawn in every frame.

Changing colour makes everything so far get blended into the canvas, so it's quicker to draw all the strokes of one colour, then the next. The default renderer is a little faster than the others at this.

## Renderers
* **FX2D**: if your display is scaled (such as by 150%), JavaFX resamples the canvas whenever pixels are read from it. Brushes stay crisp on screen, but `save()` is slightly soft. For a crisp file, draw to a `createGraphics(w, h, JAVA2D)` and save that.
* **P2D and P3D**: Processing loses what was drawn before the third frame, unless it's drawn again, and what was drawn before a `createGraphics()` layer in the same frame. This happens without brushes too. In P3D, brushes draw on the plane of the screen, so tilting it isn't supported.

## Differences from p5.brush
With the same seed, strokes and fills are nearly identical to those of p5.brush 3.3, apart from:
* The conventions above. p5.brush uses the centre as the origin, and radii.
* A black `HB` stroke is on to begin with, as in Processing.
* Brushes can draw on transparent layers, and fill shapes with holes.
* Hatching that goes back and forth joins the near ends of strokes, and the pressure given to a vertex applies at that vertex.
* The sketch's `randomSeed()` and `noiseSeed()` don't affect brushes.
* Shapes don't return their geometry to use again, so there's no `Polygon` class. There's no `Position` class either, but `fieldAngle(x, y)` gives the direction of a field.
* `load()` is called `target()`.

## Credits
* [p5.brush](https://github.com/acamposuribe/p5.brush), by Alejandro Campos Uribe (MIT)
* Colours are mixed like paint with [spectral.js](https://github.com/rvanwijnen/spectral.js), by Ronald van Wijnen (MIT)
* Fields use noise from [simplex-noise](https://github.com/jwagner/simplex-noise.js), by Jonas Wagner (MIT)
* Watercolour follows [Tyler Hobbs' method](https://tylerxhobbs.com/essays/2017/a-generative-approach-to-simulating-watercolor-paints)
