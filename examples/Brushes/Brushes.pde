// All of the standard brushes, and some new ones.

import com.github.micycle1.brush.*;

void setup() {
  size(900, 760);
  background(#FFFCF0);

  Brush brush = new Brush(this);
  brush.scaleBrushes(3);

  // A marker with a flat nib, for calligraphy
  brush.add("nib", BrushParams.marker().weight(6).opacity(3).nib(-QUARTER_PI, 0.15));

  // A pencil that starts lightly, and gets heavier
  brush.add("heavier", new BrushParams().weight(1).scatter(4).sharpness(0.7).grain(1).opacity(150).pressure(0.3, 1.6));

  // A drawing, that turns to follow the stroke
  brush.add("leaves", BrushParams.stamp(pg -> {
    pg.ellipse(0, -5, 12, 5);
    pg.ellipse(6, 5, 12, 5);
  }).spacing(16).scatter(1).opacity(200).rotate(BrushParams.NATURAL).endCaps(false));

  int[] colors = {#002185, #003C32, #FF2702, #6B9404, #7B4800};
  String[] names = brush.box();

  textSize(16);
  for (int i = 0; i < names.length; i++) {
    float y = 60 + i * 50;
    fill(80);
    text(names[i], 40, y + 5);

    brush.set(names[i], colors[i % colors.length], 1);
    float[][] points = {{150, y}, {300, y - 20}, {450, y + 15}, {600, y - 10}, {860, y}};
    brush.spline(points, 0.8);
  }
}
