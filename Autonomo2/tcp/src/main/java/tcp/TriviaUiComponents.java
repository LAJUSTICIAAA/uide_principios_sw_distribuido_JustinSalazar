package tcp;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class TriviaUiComponents {

    public static final Color BG_MAIN = new Color(0, 68, 238);
    public static final Color BG_MAIN_CENTER = new Color(20, 98, 255);
    public static final Color BG_MAIN_EDGE = new Color(0, 42, 185);
    public static final Color BG_CARD = new Color(0, 48, 194);
    public static final Color BG_CARD_DARK = new Color(0, 35, 148);
    public static final Color BG_WHITE = new Color(255, 255, 255);
    public static final Color BG_PILL_TRACK = new Color(236, 241, 248);
    public static final Color BG_INPUT = new Color(255, 255, 255);
    public static final Color BORDER_SUBTLE = new Color(110, 162, 255);

    public static final Color ACCENT_CRIMSON = new Color(245, 20, 73);
    public static final Color ACCENT_CRIMSON_HOVER = new Color(255, 58, 105);
    public static final Color ACCENT_CYAN = new Color(56, 217, 255);
    public static final Color ACCENT_INDIGO = new Color(79, 70, 229);
    public static final Color ACCENT_AMBER = new Color(249, 115, 22);
    public static final Color ACCENT_GREEN = new Color(34, 219, 89);
    public static final Color ACCENT_YELLOW = new Color(255, 212, 38);
    public static final Color ACCENT_RED = new Color(245, 20, 73);
    public static final Color ACCENT_PINK = new Color(255, 77, 148);

    public static final Color TEXT_PRIMARY = new Color(255, 255, 255);
    public static final Color TEXT_DARK = new Color(15, 23, 42);
    public static final Color TEXT_MUTED = new Color(208, 226, 255);

    public static final Font FONT_TITLE = createFont(Font.BOLD, 26);
    public static final Font FONT_SUBTITLE = createFont(Font.BOLD, 16);
    public static final Font FONT_BODY = createFont(Font.PLAIN, 14);
    public static final Font FONT_BOLD = createFont(Font.BOLD, 14);
    public static final Font FONT_SMALL = createFont(Font.PLAIN, 12);

    private TriviaUiComponents() {
    }

    public static Font createFont(int style, int size) {
        return new Font("Segoe UI", style, size);
    }

    public static Color blend(Color a, Color b, float t) {
        float clamped = Math.max(0f, Math.min(1f, t));
        int r = Math.round(a.getRed() + (b.getRed() - a.getRed()) * clamped);
        int g = Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * clamped);
        int bl = Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * clamped);
        int al = Math.round(a.getAlpha() + (b.getAlpha() - a.getAlpha()) * clamped);
        return new Color(r, g, bl, al);
    }

    public static float easeOutCubic(float t) {
        float inv = 1f - Math.max(0f, Math.min(1f, t));
        return 1f - inv * inv * inv;
    }

    public static float easeOutBack(float t) {
        float clamped = Math.max(0f, Math.min(1f, t));
        float c1 = 1.45f;
        float c3 = c1 + 1f;
        float x = clamped - 1f;
        return 1f + c3 * x * x * x + c1 * x * x;
    }

    public static JTextField createStyledTextField(int columns) {
        JTextField field = new JTextField(columns);
        field.setFont(createFont(Font.BOLD, 16));
        field.setBackground(BG_INPUT);
        field.setForeground(TEXT_DARK);
        field.setCaretColor(ACCENT_CRIMSON);
        field.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(203, 213, 225), 2, true),
                BorderFactory.createEmptyBorder(9, 14, 9, 14)
        ));
        return field;
    }

    public static class CircleBadge extends JComponent {
        private String text;
        private Color badgeColor;
        private final int diameter;

        public CircleBadge(String text, Color badgeColor, int diameter) {
            this.text = text;
            this.badgeColor = badgeColor;
            this.diameter = diameter;
            setOpaque(false);
            setPreferredSize(new Dimension(diameter + 6, diameter + 6));
            setMinimumSize(new Dimension(diameter + 6, diameter + 6));
            setMaximumSize(new Dimension(diameter + 6, diameter + 6));
        }

        public void setText(String text) {
            this.text = text;
            repaint();
        }

        public void setBadgeColor(Color color) {
            this.badgeColor = color;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int x = (getWidth() - diameter) / 2;
            int y = (getHeight() - diameter) / 2;

            g2.setColor(new Color(0, 20, 95, 95));
            g2.fill(new Ellipse2D.Float(x + 2, y + 3, diameter, diameter));

            g2.setColor(badgeColor);
            g2.fill(new Ellipse2D.Float(x, y, diameter, diameter));

            g2.setColor(Color.WHITE);
            g2.setStroke(new BasicStroke(3.0f));
            g2.draw(new Ellipse2D.Float(x + 1, y + 1, diameter - 2, diameter - 2));

            g2.setFont(createFont(Font.BOLD, Math.round(diameter * 0.50f)));
            FontMetrics fm = g2.getFontMetrics();
            int tx = x + (diameter - fm.stringWidth(text)) / 2;
            int ty = y + (diameter - fm.getHeight()) / 2 + fm.getAscent();
            g2.setColor(Color.WHITE);
            g2.drawString(text, tx, ty);

            g2.dispose();
        }
    }

    public static class QuizPillCard extends JPanel {
        private float slideProgress = 1f;
        private long slideStartNs;
        private Timer slideTimer;
        private Color flashColor = null;
        private float flashAlpha = 0f;
        private long flashStartNs;
        private Timer flashTimer;

        public QuizPillCard(String badgeText, String htmlBody) {
            this(badgeText, ACCENT_CRIMSON, htmlBody);
        }

        public QuizPillCard(String badgeText, Color badgeColor, String htmlBody) {
            setLayout(new BorderLayout(12, 0));
            setOpaque(false);
            setDoubleBuffered(true);
            setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 18));

            CircleBadge circle = new CircleBadge(badgeText, badgeColor, 40);
            JLabel bodyLabel = new JLabel(htmlBody);
            bodyLabel.setFont(createFont(Font.BOLD, 14));
            bodyLabel.setForeground(TEXT_DARK);
            bodyLabel.setVerticalAlignment(SwingConstants.CENTER);

            add(circle, BorderLayout.WEST);
            add(bodyLabel, BorderLayout.CENTER);
        }

        public void slideIn() {
            slideProgress = 0f;
            slideStartNs = System.nanoTime();
            if (slideTimer != null && slideTimer.isRunning()) {
                slideTimer.stop();
            }
            slideTimer = new Timer(12, e -> {
                float t = (System.nanoTime() - slideStartNs) / 240_000_000f;
                if (t >= 1f) {
                    slideProgress = 1f;
                    slideTimer.stop();
                } else {
                    slideProgress = t;
                }
                repaint();
            });
            slideTimer.start();
        }

        public void flash(Color color) {
            this.flashColor = color;
            this.flashAlpha = 1f;
            this.flashStartNs = System.nanoTime();
            if (flashTimer != null && flashTimer.isRunning()) {
                flashTimer.stop();
            }
            flashTimer = new Timer(12, e -> {
                float t = (System.nanoTime() - flashStartNs) / 420_000_000f;
                if (t >= 1f) {
                    flashAlpha = 0f;
                    flashTimer.stop();
                } else {
                    flashAlpha = 1f - t;
                }
                repaint();
            });
            flashTimer.start();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            float eased = easeOutCubic(slideProgress);
            int offsetX = Math.round((1f - eased) * 26f);
            if (slideProgress < 1f) {
                g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0.05f, eased)));
            }
            g2.translate(offsetX, 0);

            int w = getWidth();
            int h = getHeight();
            int arc = Math.min(h - 6, 44);

            g2.setColor(new Color(0, 22, 110, 95));
            g2.fillRoundRect(4, 5, w - 8, h - 7, arc, arc);

            RoundRectangle2D pill = new RoundRectangle2D.Float(2, 2, w - 8, h - 8, arc, arc);
            g2.setColor(BG_WHITE);
            g2.fill(pill);

            if (flashColor != null && flashAlpha > 0f) {
                g2.setColor(new Color(
                        flashColor.getRed(),
                        flashColor.getGreen(),
                        flashColor.getBlue(),
                        Math.round(flashAlpha * 70)
                ));
                g2.fill(pill);
                g2.setStroke(new BasicStroke(3.2f));
                g2.setColor(flashColor);
                g2.draw(pill);
            } else {
                g2.setStroke(new BasicStroke(2.0f));
                g2.setColor(new Color(226, 234, 248));
                g2.draw(pill);
            }

            g2.dispose();
            super.paintComponent(g);
        }
    }

    public static class RoundedCardPanel extends JPanel {
        private final int radius;
        private final Color cardColor;
        private Color baseBorderColor = new Color(255, 255, 255, 95);
        private Color flashColor = null;
        private float flashAlpha = 0f;
        private long flashStartNs;
        private Timer flashTimer;

        private float shakeProgress = 1f;
        private long shakeStartNs;
        private int shakeOffsetX = 0;
        private Timer shakeTimer;

        private float slideProgress = 1f;
        private long slideStartNs;
        private Timer slideTimer;

        public RoundedCardPanel(int radius, Color cardColor) {
            this.radius = radius;
            this.cardColor = cardColor;
            setOpaque(false);
            setDoubleBuffered(true);
        }

        public void flash(Color color) {
            this.flashColor = color;
            this.flashAlpha = 1.0f;
            this.flashStartNs = System.nanoTime();
            if (flashTimer != null && flashTimer.isRunning()) {
                flashTimer.stop();
            }
            flashTimer = new Timer(12, e -> {
                float t = (System.nanoTime() - flashStartNs) / 480_000_000f;
                if (t >= 1f) {
                    flashAlpha = 0f;
                    flashTimer.stop();
                } else {
                    flashAlpha = 1f - t;
                }
                repaint();
            });
            flashTimer.start();
            repaint();
        }

        public void shake() {
            this.shakeProgress = 0f;
            this.shakeOffsetX = 0;
            this.shakeStartNs = System.nanoTime();
            if (shakeTimer != null && shakeTimer.isRunning()) {
                shakeTimer.stop();
            }
            shakeTimer = new Timer(12, e -> {
                float t = (System.nanoTime() - shakeStartNs) / 300_000_000f;
                if (t >= 1f) {
                    shakeProgress = 1f;
                    shakeOffsetX = 0;
                    shakeTimer.stop();
                } else {
                    shakeProgress = t;
                    double damping = 1.0 - t;
                    shakeOffsetX = (int) Math.round(Math.sin(t * Math.PI * 6.0) * 12.0 * damping);
                }
                repaint();
            });
            shakeTimer.start();
        }

        public void slideIn() {
            this.slideProgress = 0f;
            this.slideStartNs = System.nanoTime();
            if (slideTimer != null && slideTimer.isRunning()) {
                slideTimer.stop();
            }
            slideTimer = new Timer(12, e -> {
                float t = (System.nanoTime() - slideStartNs) / 240_000_000f;
                if (t >= 1f) {
                    slideProgress = 1f;
                    slideTimer.stop();
                } else {
                    slideProgress = t;
                }
                repaint();
            });
            slideTimer.start();
        }

        public void setBaseBorderColor(Color borderColor) {
            this.baseBorderColor = borderColor;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            float easedSlide = easeOutCubic(slideProgress);
            int slideY = Math.round((1f - easedSlide) * 18f);
            if (slideProgress < 1f) {
                g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0.05f, easedSlide)));
            }
            g2.translate(shakeOffsetX, slideY);

            int w = getWidth();
            int h = getHeight();

            g2.setColor(new Color(0, 20, 100, 90));
            g2.fill(new RoundRectangle2D.Float(5, 6, w - 9, h - 9, radius, radius));

            RoundRectangle2D shape = new RoundRectangle2D.Float(3, 3, w - 8, h - 8, radius, radius);
            g2.setColor(cardColor);
            g2.fill(shape);

            if (flashColor != null && flashAlpha > 0f) {
                g2.setColor(new Color(
                        flashColor.getRed(),
                        flashColor.getGreen(),
                        flashColor.getBlue(),
                        Math.round(flashAlpha * 75)
                ));
                g2.fill(shape);

                g2.setStroke(new BasicStroke(6.0f));
                g2.setColor(new Color(
                        flashColor.getRed(),
                        flashColor.getGreen(),
                        flashColor.getBlue(),
                        Math.round(flashAlpha * 110)
                ));
                g2.draw(shape);

                g2.setStroke(new BasicStroke(2.8f));
                g2.setColor(blend(baseBorderColor, flashColor, flashAlpha));
                g2.draw(shape);
            } else {
                g2.setStroke(new BasicStroke(2.0f));
                g2.setColor(baseBorderColor);
                g2.draw(shape);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    public static class AnimatedBadgeLabel extends JLabel {
        private final Color accentColor;
        private float pulseAlpha = 0f;
        private long pulseStartNs;
        private Timer pulseTimer;

        public AnimatedBadgeLabel(String text, Color accentColor) {
            super(text);
            this.accentColor = accentColor;
            setFont(FONT_BOLD);
            setForeground(TEXT_PRIMARY);
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(6, 14, 6, 14));
        }

        public void setTextWithPop(String newText) {
            setText(newText);
            pulseAlpha = 1f;
            pulseStartNs = System.nanoTime();
            if (pulseTimer != null && pulseTimer.isRunning()) {
                pulseTimer.stop();
            }
            pulseTimer = new Timer(12, e -> {
                float t = (System.nanoTime() - pulseStartNs) / 480_000_000f;
                if (t >= 1f) {
                    pulseAlpha = 0f;
                    pulseTimer.stop();
                } else {
                    pulseAlpha = 1f - t;
                }
                repaint();
            });
            pulseTimer.start();
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int w = getWidth();
            int h = getHeight();
            RoundRectangle2D pill = new RoundRectangle2D.Float(1, 1, w - 3, h - 3, h - 2, h - 2);

            Color baseBg = BG_CARD_DARK;
            Color bg = pulseAlpha > 0f ? blend(baseBg, accentColor, pulseAlpha * 0.65f) : baseBg;
            g2.setColor(bg);
            g2.fill(pill);

            g2.setStroke(new BasicStroke(pulseAlpha > 0f ? 2.6f : 1.8f));
            g2.setColor(pulseAlpha > 0f ? Color.WHITE : accentColor);
            g2.draw(pill);

            g2.dispose();
            super.paintComponent(g);
        }
    }

    public static class AnimatedButton extends JButton {
        private final Color normalColor;
        private final Color hoverColor;
        private final Color pressedColor;
        private float hoverProgress = 0f;
        private boolean hovering = false;
        private boolean pressing = false;
        private final Timer animTimer;

        public AnimatedButton(String text, Color normalColor, Color hoverColor) {
            super(text);
            this.normalColor = normalColor;
            this.hoverColor = hoverColor;
            this.pressedColor = normalColor.darker();

            setFont(FONT_BOLD);
            setForeground(TEXT_PRIMARY);
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(BorderFactory.createEmptyBorder(10, 18, 10, 18));

            animTimer = new Timer(12, e -> {
                float target = hovering ? 1f : 0f;
                if (Math.abs(hoverProgress - target) < 0.08f) {
                    hoverProgress = target;
                    ((Timer) e.getSource()).stop();
                } else {
                    hoverProgress += hovering ? 0.16f : -0.16f;
                }
                repaint();
            });

            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    if (isEnabled()) {
                        hovering = true;
                        animTimer.start();
                    }
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hovering = false;
                    pressing = false;
                    animTimer.start();
                }

                @Override
                public void mousePressed(MouseEvent e) {
                    if (isEnabled()) {
                        pressing = true;
                        repaint();
                    }
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    pressing = false;
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            Color fill;
            if (!isEnabled()) {
                fill = new Color(36, 72, 165);
            } else if (pressing) {
                fill = pressedColor;
            } else {
                fill = blend(normalColor, hoverColor, hoverProgress);
            }

            int w = getWidth();
            int h = getHeight();
            int yOffset = pressing ? 2 : 0;
            int arc = Math.min(h - 2, 26);

            if (isEnabled()) {
                g2.setColor(new Color(0, 18, 90, 90));
                g2.fillRoundRect(2, 4, w - 4, h - 4, arc, arc);
            }

            g2.setColor(fill);
            g2.fillRoundRect(1, yOffset, w - 3, h - 4, arc, arc);

            if (isEnabled()) {
                int borderAlpha = Math.round(130 + hoverProgress * 125);
                g2.setColor(new Color(255, 255, 255, borderAlpha));
                g2.setStroke(new BasicStroke(hoverProgress > 0.05f ? 2.4f : 1.6f));
                g2.drawRoundRect(2, yOffset + 1, w - 5, h - 6, arc, arc);
            }

            g2.setFont(getFont());
            g2.setColor(isEnabled() ? getForeground() : new Color(170, 195, 245));
            FontMetrics fm = g2.getFontMetrics();
            int textX = (w - fm.stringWidth(getText())) / 2;
            int textY = (h - 2 - fm.getHeight()) / 2 + fm.getAscent() + yOffset;
            g2.drawString(getText(), textX, textY);

            g2.dispose();
        }
    }

    public static class SmoothTimerBar extends JComponent {
        private int totalSeconds = 60;
        private long endMillis = 0;
        private long pausedRemainingMs = 0;
        private boolean running = false;
        private boolean paused = false;
        private float currentFraction = 1f;
        private int displayedSeconds = 60;
        private float pulsePhase = 0f;
        private final Timer tickTimer;

        public SmoothTimerBar() {
            setPreferredSize(new Dimension(400, 32));
            setMinimumSize(new Dimension(200, 32));
            setDoubleBuffered(true);
            tickTimer = new Timer(16, e -> updateTick());
        }

        public void startCountdown(int durationSeconds) {
            this.totalSeconds = Math.max(1, durationSeconds);
            this.endMillis = System.currentTimeMillis() + (durationSeconds * 1000L);
            this.pausedRemainingMs = 0;
            this.currentFraction = 1f;
            this.displayedSeconds = durationSeconds;
            this.paused = false;
            this.running = true;
            tickTimer.start();
            repaint();
        }

        public void pauseCountdown() {
            if (!running || paused) {
                return;
            }
            pausedRemainingMs = Math.max(0, endMillis - System.currentTimeMillis());
            displayedSeconds = (int) Math.ceil(pausedRemainingMs / 1000.0);
            currentFraction = Math.max(0f, Math.min(1f, pausedRemainingMs / (totalSeconds * 1000f)));
            paused = true;
            tickTimer.stop();
            repaint();
        }

        public void resumeCountdown(int remainingSeconds) {
            if (!running) {
                startCountdown(remainingSeconds);
                return;
            }
            paused = false;
            long targetMs = remainingSeconds * 1000L;
            if (pausedRemainingMs > 0 && Math.abs(pausedRemainingMs - targetMs) <= 1200) {
                endMillis = System.currentTimeMillis() + pausedRemainingMs;
            } else {
                endMillis = System.currentTimeMillis() + targetMs;
            }
            pausedRemainingMs = 0;
            tickTimer.start();
            repaint();
        }

        public void syncRemainingSeconds(int remainingSeconds) {
            if (!running || paused) {
                return;
            }
            long expectedEnd = System.currentTimeMillis() + (remainingSeconds * 1000L);
            if (Math.abs(expectedEnd - endMillis) > 1200) {
                endMillis = expectedEnd;
            }
        }

        public void stopCountdown() {
            running = false;
            paused = false;
            pausedRemainingMs = 0;
            tickTimer.stop();
            repaint();
        }

        private void updateTick() {
            if (!running || paused) {
                return;
            }
            long remainingMs = Math.max(0, endMillis - System.currentTimeMillis());
            currentFraction = Math.max(0f, Math.min(1f, remainingMs / (totalSeconds * 1000f)));
            displayedSeconds = (int) Math.ceil(remainingMs / 1000.0);
            pulsePhase += 0.2f;
            if (remainingMs <= 0) {
                running = false;
                tickTimer.stop();
            }
            repaint();
        }

        private Color computeBarColor() {
            if (paused) {
                return ACCENT_CYAN;
            }
            if (displayedSeconds <= 15) {
                float pulse = (float) ((Math.sin(pulsePhase) + 1.0) * 0.5);
                return blend(ACCENT_CRIMSON, new Color(255, 110, 140), pulse * 0.55f);
            }
            if (currentFraction > 0.5f) {
                float t = (1f - currentFraction) / 0.5f;
                return blend(ACCENT_GREEN, ACCENT_YELLOW, t);
            }
            float t = (0.5f - currentFraction) / 0.25f;
            return blend(ACCENT_YELLOW, ACCENT_CRIMSON, t);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int w = getWidth();
            int h = getHeight();
            int trackH = h - 4;

            g2.setColor(new Color(0, 20, 100, 95));
            g2.fillRoundRect(2, 4, w - 4, trackH, trackH, trackH);

            g2.setColor(BG_PILL_TRACK);
            g2.fillRoundRect(2, 1, w - 4, trackH, trackH, trackH);

            int innerPad = 4;
            int innerW = w - innerPad * 2;
            int innerH = trackH - innerPad * 2 + 2;
            int fillW = Math.round(innerW * currentFraction);
            Color barColor = computeBarColor();
            if (fillW > 0) {
                GradientPaint gp = new GradientPaint(innerPad, 0, barColor.brighter(), innerPad + fillW, 0, barColor);
                g2.setPaint(gp);
                g2.fillRoundRect(innerPad, 4, Math.max(fillW, Math.min(innerH, fillW)), innerH, innerH, innerH);
            }

            if (!paused && running && displayedSeconds <= 15) {
                float pulse = (float) ((Math.sin(pulsePhase) + 1.0) * 0.5);
                g2.setColor(blend(Color.WHITE, ACCENT_CRIMSON, 0.5f + pulse * 0.5f));
                g2.setStroke(new BasicStroke(3.0f));
            } else {
                g2.setColor(Color.WHITE);
                g2.setStroke(new BasicStroke(2.6f));
            }
            g2.drawRoundRect(2, 1, w - 5, trackH - 1, trackH, trackH);

            String label = paused
                    ? String.format("EN PAUSA: %02ds", displayedSeconds)
                    : String.format("TIEMPO: %02ds", displayedSeconds);
            g2.setFont(FONT_BOLD);
            FontMetrics fm = g2.getFontMetrics();
            int tx = (w - fm.stringWidth(label)) / 2;
            int ty = 1 + (trackH - fm.getHeight()) / 2 + fm.getAscent();

            g2.setColor(new Color(255, 255, 255, 190));
            g2.drawString(label, tx + 1, ty + 1);
            g2.setColor(TEXT_DARK);
            g2.drawString(label, tx, ty);

            g2.dispose();
        }
    }

    public static class FadeImagePanel extends JPanel {
        private BufferedImage image;
        private float progress = 1f;
        private long animStartNs;
        private boolean dramaticReveal = false;
        private boolean polaroidFrame = true;
        private Color glowColor = null;
        private float glowPhase = 0f;
        private final Timer animTimer;
        private final Timer glowTimer;
        private String placeholderText = "Esperando imagen...";

        public FadeImagePanel() {
            setOpaque(false);
            setDoubleBuffered(true);
            setPreferredSize(new Dimension(400, 340));
            animTimer = new Timer(12, e -> {
                float durationNs = dramaticReveal ? 340_000_000f : 260_000_000f;
                float t = (System.nanoTime() - animStartNs) / durationNs;
                if (t >= 1f) {
                    progress = 1f;
                    ((Timer) e.getSource()).stop();
                } else {
                    progress = t;
                }
                repaint();
                Toolkit.getDefaultToolkit().sync();
            });
            glowTimer = new Timer(28, e -> {
                glowPhase += 0.14f;
                repaint();
            });
        }

        public void setDramaticReveal(boolean dramatic) {
            this.dramaticReveal = dramatic;
        }

        public void setPolaroidFrame(boolean enabled) {
            this.polaroidFrame = enabled;
            repaint();
        }

        public void setCelebrationGlow(Color color) {
            this.glowColor = color;
            if (color != null) {
                if (!glowTimer.isRunning()) {
                    glowTimer.start();
                }
            } else {
                glowTimer.stop();
            }
            repaint();
        }

        public void setImage(BufferedImage newImage) {
            this.image = newImage;
            this.progress = 0f;
            this.animStartNs = System.nanoTime();
            animTimer.restart();
            repaint();
        }

        public void setPlaceholderText(String text) {
            this.placeholderText = text;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(
                    RenderingHints.KEY_INTERPOLATION,
                    progress < 1f ? RenderingHints.VALUE_INTERPOLATION_BILINEAR : RenderingHints.VALUE_INTERPOLATION_BICUBIC
            );

            int frameThickness = polaroidFrame ? 12 : 0;
            int pad = (glowColor != null ? 20 : 12) + frameThickness;
            int availW = getWidth() - pad * 2;
            int availH = getHeight() - pad * 2;
            if (availW <= 10 || availH <= 10) {
                g2.dispose();
                return;
            }

            if (image == null) {
                g2.setColor(BG_WHITE);
                g2.fillRoundRect(pad - 8, pad - 8, availW + 16, availH + 16, 10, 10);
                g2.setColor(BG_PILL_TRACK);
                g2.fillRect(pad, pad, availW, availH);
                g2.setColor(TEXT_DARK);
                g2.setFont(FONT_BOLD);
                FontMetrics fm = g2.getFontMetrics();
                int x = pad + (availW - fm.stringWidth(placeholderText)) / 2;
                int y = pad + (availH - fm.getHeight()) / 2 + fm.getAscent();
                g2.drawString(placeholderText, x, y);
                g2.dispose();
                return;
            }

            float alpha = easeOutCubic(progress);
            float scaleCurve = dramaticReveal ? easeOutBack(progress) : easeOutCubic(progress);
            double minScale = dramaticReveal ? 0.65 : 0.82;
            double baseScale = Math.min((double) availW / image.getWidth(), (double) availH / image.getHeight());
            double animScale = baseScale * (minScale + (1.0 - minScale) * scaleCurve);

            int drawW = Math.max(1, (int) Math.round(image.getWidth() * animScale));
            int drawH = Math.max(1, (int) Math.round(image.getHeight() * animScale));
            int liftY = (int) Math.round((1f - alpha) * (dramaticReveal ? 26f : 18f));
            int drawX = (getWidth() - drawW) / 2;
            int drawY = (getHeight() - drawH) / 2 + liftY;

            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, Math.min(1f, alpha))));

            int fx = drawX - frameThickness;
            int fy = drawY - frameThickness;
            int fw = drawW + frameThickness * 2;
            int fh = drawH + frameThickness * 2;

            if (glowColor != null) {
                float pulse = (float) ((Math.sin(glowPhase) + 1.0) * 0.5);
                for (int layer = 3; layer >= 1; layer--) {
                    int spread = layer * 6;
                    int haloAlpha = Math.round((36 + pulse * 48) / layer * alpha);
                    g2.setColor(new Color(glowColor.getRed(), glowColor.getGreen(), glowColor.getBlue(), Math.max(0, Math.min(255, haloAlpha))));
                    g2.fillRoundRect(fx - spread, fy - spread, fw + spread * 2, fh + spread * 2, 16 + spread, 16 + spread);
                }
            }

            g2.setColor(new Color(0, 18, 95, 115));
            g2.fillRoundRect(fx + 5, fy + 7, fw, fh, 10, 10);

            if (polaroidFrame) {
                g2.setColor(Color.WHITE);
                g2.fillRoundRect(fx, fy, fw, fh, 8, 8);
            }

            RoundRectangle2D clip = new RoundRectangle2D.Float(drawX, drawY, drawW, drawH, 6, 6);
            g2.setClip(clip);
            g2.drawImage(image, drawX, drawY, drawW, drawH, null);
            g2.setClip(null);

            if (glowColor != null) {
                g2.setColor(glowColor);
                g2.setStroke(new BasicStroke(3.2f));
                g2.drawRoundRect(fx, fy, fw, fh, 8, 8);
            }
            g2.dispose();
        }
    }

    public static class FadeLabel extends JLabel {
        private float progress = 1f;
        private long fadeStartNs;
        private final Timer fadeTimer;

        public FadeLabel(String text) {
            super(text);
            fadeTimer = new Timer(12, e -> {
                float t = (System.nanoTime() - fadeStartNs) / 220_000_000f;
                if (t >= 1f) {
                    progress = 1f;
                    ((Timer) e.getSource()).stop();
                } else {
                    progress = t;
                }
                repaint();
            });
        }

        public void setTextAnimated(String text, Color color) {
            setForeground(color);
            setText(text);
            progress = 0f;
            fadeStartNs = System.nanoTime();
            fadeTimer.restart();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            float eased = easeOutCubic(progress);
            int offsetY = Math.round((1f - eased) * 10f);
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, Math.min(1f, eased))));
            g2.translate(0, offsetY);
            super.paintComponent(g2);
            g2.dispose();
        }
    }

    public static class AudioWaveIndicator extends JPanel {
        private static final int BAR_COUNT = 7;
        private final float[] phases = new float[BAR_COUNT];
        private boolean playing = false;
        private String statusText = "Audio listo";
        private final Timer waveTimer;

        public AudioWaveIndicator() {
            setOpaque(false);
            setDoubleBuffered(true);
            setPreferredSize(new Dimension(280, 32));
            for (int i = 0; i < BAR_COUNT; i++) {
                phases[i] = i * 0.75f;
            }
            waveTimer = new Timer(24, e -> {
                for (int i = 0; i < BAR_COUNT; i++) {
                    phases[i] += 0.26f + (i % 3) * 0.06f;
                }
                repaint();
            });
        }

        public void setPlaying(boolean isPlaying, String label) {
            this.playing = isPlaying;
            this.statusText = label;
            if (isPlaying) {
                waveTimer.start();
            } else {
                waveTimer.stop();
            }
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int h = getHeight();
            int startX = 6;
            int barW = 5;
            int gap = 4;
            int maxBarH = h - 10;

            for (int i = 0; i < BAR_COUNT; i++) {
                float factor = playing
                        ? (float) (0.25 + 0.75 * ((Math.sin(phases[i]) + 1.0) * 0.5))
                        : 0.18f;
                int bh = Math.max(4, Math.round(maxBarH * factor));
                int bx = startX + i * (barW + gap);
                int by = (h - bh) / 2;

                g2.setColor(playing ? blend(ACCENT_YELLOW, ACCENT_GREEN, (float) i / (BAR_COUNT - 1)) : TEXT_MUTED);
                g2.fillRoundRect(bx, by, barW, bh, 4, 4);
            }

            int textX = startX + BAR_COUNT * (barW + gap) + 10;
            g2.setFont(FONT_BOLD);
            g2.setColor(playing ? Color.WHITE : TEXT_MUTED);
            FontMetrics fm = g2.getFontMetrics();
            int textY = (h - fm.getHeight()) / 2 + fm.getAscent();
            g2.drawString(statusText, textX, textY);

            g2.dispose();
        }
    }

    public static class CelebrationPanel extends JPanel {
        private static class Particle {
            float x, y, vx, vy, size, angle, vAngle;
            Color color;
        }

        private final List<Particle> particles = new ArrayList<>();
        private final Random random = new Random();
        private final Timer animTimer;
        private boolean celebrating = false;
        private long lastStepNs = 0;
        private BufferedImage cachedBg;

        public CelebrationPanel(LayoutManager layout) {
            super(layout);
            setBackground(BG_MAIN);
            setDoubleBuffered(true);
            animTimer = new Timer(16, e -> stepParticles());
        }

        public void startCelebration(Color... palette) {
            Color[] colors = (palette != null && palette.length > 0)
                    ? palette
                    : new Color[]{ACCENT_GREEN, ACCENT_YELLOW, ACCENT_CRIMSON, Color.WHITE, ACCENT_CYAN};
            particles.clear();
            int w = Math.max(960, getWidth());
            int h = Math.max(660, getHeight());
            for (int i = 0; i < 60; i++) {
                Particle p = new Particle();
                p.x = random.nextFloat() * w;
                p.y = -random.nextFloat() * h * 0.9f;
                p.vx = (random.nextFloat() - 0.5f) * 110f;
                p.vy = 95f + random.nextFloat() * 145f;
                p.size = 6f + random.nextFloat() * 7f;
                p.angle = random.nextFloat() * 6.28f;
                p.vAngle = (random.nextFloat() - 0.5f) * 9f;
                p.color = colors[random.nextInt(colors.length)];
                particles.add(p);
            }
            celebrating = true;
            lastStepNs = System.nanoTime();
            animTimer.start();
            repaint();
        }

        public void stopCelebration() {
            celebrating = false;
            animTimer.stop();
            particles.clear();
            repaint();
        }

        private void stepParticles() {
            long now = System.nanoTime();
            float dt = Math.min(0.05f, (now - lastStepNs) / 1_000_000_000f);
            lastStepNs = now;

            int w = Math.max(1, getWidth());
            int h = Math.max(1, getHeight());
            for (Particle p : particles) {
                p.x += p.vx * dt;
                p.y += p.vy * dt;
                p.angle += p.vAngle * dt;
                if (p.y > h + 20) {
                    p.y = -15f - random.nextFloat() * 60f;
                    p.x = random.nextFloat() * w;
                }
                if (p.x < -20) {
                    p.x = w + 10;
                } else if (p.x > w + 20) {
                    p.x = -10;
                }
            }
            repaint();
            Toolkit.getDefaultToolkit().sync();
        }

        // Cachea el fondo radial para evitar repintar gradientes pesados en cada frame.
        private void ensureBackgroundCache(int w, int h) {
            if (cachedBg != null && cachedBg.getWidth() == w && cachedBg.getHeight() == h) {
                return;
            }
            BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            Graphics2D g2 = img.createGraphics();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            float cx = w * 0.5f;
            float cy = h * 0.48f;
            float radius = Math.max(w, h) * 0.72f;
            if (radius > 1f) {
                RadialGradientPaint rgp = new RadialGradientPaint(
                        new Point2D.Float(cx, cy),
                        radius,
                        new float[]{0.0f, 0.55f, 1.0f},
                        new Color[]{BG_MAIN_CENTER, BG_MAIN, BG_MAIN_EDGE}
                );
                g2.setPaint(rgp);
                g2.fillRect(0, 0, w, h);
            } else {
                g2.setColor(BG_MAIN);
                g2.fillRect(0, 0, w, h);
            }

            g2.setStroke(new BasicStroke(24f));
            for (int r = 130; r < Math.max(w, h) + 200; r += 115) {
                g2.setColor(new Color(255, 255, 255, 11));
                g2.drawOval(Math.round(cx - r), Math.round(cy - r), r * 2, r * 2);
            }
            g2.dispose();
            cachedBg = img;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            ensureBackgroundCache(w, h);
            g.drawImage(cachedBg, 0, 0, null);

            if (!celebrating || particles.isEmpty()) {
                return;
            }
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            for (Particle p : particles) {
                Graphics2D pg = (Graphics2D) g2.create();
                pg.translate(p.x, p.y);
                pg.rotate(p.angle);
                pg.setColor(new Color(p.color.getRed(), p.color.getGreen(), p.color.getBlue(), 210));
                pg.fillRoundRect(
                        Math.round(-p.size / 2f),
                        Math.round(-p.size / 4f),
                        Math.round(p.size),
                        Math.round(p.size * 0.55f),
                        3,
                        3
                );
                pg.dispose();
            }
            g2.dispose();
        }
    }
}
