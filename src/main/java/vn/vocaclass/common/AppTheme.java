package vn.vocaclass.common;

import javax.swing.UIManager;
import java.awt.Color;

/** Shared high-contrast Swing theme used by both the Client and Server windows. */
public final class AppTheme {
    public static final Color BACKGROUND = Color.WHITE;
    public static final Color FOREGROUND = Color.BLACK;
    public static final Color MUTED = new Color(55, 55, 55);
    public static final Color SELECTION = new Color(210, 230, 250);

    private AppTheme() { }

    public static void apply() {
        UIManager.put("Panel.background", BACKGROUND);
        UIManager.put("Label.foreground", FOREGROUND);
        UIManager.put("Button.background", BACKGROUND);
        UIManager.put("Button.foreground", FOREGROUND);
        UIManager.put("Button.disabledText", FOREGROUND);
        UIManager.put("TextField.background", BACKGROUND);
        UIManager.put("TextField.foreground", FOREGROUND);
        UIManager.put("TextField.caretForeground", FOREGROUND);
        UIManager.put("PasswordField.background", BACKGROUND);
        UIManager.put("PasswordField.foreground", FOREGROUND);
        UIManager.put("PasswordField.caretForeground", FOREGROUND);
        UIManager.put("TextArea.background", BACKGROUND);
        UIManager.put("TextArea.foreground", FOREGROUND);
        UIManager.put("TextArea.caretForeground", FOREGROUND);
        UIManager.put("TextPane.background", BACKGROUND);
        UIManager.put("TextPane.foreground", FOREGROUND);
        UIManager.put("EditorPane.background", BACKGROUND);
        UIManager.put("EditorPane.foreground", FOREGROUND);
        UIManager.put("FormattedTextField.background", BACKGROUND);
        UIManager.put("FormattedTextField.foreground", FOREGROUND);
        UIManager.put("CheckBox.background", BACKGROUND);
        UIManager.put("CheckBox.foreground", FOREGROUND);
        UIManager.put("RadioButton.background", BACKGROUND);
        UIManager.put("RadioButton.foreground", FOREGROUND);
        UIManager.put("ComboBox.background", BACKGROUND);
        UIManager.put("ComboBox.foreground", FOREGROUND);
        UIManager.put("List.background", BACKGROUND);
        UIManager.put("List.foreground", FOREGROUND);
        UIManager.put("ScrollPane.background", BACKGROUND);
        UIManager.put("Viewport.background", BACKGROUND);
        UIManager.put("Table.background", BACKGROUND);
        UIManager.put("Table.foreground", FOREGROUND);
        UIManager.put("Table.selectionBackground", SELECTION);
        UIManager.put("Table.selectionForeground", FOREGROUND);
        UIManager.put("TableHeader.background", BACKGROUND);
        UIManager.put("TableHeader.foreground", FOREGROUND);
        UIManager.put("TabbedPane.background", BACKGROUND);
        UIManager.put("TabbedPane.foreground", FOREGROUND);
        UIManager.put("TabbedPane.selected", BACKGROUND);
        UIManager.put("TabbedPane.selectedForeground", FOREGROUND);
        UIManager.put("OptionPane.background", BACKGROUND);
        UIManager.put("OptionPane.messageForeground", FOREGROUND);
        UIManager.put("Menu.background", BACKGROUND);
        UIManager.put("Menu.foreground", FOREGROUND);
        UIManager.put("MenuItem.background", BACKGROUND);
        UIManager.put("MenuItem.foreground", FOREGROUND);
        UIManager.put("TitledBorder.titleColor", FOREGROUND);
    }
}
