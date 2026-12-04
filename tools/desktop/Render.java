import io.github.esesemdi.allfms.core.Cdu;
import io.github.esesemdi.allfms.core.Fms;
import io.github.esesemdi.allfms.core.Lessons;
import io.github.esesemdi.allfms.core.NavDb;
import io.github.esesemdi.allfms.core.Ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * Draws the app to PNG files on a desktop JVM, for checking the layout without a phone.
 * usage: Render navdata.tsv outDir width height density script...
 * script words: a key name (DATA, L1, ENTER...), =TEXT to type, lesson:N, wait:SECONDS, warp:N,
 * touch:X,Y (tap), hold:X,Y (press and hold), shot:NAME
 */
public final class Render {
    static final class G2 implements Ui.Painter {
        final Graphics2D g;
        Shape saved;

        G2(Graphics2D g) {
            this.g = g;
        }

        Color c(int argb) {
            return new Color(argb, true);
        }

        public void rect(float x, float y, float w, float h, int argb) {
            g.setColor(c(argb));
            g.fill(new Rectangle2D.Float(x, y, w, h));
        }

        public void rrect(float x, float y, float w, float h, float r, int argb) {
            g.setColor(c(argb));
            g.fill(new RoundRectangle2D.Float(x, y, w, h, r * 2, r * 2));
        }

        public void rrectGrad(float x, float y, float w, float h, float r, int top, int bottom) {
            g.setPaint(new GradientPaint(0, y, c(top), 0, y + h, c(bottom)));
            g.fill(new RoundRectangle2D.Float(x, y, w, h, r * 2, r * 2));
        }

        public void rrectStroke(float x, float y, float w, float h, float r, float sw, int argb) {
            g.setColor(c(argb));
            g.setStroke(new BasicStroke(sw));
            g.draw(new RoundRectangle2D.Float(x, y, w, h, r * 2, r * 2));
        }

        public void line(float x1, float y1, float x2, float y2, float sw, int argb) {
            g.setColor(c(argb));
            g.setStroke(new BasicStroke(sw, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Line2D.Float(x1, y1, x2, y2));
        }

        public void circle(float cx, float cy, float r, int argb) {
            g.setColor(c(argb));
            g.fill(new Ellipse2D.Float(cx - r, cy - r, 2 * r, 2 * r));
        }

        public void circleStroke(float cx, float cy, float r, float sw, int argb) {
            g.setColor(c(argb));
            g.setStroke(new BasicStroke(sw));
            g.draw(new Ellipse2D.Float(cx - r, cy - r, 2 * r, 2 * r));
        }

        public void poly(float[] xy, int argb) {
            Path2D.Float p = new Path2D.Float();
            p.moveTo(xy[0], xy[1]);
            for (int i = 2; i < xy.length; i += 2) p.lineTo(xy[i], xy[i + 1]);
            p.closePath();
            g.setColor(c(argb));
            g.fill(p);
        }

        Font font(float size, int flags) {
            return new Font((flags & Ui.MONO) != 0 ? "DejaVu Sans Mono" : "DejaVu Sans", (flags & Ui.BOLD) != 0 ? Font.BOLD : Font.PLAIN, 10).deriveFont(size);
        }

        public void text(String s, float x, float y, float size, int argb, int flags) {
            g.setFont(font(size, flags));
            float w = (float) g.getFontMetrics().getStringBounds(s, g).getWidth();
            float tx = (flags & Ui.CENTER) != 0 ? x - w / 2 : (flags & Ui.RIGHT) != 0 ? x - w : x;
            g.setColor(c(argb));
            g.drawString(s, tx, y);
        }

        public float textWidth(String s, float size, int flags) {
            return (float) g.getFontMetrics(font(size, flags)).getStringBounds(s, g).getWidth();
        }

        public void clip(float x, float y, float w, float h) {
            saved = g.getClip();
            g.clip(new Rectangle2D.Float(x, y, w, h));
        }

        public void unclip() {
            g.setClip(saved);
        }
    }

    public static void main(String[] a) throws Exception {
        NavDb db = new NavDb();
        db.load(new BufferedReader(new FileReader(a[0])));
        final Map<String, String> m = new HashMap<>();
        Fms f = new Fms(db, new Fms.Store() {
            public String get(String k) {
                return m.get(k);
            }

            public void put(String k, String v) {
                m.put(k, v);
            }
        });
        f.clock = 1796355774;
        Cdu c = new Cdu(f);
        Lessons ls = new Lessons(f, c);
        Ui ui = new Ui(f, c, ls, new Ui.Host() {
            public void click() {
            }
        });
        int w = Integer.parseInt(a[2]), h = Integer.parseInt(a[3]);
        float d = Float.parseFloat(a[4]);
        ui.size(w, h, d, 0, 0);
        new File(a[1]).mkdirs();
        for (int i = 5; i < a.length; i++) {
            String s = a[i];
            if (s.startsWith("=")) {
                for (char ch : s.substring(1).toCharArray()) c.key("" + ch);
            } else if (s.startsWith("lesson:")) {
                ls.start(Integer.parseInt(s.substring(7)));
            } else if (s.startsWith("wait:")) {
                double t = Double.parseDouble(s.substring(5));
                for (double k = 0; k < t; k += 0.1) ui.tick(0.1);
            } else if (s.startsWith("warp:")) {
                f.warp = Integer.parseInt(s.substring(5));
            } else if (s.startsWith("touch:")) {
                String[] xy = s.substring(6).split(",");
                ui.down(Float.parseFloat(xy[0]), Float.parseFloat(xy[1]));
                ui.up(Float.parseFloat(xy[0]), Float.parseFloat(xy[1]));
            } else if (s.startsWith("hold:")) {
                String[] xy = s.substring(5).split(",");
                ui.down(Float.parseFloat(xy[0]), Float.parseFloat(xy[1]));
                for (int k = 0; k < 7; k++) ui.tick(0.1);
                ui.up(Float.parseFloat(xy[0]), Float.parseFloat(xy[1]));
            } else if (s.startsWith("shot:")) {
                BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = img.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
                ui.tick(0.05);
                ui.draw(new G2(g));
                g.dispose();
                ImageIO.write(img, "png", new File(a[1], s.substring(5) + ".png"));
            } else {
                c.key(s);
            }
            ui.tick(0.05);
        }
    }
}
