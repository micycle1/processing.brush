// A picture that uses a bit of everything. Click for another one.

import com.github.micycle1.brush.*;

Brush brush;
int[] hills = {#8FA6B8, #6C8CA0, #4B7A72, #2F6048, #1F4A2C};

void setup() {
  size(1000, 700);
  brush = new Brush(this);
  brush.scaleBrushes(3);
  noLoop();
}

void draw() {
  background(#FFFCF0);

  // The sun, which runs down a little
  brush.noStroke();
  brush.fill(#FF7A1A, 130);
  brush.fillBleed(0.12, false, HALF_PI, 0.7);
  brush.circle(random(250, 750), random(150, 230), 150);

  // Hills, that get darker as they get closer
  brush.fillTexture(0.8, 0.6);
  for (int i = 0; i < hills.length; i++) {
    brush.fill(hills[i], 90 + i * 15);
    brush.fillBleed(0.04);
    float base = 300 + i * 75;
    float offset = random(1000);
    brush.beginShape(0.5);
    brush.vertex(-60, height + 60);
    for (int x = -60; x <= width + 60; x += 40) {
      brush.vertex(x, base + 130 * (noise(offset + x * 0.004, i) - 0.5));
    }
    brush.vertex(width + 60, height + 60);
    brush.endShape(CLOSE);
  }
  brush.noFill();

  // Birds
  brush.set(Brushes.PEN, #222222, 1.5);
  for (int i = 0; i < 7; i++) {
    float x = random(100, 900), y = random(60, 220), s = random(8, 18);
    float[][] wings = {{x - s, y - s / 2, 0.6}, {x - s / 2, y - s * 0.7, 1}, {x, y, 1.2}, {x + s / 2, y - s * 0.7, 1}, {x + s, y - s / 2, 0.6}};
    brush.spline(wings, 0.7);
  }

  // Grass
  brush.field(Fields.CURVED);
  for (int c : new int[] {#1B3A1E, #6B9404}) {
    brush.set(Brushes.CPENCIL, c, 1);
    for (int i = 0; i < 250; i++) {
      brush.flowLine(random(width), height + 10, random(30, 110), -HALF_PI + random(-0.3, 0.3));
    }
  }
  brush.noField();
}

void mousePressed() {
  redraw();
}
