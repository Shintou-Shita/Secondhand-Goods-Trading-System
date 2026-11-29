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

/** 卖家预约管理。 */
public final class SellerReservationsPanel extends JPanel implements Refreshable {

  private final Marketplace market;
  private final User user;
  private final AppShell shell;
  private final DefaultTableModel model =
      new DefaultTableModel(
          new Object[] {"预约号", "商品", "买家", "状态", "期望时间", "备注", "创建时间", "取消原因"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
          return false;
        }
      };
  private final JTable table = new JTable(model);
  private List<Reservation> reservations = List.of();

  public SellerReservationsPanel(Marketplace market, User user, AppShell shell) {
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
    JLabel title = Theme.title("预约管理", 20);
    title.setAlignmentX(LEFT_ALIGNMENT);
    texts.add(title);
    JLabel hint = Theme.muted("待确认预约请在 24 小时内确认或拒绝；已确认预约取消时必须填写理由。");
    hint.setAlignmentX(LEFT_ALIGNMENT);
    texts.add(hint);
    panel.add(texts, BorderLayout.WEST);

    JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 7, 4));
    actions.setOpaque(false);
    JButton refresh = Theme.secondary("刷新");
    refresh.addActionListener(event -> refreshData());
    actions.add(refresh);
    JButton confirm = Theme.primary("确认预约");
    confirm.addActionListener(event -> confirmSelected());
    actions.add(confirm);
    JButton reject = Theme.warning("拒绝预约");
    reject.addActionListener(event -> rejectSelected());
    actions.add(reject);
    JButton cancel = Theme.danger("取消已确认");
    cancel.addActionListener(event -> cancelSelected());
    actions.add(cancel);
    panel.add(actions, BorderLayout.EAST);
    return panel;
  }

  private JPanel tablePanel() {
    JPanel panel = Theme.card();
    panel.setLayout(new BorderLayout());
    Theme.styleTable(table);
    UiUtils.setColumnWidths(table, 65, 270, 85, 85, 145, 190, 145, 220);
    table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    UiUtils.colorColumn(
        table,
        3,
        value ->
            Arrays.stream(ReservationStatus.values())
                .filter(status -> status.label().equals(value))
                .findFirst()
                .map(UiUtils::reservationColor)
                .orElse(Theme.MUTED));
    JScrollPane scrollPane = new JScrollPane(table);
    scrollPane.setBorder(BorderFactory.createEmptyBorder());
    panel.add(scrollPane, BorderLayout.CENTER);
    JLabel footer = Theme.muted("卖家拒绝待确认预约统一记为已取消，原因记录为“卖家拒绝”。");
    footer.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
    panel.add(footer, BorderLayout.SOUTH);
    return panel;
  }

  @Override
  public void refreshData() {
    try {
      reservations = market.reservations().listForSeller(user.getUserId());
      model.setRowCount(0);
      for (Reservation reservation : reservations) {
        Product product = market.catalog().getProduct(reservation.getProductId());
        model.addRow(
            new Object[] {
              reservation.getReservationId(),
              product.getTitle(),
              market.usernameOf(reservation.getBuyerId()),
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
      if (shell != null) {
        shell.refreshUnread();
      }
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }

  private Reservation selected() {
    int row = UiUtils.selectedModelRow(table);
    return row < 0 || row >= reservations.size() ? null : reservations.get(row);
  }

  private void confirmSelected() {
    Reservation reservation = selected();
    if (reservation == null) {
      UiUtils.info(this, "请先选择一条预约");
      return;
    }
    if (!UiUtils.confirm(this, "确认预约 #" + reservation.getReservationId() + " 吗？")) {
      return;
    }
    try {
      market.reservations().confirm(user.getUserId(), reservation.getReservationId());
      UiUtils.info(this, "预约已确认，买家会收到通知");
      refreshData();
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }

  private void rejectSelected() {
    Reservation reservation = selected();
    if (reservation == null) {
      UiUtils.info(this, "请先选择一条预约");
      return;
    }
    String reason = UiUtils.prompt(this, "请输入拒绝说明（可选）");
    if (reason == null) {
      return;
    }
    try {
      market
          .reservations()
          .rejectBySeller(user.getUserId(), reservation.getReservationId(), reason);
      UiUtils.info(this, "预约已拒绝，商品恢复为可预约状态");
      refreshData();
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }

  private void cancelSelected() {
    Reservation reservation = selected();
    if (reservation == null) {
      UiUtils.info(this, "请先选择一条预约");
      return;
    }
    String reason = UiUtils.prompt(this, "取消已确认预约必须填写理由");
    if (reason == null) {
      return;
    }
    try {
      market
          .reservations()
          .cancelBySeller(user.getUserId(), reservation.getReservationId(), reason);
      UiUtils.info(this, "预约已取消");
      refreshData();
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }
}
