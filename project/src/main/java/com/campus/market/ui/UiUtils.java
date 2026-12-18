package com.campus.market.ui;

import com.campus.market.domain.Notification;
import com.campus.market.domain.ProductStatus;
import com.campus.market.domain.ReportStatus;
import com.campus.market.domain.ReservationStatus;
import com.campus.market.domain.ReviewStatus;
import com.campus.market.exception.MarketException;
import java.awt.Color;
import java.awt.Component;
import java.awt.Window;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.function.Function;
import javax.swing.JOptionPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableColumn;

/** 界面通用工具。 */
public final class UiUtils {

  private static final DateTimeFormatter DATE_TIME =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
  private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

  private UiUtils() {}

  public static void error(Component parent, Throwable throwable) {
    String message =
        throwable instanceof MarketException
            ? throwable.getMessage()
            : "操作失败：" + throwable.getMessage();
    JOptionPane.showMessageDialog(parent, message, "提示", JOptionPane.ERROR_MESSAGE);
  }

  public static void info(Component parent, String message) {
    JOptionPane.showMessageDialog(parent, message, "提示", JOptionPane.INFORMATION_MESSAGE);
  }

  public static boolean confirm(Component parent, String message) {
    return JOptionPane.showConfirmDialog(
            parent, message, "请确认", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE)
        == JOptionPane.YES_OPTION;
  }

  public static String prompt(Component parent, String message) {
    return JOptionPane.showInputDialog(parent, message, "请输入", JOptionPane.PLAIN_MESSAGE);
  }

  public static String dateTime(LocalDateTime value) {
    return value == null ? "-" : DATE_TIME.format(value);
  }

  public static String date(LocalDateTime value) {
    return value == null ? "-" : DATE.format(value);
  }

  public static String truncated(String value, int max) {
    if (value == null) {
      return "";
    }
    String clean = value.replace('\n', ' ');
    return clean.length() <= max ? clean : clean.substring(0, max) + "…";
  }

  public static JTextArea readOnlyArea(String text, int rows) {
    JTextArea area = new JTextArea(text);
    area.setEditable(false);
    area.setLineWrap(true);
    area.setWrapStyleWord(true);
    area.setRows(rows);
    area.setBackground(new Color(0xF8FBFA));
    area.setBorder(
        javax.swing.BorderFactory.createCompoundBorder(
            javax.swing.BorderFactory.createLineBorder(Theme.BORDER),
            javax.swing.BorderFactory.createEmptyBorder(8, 10, 8, 10)));
    area.setCaretPosition(0);
    return area;
  }

  public static Color productColor(ProductStatus status) {
    return switch (status) {
      case PUBLISHED -> Theme.TEAL;
      case RESERVED -> Theme.AMBER;
      case SOLD -> Theme.BLUE;
      case DRAFT, PENDING_REVIEW -> Theme.MUTED;
      case REJECTED -> Theme.RED;
      case OFF_SHELF -> new Color(0x6B7280);
      case VIOLATED_OFF -> Theme.RED;
    };
  }

  public static Color reservationColor(ReservationStatus status) {
    return switch (status) {
      case PENDING -> Theme.AMBER;
      case CONFIRMED -> Theme.TEAL;
      case COMPLETED -> Theme.BLUE;
      case CANCELLED, EXPIRED -> Theme.MUTED;
    };
  }

  public static Color reportColor(ReportStatus status) {
    return switch (status) {
      case PENDING -> Theme.AMBER;
      case REJECTED -> Theme.MUTED;
      case CONFIRMED -> Theme.RED;
    };
  }

  public static Color reviewColor(ReviewStatus status) {
    return switch (status) {
      case PENDING -> Theme.AMBER;
      case APPROVED -> Theme.TEAL;
      case REJECTED -> Theme.RED;
    };
  }

  public static Color notificationColor(Notification notification) {
    return notification.isRead() ? Theme.MUTED : Theme.TEAL;
  }

  /** 为表格列安装按文本着色的渲染器。 */
  public static void colorColumn(
      JTable table, int columnIndex, Function<Object, Color> colorFunction) {
    table
        .getColumnModel()
        .getColumn(columnIndex)
        .setCellRenderer(
            new DefaultTableCellRenderer() {
              @Override
              public Component getTableCellRendererComponent(
                  JTable table,
                  Object value,
                  boolean selected,
                  boolean focused,
                  int row,
                  int column) {
                Component component =
                    super.getTableCellRendererComponent(
                        table, value, selected, focused, row, column);
                if (!selected) {
                  component.setForeground(colorFunction.apply(value));
                }
                setHorizontalAlignment(SwingConstants.LEFT);
                return component;
              }
            });
  }

  public static void setColumnWidths(JTable table, int... widths) {
    for (int index = 0;
        index < widths.length && index < table.getColumnModel().getColumnCount();
        index++) {
      TableColumn column = table.getColumnModel().getColumn(index);
      column.setPreferredWidth(widths[index]);
    }
  }

  public static Window windowOf(Component component) {
    if (component instanceof Window window) {
      return window;
    }
    return javax.swing.SwingUtilities.getWindowAncestor(component);
  }

  public static int selectedModelRow(JTable table) {
    int viewRow = table.getSelectedRow();
    return viewRow < 0 ? -1 : table.convertRowIndexToModel(viewRow);
  }
}
