// Draw with the mouse. Press n for the next brush, c for the next colour, w for a blob of
// watercolour, and space for new paper.

import processing.javafx.*;
import com.github.micycle1.brush.*;

Brush brush;
String[] names;
int[] colors = {#002185, #FF2702, #FCD300, #003C32, #6B9404, #222222};
int chosenBrush = 8;
int chosenColor = 0;

void setup() {
  size(900, 700, FX2D);
  background(#FFFCF0);
  brush = new Brush(this);
  brush.scaleBrushes(3);

  // The pressure of most brushes changes along a stroke. Here strokes are made of many
  // short ones, so it shouldn't, and the ends of those shouldn't show.
  brush.add("charcoal", new BrushParams().weight(1).scatter(4.5).sharpness(0.68).grain(2).opacity(120).spacing(0.1).pressure(1, 1));
  brush.add("marker", BrushParams.marker().weight(6).spacing(0.1).pressure(1, 1).endCaps(false));

  names = brush.box();
  choose();
}

void choose() {
  brush.set(names[chosenBrush], colors[chosenColor], 1);
  println(names[chosenBrush]);
}

void draw() {
  if (mousePressed && dist(pmouseX, pmouseY, mouseX, mouseY) > 0) {
    brush.line(pmouseX, pmouseY, mouseX, mouseY);
  }
}

void keyPressed() {
  if (key == 'n') {
    chosenBrush = (chosenBrush + 1) % names.length;
    choose();
  } else if (key == 'c') {
    chosenColor = (chosenColor + 1) % colors.length;
    choose();
  } else if (key == ' ') {
    background(#FFFCF0);
  } else if (key == 'w') {
    brush.push();
    brush.noStroke();
    brush.fill(colors[chosenColor], 130);
    brush.fillBleed(0.2);
    brush.circle(mouseX, mouseY, random(80, 200), 0.6);
    brush.pop();
  }
}
