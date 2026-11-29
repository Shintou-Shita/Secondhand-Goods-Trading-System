package com.campus.market.ui;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.Insets;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.UIManager;
import javax.swing.table.JTableHeader;

/** 界面主题。使用校园青绿色与暖橙色，统一字体、间距和控件样式。 */
public final class Theme {

  public static final Color BG = new Color(0xF3F7F6);
  public static final Color CARD = Color.WHITE;
  public static final Color INK = new Color(0x16302C);
  public static final Color MUTED = new Color(0x667A76);
  public static final Color TEAL = new Color(0x0F766E);
  public static final Color TEAL_DARK = new Color(0x0B5D57);
  public static final Color MINT = new Color(0xE1F2EE);
  public static final Color AMBER = new Color(0xD97706);
  public static final Color AMBER_LIGHT = new Color(0xFFF3DE);
  public static final Color RED = new Color(0xB42318);
  public static final Color RED_LIGHT = new Color(0xFCE8E6);
  public static final Color BLUE = new Color(0x2563EB);
  public static final Color BORDER = new Color(0xD8E4E1);

  public static final String FONT_FAMILY = "Noto Sans CJK SC";

  private Theme() {}

  /** 安装全局 Swing 样式。 */
  public static void install() {
    Font base = font(Font.PLAIN, 14);
    UIManager.put("Label.font", base);
    UIManager.put("Button.font", base);
    UIManager.put("TextField.font", base);
    UIManager.put("TextArea.font", base);
    UIManager.put("ComboBox.font", base);
    UIManager.put("Table.font", base);
    UIManager.put("TableHeader.font", font(Font.BOLD, 13));
    UIManager.put("Table.rowHeight", 34);
    UIManager.put("Table.showGrid", false);
    UIManager.put("Table.intercellSpacing", new java.awt.Dimension(0, 0));
    UIManager.put("Table.selectionBackground", MINT);
    UIManager.put("Table.selectionForeground", INK);
    UIManager.put("TableHeader.background", new Color(0xF7FAF9));
    UIManager.put("TableHeader.foreground", MUTED);
    UIManager.put("Panel.background", BG);
    UIManager.put("OptionPane.messageFont", base);
    UIManager.put("OptionPane.buttonFont", base);
    UIManager.put("ToolTip.font", font(Font.PLAIN, 12));
  }

  public static Font font(int style, int size) {
    return new Font(FONT_FAMILY, style, size);
  }

  public static JLabel title(String text, int size) {
    JLabel label = new JLabel(text);
    label.setFont(font(Font.BOLD, size));
    label.setForeground(INK);
    return label;
  }

  public static JLabel muted(String text) {
    JLabel label = new JLabel(text);
    label.setFont(font(Font.PLAIN, 13));
    label.setForeground(MUTED);
    return label;
  }

  public static JPanel card() {
    JPanel panel = new JPanel();
    panel.setBackground(CARD);
    panel.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(BORDER),
            BorderFactory.createEmptyBorder(16, 18, 16, 18)));
    return panel;
  }

  public static JButton primary(String text) {
    return button(text, TEAL, Color.WHITE, TEAL_DARK);
  }

  public static JButton secondary(String text) {
    return button(text, MINT, TEAL_DARK, new Color(0xC7E4DE));
  }

  public static JButton warning(String text) {
    return button(text, AMBER_LIGHT, AMBER, new Color(0xF2D7AA));
  }

  public static JButton danger(String text) {
    return button(text, RED_LIGHT, RED, new Color(0xF3C9C5));
  }

  private static JButton button(String text, Color background, Color foreground, Color border) {
    JButton button = new JButton(text);
    button.setBackground(background);
    button.setForeground(foreground);
    button.setFocusPainted(false);
    button.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(border), BorderFactory.createEmptyBorder(7, 15, 7, 15)));
    button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    button.setOpaque(true);
    return button;
  }

  public static JTextField textField(int columns) {
    JTextField field = new JTextField(columns);
    field.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(BORDER), BorderFactory.createEmptyBorder(7, 10, 7, 10)));
    return field;
  }

  public static void styleTable(JTable table) {
    table.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
    table.setRowHeight(34);
    table.setShowHorizontalLines(true);
    table.setShowVerticalLines(false);
    table.setGridColor(new Color(0xEDF3F1));
    table.setSelectionBackground(MINT);
    table.setSelectionForeground(INK);
    table.setFillsViewportHeight(true);
    JTableHeader header = table.getTableHeader();
    header.setReorderingAllowed(false);
    header.setPreferredSize(new java.awt.Dimension(header.getPreferredSize().width, 36));
    header.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER));
  }

  public static String money(java.math.BigDecimal value) {
    return "￥" + value.setScale(2, java.math.RoundingMode.HALF_UP);
  }

  public static Insets padding(int top, int left, int bottom, int right) {
    return new Insets(top, left, bottom, right);
  }
}
