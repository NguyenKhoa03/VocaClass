package vn.vocaclass.common;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Component;

/** Yes/No confirmation that keeps the active look-and-feel colors and uses readable black labels. */
public final class ConfirmDialog {
    private ConfirmDialog() { }

    public static int showYesNo(Component parent, Object message, String title) {
        JButton yes = button(UIManager.getString("OptionPane.yesButtonText"), "Yes");
        JButton no = button(UIManager.getString("OptionPane.noButtonText"), "No");
        JOptionPane pane = new JOptionPane(message, JOptionPane.QUESTION_MESSAGE,
                JOptionPane.YES_NO_OPTION, null, new Object[]{yes, no}, yes);
        JDialog dialog = pane.createDialog(parent, title);
        yes.addActionListener(event -> { pane.setValue(JOptionPane.YES_OPTION); dialog.setVisible(false); });
        no.addActionListener(event -> { pane.setValue(JOptionPane.NO_OPTION); dialog.setVisible(false); });
        yes.setForeground(Color.BLACK);
        no.setForeground(Color.BLACK);
        dialog.setVisible(true);
        dialog.dispose();
        Object value = pane.getValue();
        if (value instanceof Integer answer) return answer;
        return JOptionPane.CLOSED_OPTION;
    }

    private static JButton button(String localized, String fallback) {
        JButton button = new JButton(localized == null || localized.isBlank() ? fallback : localized);
        Color background = UIManager.getColor("Button.background");
        if (background != null) button.setBackground(background);
        button.setForeground(Color.BLACK);
        return button;
    }
}
