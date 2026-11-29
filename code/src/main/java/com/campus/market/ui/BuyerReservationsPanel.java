package com.campus.market.ui;

import com.campus.market.Marketplace;
import com.campus.market.domain.Product;
import com.campus.market.domain.Reservation;
import com.campus.market.domain.ReservationStatus;
import com.campus.market.domain.User;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.Arrays;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

/** 买家预约中心。 */
public final class BuyerReservationsPanel extends JPanel implements Refreshable {

  private final Marketplace market;
  private final User user;
  private final AppShell shell;
  private final DefaultTableModel model =
      new DefaultTableModel(new Object[] {"预约号", "商品", "状态", "期望时间", "备注", "创建时间", "取消原因"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
          return false;
        }
      };
  private final JTable table = new JTable(model);
  private List<Reservation> reservations = List.of();

  public BuyerReservationsPanel(Marketplace market, User user, AppShell shell) {
    this.market = market;
    this.user = user;
    this.shell = shell;
    setLayout(new BorderLayout(0, 12));
    setBackground(Theme.BG);
    setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));
    add(header(), BorderLayout.NORTH);
    add(tablePanel(), BorderLayout.CENTER);
    refreshData();
  }

  private JPanel header() {
    JPanel panel = Theme.card();
    panel.setLayout(new BorderLayout());
    JPanel texts = new JPanel();
    texts.setOpaque(false);
    texts.setLayout(new javax.swing.BoxLayout(texts, javax.swing.BoxLayout.Y_AXIS));
    JLabel title = Theme.title("我的预约", 20);
    title.setAlignmentX(LEFT_ALIGNMENT);
    texts.add(title);
    JLabel hint = Theme.muted("待确认预约由卖家在 24 小时内处理；已确认后可在线下验货并确认完成。");
    hint.setAlignmentX(LEFT_ALIGNMENT);
    texts.add(hint);
    panel.add(texts, BorderLayout.WEST);

    JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
    actions.setOpaque(false);
    JButton refresh = Theme.secondary("刷新");
    refresh.addActionListener(event -> refreshData());
    actions.add(refresh);
    JButton detail = Theme.secondary("查看商品");
    detail.addActionListener(event -> viewProduct());
    actions.add(detail);
    JButton cancel = Theme.danger("取消预约");
    cancel.addActionListener(event -> cancelSelected());
    actions.add(cancel);
    panel.add(actions, BorderLayout.EAST);
    return panel;
  }

  private JPanel tablePanel() {
    JPanel panel = Theme.card();
    panel.setLayout(new BorderLayout());
    Theme.styleTable(table);
    UiUtils.setColumnWidths(table, 70, 300, 90, 145, 190, 145, 230);
    table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    UiUtils.colorColumn(
        table,
        2,
        value ->
            Arrays.stream(ReservationStatus.values())
                .filter(status -> status.label().equals(value))
                .findFirst()
                .map(UiUtils::reservationColor)
                .orElse(Theme.MUTED));
    JScrollPane scrollPane = new JScrollPane(table);
    scrollPane.setBorder(BorderFactory.createEmptyBorder());
    panel.add(scrollPane, BorderLayout.CENTER);
    JLabel footer = Theme.muted("提示：已完成的预约不能取消；已取消或已失效的预约保留记录用于追溯。");
    footer.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
    panel.add(footer, BorderLayout.SOUTH);
    return panel;
  }

  @Override
  public void refreshData() {
    try {
      reservations = market.reservations().listForBuyer(user.getUserId());
      model.setRowCount(0);
      for (Reservation reservation : reservations) {
        Product product = market.catalog().getProduct(reservation.getProductId());
        model.addRow(
            new Object[] {
              reservation.getReservationId(),
              product.getTitle(),
              reservation.getStatus().label(),
              UiUtils.dateTime(reservation.getExpectedTime()),
              UiUtils.truncated(reservation.getNote(), 24),
              UiUtils.dateTime(reservation.getCreatedAt()),
              reservation.getCancelReason() == null ? "-" : reservation.getCancelReason()
            });
      }
      if (!reservations.isEmpty()) {
        table.setRowSelectionInterval(0, 0);
      }
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }

  private Reservation selected() {
    int row = UiUtils.selectedModelRow(table);
    return row < 0 || row >= reservations.size() ? null : reservations.get(row);
  }

  private void cancelSelected() {
    Reservation reservation = selected();
    if (reservation == null) {
      UiUtils.info(this, "请先选择一条预约");
      return;
    }
    if (!reservation.getStatus().isActive()) {
      UiUtils.info(this, "只有待确认或已确认的预约可以取消");
      return;
    }
    String reason = UiUtils.prompt(this, "请输入取消原因（可选）");
    if (reason == null) {
      return;
    }
    if (!UiUtils.confirm(this, "确定取消预约 #" + reservation.getReservationId() + " 吗？")) {
      return;
    }
    try {
      market.reservations().cancelByBuyer(user.getUserId(), reservation.getReservationId(), reason);
      UiUtils.info(this, "预约已取消，商品已恢复为可预约状态");
      refreshData();
      if (shell != null) {
        shell.refreshUnread();
      }
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }

  private void viewProduct() {
    Reservation reservation = selected();
    if (reservation == null) {
      UiUtils.info(this, "请先选择一条预约");
      return;
    }
    try {
      Product product = market.catalog().getProduct(reservation.getProductId());
      new ProductDetailDialog(UiUtils.windowOf(this), market, user, product).setVisible(true);
      refreshData();
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }
}
