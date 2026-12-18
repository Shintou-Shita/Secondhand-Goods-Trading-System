package com.campus.market.ui;

import com.campus.market.Marketplace;
import com.campus.market.domain.ProductStatus;
import com.campus.market.domain.User;
import com.campus.market.domain.value.SellerStatistics;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.SpinnerDateModel;
import javax.swing.table.DefaultTableModel;

/** 卖家经营统计。 */
public final class SellerStatsPanel extends JPanel implements Refreshable {

  private final Marketplace market;
  private final User user;
  private final JSpinner fromSpinner = new JSpinner();
  private final JSpinner toSpinner = new JSpinner();
  private final JLabel totalProducts = valueLabel();
  private final JLabel totalReservations = valueLabel();
  private final JLabel totalCompleted = valueLabel();
  private final JLabel totalCancelled = valueLabel();
  private final JLabel rangeLabel = Theme.muted("");
  private final DefaultTableModel model =
      new DefaultTableModel(new Object[] {"商品状态", "数量"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
          return false;
        }
      };
  private final JTable table = new JTable(model);

  public SellerStatsPanel(Marketplace market, User user, AppShell shell) {
    this.market = market;
    this.user = user;
    setLayout(new BorderLayout(0, 12));
    setBackground(Theme.BG);
    setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));
    add(header(), BorderLayout.NORTH);
    JPanel center = new JPanel(new BorderLayout(0, 12));
    center.setOpaque(false);
    center.add(summaryPanel(), BorderLayout.NORTH);
    center.add(tablePanel(), BorderLayout.CENTER);
    add(center, BorderLayout.CENTER);
    initDates();
    query();
  }

  private JPanel header() {
    JPanel panel = Theme.card();
    panel.setLayout(new BorderLayout());
    JPanel texts = new JPanel();
    texts.setOpaque(false);
    texts.setLayout(new javax.swing.BoxLayout(texts, javax.swing.BoxLayout.Y_AXIS));
    JLabel title = Theme.title("经营统计", 20);
    title.setAlignmentX(LEFT_ALIGNMENT);
    texts.add(title);
    rangeLabel.setAlignmentX(LEFT_ALIGNMENT);
    texts.add(rangeLabel);
    panel.add(texts, BorderLayout.WEST);

    JPanel filters = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
    filters.setOpaque(false);
    filters.add(Theme.muted("从"));
    filters.add(fromSpinner);
    filters.add(Theme.muted("到"));
    filters.add(toSpinner);
    JButton query = Theme.primary("统计");
    query.addActionListener(event -> query());
    filters.add(query);
    panel.add(filters, BorderLayout.EAST);
    return panel;
  }

  private JPanel summaryPanel() {
    JPanel panel = new JPanel(new GridLayout(1, 4, 12, 0));
    panel.setOpaque(false);
    panel.add(summaryCard("商品总数", totalProducts, Theme.TEAL));
    panel.add(summaryCard("预约数", totalReservations, Theme.AMBER));
    panel.add(summaryCard("完成数", totalCompleted, Theme.BLUE));
    panel.add(summaryCard("取消数", totalCancelled, Theme.RED));
    return panel;
  }

  private JPanel summaryCard(String title, JLabel value, Color accent) {
    JPanel card = Theme.card();
    card.setLayout(new BorderLayout());
    card.setBackground(Color.WHITE);
    card.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 4, 0, 0, accent),
            BorderFactory.createEmptyBorder(14, 16, 14, 16)));
    JLabel titleLabel = Theme.muted(title);
    card.add(titleLabel, BorderLayout.NORTH);
    card.add(value, BorderLayout.CENTER);
    return card;
  }

  private static JLabel valueLabel() {
    JLabel label = new JLabel("0");
    label.setFont(Theme.font(Font.BOLD, 30));
    label.setForeground(Theme.INK);
    return label;
  }

  private JPanel tablePanel() {
    JPanel panel = Theme.card();
    panel.setLayout(new BorderLayout());
    JLabel title = Theme.title("商品状态分布", 15);
    title.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));
    panel.add(title, BorderLayout.NORTH);
    Theme.styleTable(table);
    UiUtils.setColumnWidths(table, 320, 100);
    JScrollPane scrollPane = new JScrollPane(table);
    scrollPane.setBorder(BorderFactory.createEmptyBorder());
    panel.add(scrollPane, BorderLayout.CENTER);
    JLabel footer = Theme.muted("预约数按预约创建时间统计；完成数按买家确认完成时间统计；取消数不含超时失效。");
    footer.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
    panel.add(footer, BorderLayout.SOUTH);
    return panel;
  }

  private void initDates() {
    LocalDate today = LocalDate.now();
    setSpinner(fromSpinner, today.minusDays(30));
    setSpinner(toSpinner, today);
  }

  private void setSpinner(JSpinner spinner, LocalDate date) {
    Date value = Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant());
    spinner.setModel(new SpinnerDateModel(value, null, null, java.util.Calendar.DAY_OF_MONTH));
    spinner.setEditor(new JSpinner.DateEditor(spinner, "yyyy-MM-dd"));
    spinner.setPreferredSize(new Dimension(120, 32));
  }

  private void query() {
    try {
      LocalDateTime from = toDate((Date) fromSpinner.getValue()).atStartOfDay();
      LocalDateTime to = toDate((Date) toSpinner.getValue()).atTime(23, 59, 59, 999_000_000);
      SellerStatistics statistics = market.statistics().summary(user.getUserId(), from, to);
      totalProducts.setText(String.valueOf(statistics.totalProducts()));
      totalReservations.setText(String.valueOf(statistics.getReservationCount()));
      totalCompleted.setText(String.valueOf(statistics.getCompletedCount()));
      totalCancelled.setText(String.valueOf(statistics.getCancelledCount()));
      rangeLabel.setText(
          "统计区间："
              + UiUtils.date(statistics.getFrom())
              + " 至 "
              + UiUtils.date(statistics.getTo())
              + "，仅统计本人数据");
      model.setRowCount(0);
      for (ProductStatus status : ProductStatus.values()) {
        model.addRow(
            new Object[] {
              status.label(), statistics.getProductStatusCounts().getOrDefault(status, 0)
            });
      }
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }

  private LocalDate toDate(Date date) {
    return LocalDate.ofInstant(date.toInstant(), ZoneId.systemDefault());
  }

  @Override
  public void refreshData() {
    query();
  }
}
