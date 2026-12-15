package vn.vocaclass.client;

import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.UIManager;
import javax.swing.BorderFactory;
import javax.swing.border.EmptyBorder;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.Arrays;
import java.util.Locale;

/** Client-only palette and reusable Swing surfaces. The Server keeps its separate theme. */
public final class ClientTheme {
    public static final Color NAVY = Color.BLACK;
    public static final Color CREAM = new Color(0xfdeee6);
    public static final Color TERRACOTTA = new Color(0xc2481c);
    public static final Color ORANGE_HOVER = new Color(0xfbdccb);
    public static final Color BLUE_HOVER = new Color(0xe9f1f8);
    public static final Color SLATE = Color.BLACK;
    public static final Color SECONDARY_BLUE = Color.BLACK;
    public static final Color LIGHT_BLUE = new Color(0xe3edf7);
    public static final Color CONTENT = new Color(0xf6f8fb);
    public static final Color CARD = Color.WHITE;
    public static final Color BORDER = new Color(0xdce4ee);

    private static final int CORNER = 12;
    private static final Color SHADOW = new Color(30, 45, 76, 18);
    private static final String FONT_NAME = preferredFont();

    private ClientTheme() { }

    public static void apply() {
        Font regular = new Font(FONT_NAME, Font.PLAIN, 14);
        Font bold = new Font(FONT_NAME, Font.BOLD, 14);
        UIManager.put("defaultFont", regular);
        UIManager.put("Label.font", regular);
        UIManager.put("Button.font", bold);
        UIManager.put("TextField.font", regular);
        UIManager.put("PasswordField.font", regular);
        UIManager.put("TextArea.font", regular);
        UIManager.put("RadioButton.font", regular);
        UIManager.put("ComboBox.font", regular);
        UIManager.put("Table.font", regular);
        UIManager.put("TableHeader.font", bold);

        UIManager.put("Panel.background", CONTENT);
        UIManager.put("Label.foreground", NAVY);
        UIManager.put("Button.background", TERRACOTTA);
        UIManager.put("Button.foreground", Color.BLACK);
        UIManager.put("Button.disabledText", Color.BLACK);
        UIManager.put("TextField.background", CARD);
        UIManager.put("TextField.foreground", NAVY);
        UIManager.put("TextField.caretForeground", NAVY);
        UIManager.put("TextField.border", BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER, 1, true), new EmptyBorder(6, 10, 6, 10)));
        UIManager.put("PasswordField.background", CARD);
        UIManager.put("PasswordField.foreground", NAVY);
        UIManager.put("PasswordField.caretForeground", NAVY);
        UIManager.put("PasswordField.border", BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER, 1, true), new EmptyBorder(6, 10, 6, 10)));
        UIManager.put("TextArea.background", CARD);
        UIManager.put("TextArea.foreground", Color.BLACK);
        UIManager.put("TextArea.caretForeground", Color.BLACK);
        UIManager.put("TextPane.foreground", Color.BLACK);
        UIManager.put("TextPane.caretForeground", Color.BLACK);
        UIManager.put("EditorPane.foreground", Color.BLACK);
        UIManager.put("EditorPane.caretForeground", Color.BLACK);
        UIManager.put("FormattedTextField.foreground", Color.BLACK);
        UIManager.put("CheckBox.foreground", Color.BLACK);
        UIManager.put("RadioButton.foreground", Color.BLACK);
        UIManager.put("ToggleButton.foreground", Color.BLACK);
        UIManager.put("ComboBox.background", CARD);
        UIManager.put("ComboBox.foreground", Color.BLACK);
        UIManager.put("ComboBox.selectionForeground", Color.BLACK);
        UIManager.put("List.background", CARD);
        UIManager.put("List.foreground", Color.BLACK);
        UIManager.put("List.selectionForeground", Color.BLACK);
        UIManager.put("ScrollPane.background", CONTENT);
        UIManager.put("Viewport.background", CONTENT);
        UIManager.put("Table.background", CARD);
        UIManager.put("Table.foreground", NAVY);
        UIManager.put("Table.selectionBackground", LIGHT_BLUE);
        UIManager.put("Table.selectionForeground", NAVY);
        UIManager.put("TableHeader.background", LIGHT_BLUE);
        UIManager.put("TableHeader.foreground", Color.BLACK);
        UIManager.put("ToolTip.foreground", Color.BLACK);
        UIManager.put("Spinner.foreground", Color.BLACK);
        UIManager.put("TabbedPane.foreground", Color.BLACK);
        UIManager.put("TabbedPane.selectedForeground", Color.BLACK);
        UIManager.put("OptionPane.background", CARD);
        UIManager.put("OptionPane.foreground", Color.BLACK);
        UIManager.put("OptionPane.messageForeground", Color.BLACK);
        UIManager.put("OptionPane.buttonForeground", Color.BLACK);
        UIManager.put("TitledBorder.titleColor", NAVY);
    }

    public static Icon navigationIcon(String label, Color color) {
        String key = switch (label) {
            case "Trang chủ" -> "home";
            case "Danh sách phòng" -> "rooms";
            case "Tạo phòng" -> "create";
            case "Học từ vựng" -> "vocabulary";
            case "Bài học từ vựng" -> "lessons";
            case "Lịch sử & kết quả" -> "history";
            case "Đăng xuất" -> "logout";
            default -> "book";
        };
        return new GlyphIcon(key, color);
    }

    public static final class CardPanel extends JPanel {
        public CardPanel() {
            setOpaque(false);
            setBackground(CARD);
            setBorder(new EmptyBorder(16, 18, 16, 18));
        }

        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int width = getWidth() - 2;
            int height = getHeight() - 2;
            g.setColor(SHADOW);
            g.fill(new RoundRectangle2D.Float(1, 3, width, height, CORNER, CORNER));
            g.setColor(getBackground());
            g.fill(new RoundRectangle2D.Float(0, 0, width, height - 2, CORNER, CORNER));
            g.setColor(BORDER);
            g.setStroke(new BasicStroke(1f));
            g.draw(new RoundRectangle2D.Float(0.5f, 0.5f, width - 1, height - 3, CORNER, CORNER));
            g.dispose();
        }
    }

    public static final class SoftButton extends JButton {
        private Color baseForeground;
        private Color hoverBackground;
        private Color hoverForeground;

        public SoftButton(String text, Color background, Color foreground, Color hoverBackground,
                          Color hoverForeground) {
            super(text);
            this.hoverBackground = hoverBackground;
            this.hoverForeground = hoverForeground;
            setPalette(background, foreground, hoverBackground, hoverForeground);
            setFont(new Font(FONT_NAME, Font.BOLD, 14));
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setBorder(new EmptyBorder(8, 14, 8, 14));
            setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
            getModel().addChangeListener(event -> refreshForeground());
        }

        public void setPalette(Color background, Color foreground, Color hoverBackground, Color hoverForeground) {
            this.hoverBackground = hoverBackground;
            this.hoverForeground = hoverForeground;
            this.baseForeground = foreground;
            setBackground(background);
            refreshForeground();
            repaint();
        }

        private void refreshForeground() {
            Color current = !isEnabled() ? SLATE
                    : getModel().isRollover() || getModel().isPressed() ? hoverForeground : baseForeground;
            if (!current.equals(getForeground())) setForeground(current);
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color fill = getModel().isPressed() ? hoverBackground : getModel().isRollover() ? hoverBackground : getBackground();
            g.setColor(isEnabled() ? fill : new Color(0xe8edf3));
            g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, CORNER, CORNER);
            g.setColor(new Color(BORDER.getRed(), BORDER.getGreen(), BORDER.getBlue(), 190));
            g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, CORNER, CORNER);
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    private static final class GlyphIcon implements Icon {
        private final String kind;
        private final Color color;
        private static final int SIZE = 18;

        private GlyphIcon(String kind, Color color) { this.kind = kind; this.color = color; }
        @Override public int getIconWidth() { return SIZE; }
        @Override public int getIconHeight() { return SIZE; }

        @Override public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.translate(x, y);
            g.setColor(color);
            g.setStroke(new BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            switch (kind) {
                case "home" -> {
                    Path2D roof = new Path2D.Float(); roof.moveTo(2, 8); roof.lineTo(9, 2); roof.lineTo(16, 8); g.draw(roof);
                    g.drawRoundRect(4, 8, 10, 8, 1, 1); g.drawLine(8, 16, 8, 11); g.drawLine(10, 11, 10, 16);
                }
                case "rooms" -> {
                    g.drawRoundRect(2, 3, 7, 11, 2, 2); g.drawRoundRect(10, 5, 6, 10, 2, 2);
                    g.drawLine(4, 6, 7, 6); g.drawLine(12, 8, 14, 8);
                }
                case "create" -> {
                    g.drawOval(2, 2, 14, 14); g.drawLine(9, 5, 9, 13); g.drawLine(5, 9, 13, 9);
                }
                case "vocabulary", "lessons", "book" -> {
                    Path2D pages = new Path2D.Float(); pages.moveTo(2, 4); pages.quadTo(6, 3, 9, 6); pages.quadTo(12, 3, 16, 4);
                    pages.lineTo(16, 15); pages.quadTo(12, 14, 9, 17); pages.quadTo(6, 14, 2, 15); pages.closePath(); g.draw(pages);
                    g.drawLine(9, 6, 9, 16); g.drawLine(4, 7, 7, 8); g.drawLine(11, 8, 14, 7);
                }
                case "history" -> {
                    g.drawOval(2, 2, 14, 14); g.drawLine(9, 5, 9, 9); g.drawLine(9, 9, 12, 11);
                    g.drawLine(2, 5, 4, 5); g.drawLine(2, 5, 2, 8);
                }
                case "logout" -> {
                    g.drawRoundRect(2, 3, 9, 12, 2, 2); g.drawLine(7, 9, 16, 9);
                    g.drawLine(12, 5, 16, 9); g.drawLine(12, 13, 16, 9);
                }
                default -> g.drawOval(3, 3, 12, 12);
            }
            g.dispose();
        }
    }

    private static String preferredFont() {
        String[] installed = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames(Locale.ROOT);
        if (Arrays.stream(installed).anyMatch(name -> name.equalsIgnoreCase("Be Vietnam Pro"))) return "Be Vietnam Pro";
        if (Arrays.stream(installed).anyMatch(name -> name.equalsIgnoreCase("Segoe UI"))) return "Segoe UI";
        return Font.DIALOG;
    }
}
