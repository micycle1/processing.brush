// Watercolour, that mixes like paint does: blue and yellow make green.
// Click to paint again. Press s to save the picture.

import com.github.micycle1.brush.*;

Brush brush;
int[] colors = {#002185, #FCD300, #FF2702, #6B9404, #00A3A6, #C2185B};

void setup() {
  size(800, 800);
  brush = new Brush(this);
  brush.scaleBrushes(3);
  noLoop();
}

void draw() {
  background(#FFFCF0);
  brush.noStroke();

  for (int i = 0; i < 9; i++) {
    float x = 200 + (i % 3) * 200;
    float y = 200 + (i / 3) * 200;

    brush.fill(colors[int(random(colors.length))], random(80, 160));
    brush.fillBleed(random(0.05, 0.4));
    brush.fillTexture(random(0.4, 1), random(0.3, 0.9));
    brush.circle(x + random(-30, 30), y + random(-30, 30), random(160, 300), 0.5);
  }

  // A few pencil lines on top, that aren't quite steady
  brush.set(Brushes.PENCIL_2B, #222222, 1);
  brush.noFill();
  brush.wiggle(2);
  for (int i = 0; i < 3; i++) {
    brush.circle(random(200, 600), random(200, 600), random(200, 400), 0.4);
  }
  brush.noField();
}

void mousePressed() {
  redraw();
}

void keyPressed() {
  if (key == 's') {
    save("watercolour.png");
  }
}
