// Strokes that follow a field, a few more each frame. Click for the next field.

import processing.javafx.*;
import com.github.micycle1.brush.*;

Brush brush;
String[] fields;
int current = 1;
int[] colors = {#002185, #FF2702, #FCD300, #003C32, #00A3A6};

void setup() {
  size(800, 800, FX2D);
  brush = new Brush(this);
  brush.scaleBrushes(3);

  // Your own field: how far to turn at each point
  brush.addField("whirl", (x, y, t) -> atan2(y - height / 2, x - width / 2) + HALF_PI);
  fields = brush.listFields();
  start();
}

void start() {
  background(#FFFCF0);
  brush.field(fields[current]);
  println(fields[current]);
}

void draw() {
  // Strokes of one colour at a time are quicker, and blend with each other
  brush.set(random(1) < 0.5 ? Brushes.CHARCOAL : Brushes.PENCIL_2B, colors[frameCount / 10 % colors.length], 1);
  for (int i = 0; i < 4; i++) {
    brush.flowLine(random(width), random(height), random(60, 300), 0);
  }
  if (frameCount % 200 == 0) {
    noLoop();
  }
}

void mousePressed() {
  current = (current + 1) % fields.length;
  start();
  frameCount = 0;
  loop();
}
