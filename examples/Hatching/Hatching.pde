// Shading with strokes. Shapes from Processing, such as letters, can be drawn too.

import com.github.micycle1.brush.*;

void setup() {
  size(900, 900);
  background(#FFFCF0);

  Brush brush = new Brush(this);
  brush.scaleBrushes(2.5);

  // Hatching: distance, angle, randomness, back and forth, and gradient
  brush.set(Brushes.PENCIL_HB, #222222, 1);
  brush.hatch(8, QUARTER_PI);
  brush.rect(40, 40, 180, 180);

  brush.hatch(10, -QUARTER_PI, 0.5, true, 0.3);
  brush.circle(350, 130, 180);

  // Twice, in a different brush and colour than the outline
  brush.hatchStyle(Brushes.MARKER, #FF2702, 0.5);
  brush.hatch(9, 0.3);
  brush.rect(480, 40, 180, 180);
  brush.hatchStyle(Brushes.MARKER, #002185, 0.5);
  brush.hatch(9, 0.3 + HALF_PI);
  brush.rect(480, 40, 180, 180);
  brush.noHatch();

  // Masses are shaded more freely
  brush.noStroke();
  brush.mass(Brushes.CHARCOAL, #003C32);
  brush.circle(780, 130, 180);

  brush.mass(Brushes.CPENCIL, #7B4800, new MassOptions().scribble().strength(0.8));
  brush.rect(40, 280, 180, 280);
  brush.noMass();

  // The letters are shapes, with holes
  PFont font = createFont("Georgia", 380);
  brush.fill(#FCD300, 140);
  brush.fillBleed(0.06);
  brush.shape(font.getShape('R'), 250, 550);
  brush.noFill();

  brush.mass(Brushes.CRAYON, #002185, new MassOptions().precision(0.9));
  brush.shape(font.getShape('B'), 580, 550);
  brush.noMass();

  // Several shapes as one. Where they overlap is left empty...
  PShape circles = createShape(GROUP);
  for (int i = 0; i < 4; i++) {
    circles.addChild(createShape(ELLIPSE, 110 + i * 80, 740, 150, 150));
  }
  brush.set(Brushes.ROTRING, #222222, 1);
  brush.hatch(6, -QUARTER_PI);
  brush.hatchArray(circles);

  // ...or not
  float[][][] triangles = {
    { {500, 850}, {600, 640}, {700, 850} },
    { {600, 850}, {700, 640}, {800, 850} },
    { {700, 850}, {770, 640}, {860, 850} }
  };
  brush.mass(Brushes.PASTEL, #FF2702);
  brush.massArray(triangles, true);
}
