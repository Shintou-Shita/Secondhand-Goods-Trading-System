package com.campus.market.ui;

import com.campus.market.Marketplace;
import com.campus.market.domain.Notification;
import com.campus.market.domain.User;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

/** 站内通知面板。通知不可删除，只能查看和标记已读。 */
public final class NotificationPanel extends JPanel implements Refreshable {

  private final Marketplace market;
  private final User user;
  private final AppShell shell;
  private final DefaultTableModel model =
      new DefaultTableModel(new Object[] {"时间", "类型", "标题", "内容", "状态"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
          return false;
        }
      };
  private final JTable table = new JTable(model);
  private final JLabel summary = Theme.muted("");
  private List<Notification> notifications = List.of();

  public NotificationPanel(Marketplace market, User user, AppShell shell) {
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
    JLabel title = Theme.title("站内通知", 20);
    title.setAlignmentX(LEFT_ALIGNMENT);
    texts.add(title);
    summary.setAlignmentX(LEFT_ALIGNMENT);
    texts.add(summary);
    panel.add(texts, BorderLayout.WEST);

    JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
    actions.setOpaque(false);
    JButton refresh = Theme.secondary("刷新");
    refresh.addActionListener(event -> refreshData());
    actions.add(refresh);
    JButton mark = Theme.secondary("标记已读");
    mark.addActionListener(event -> markSelected());
    actions.add(mark);
    JButton markAll = Theme.primary("全部已读");
    markAll.addActionListener(event -> markAll());
    actions.add(markAll);
    panel.add(actions, BorderLayout.EAST);
    return panel;
  }

  private JPanel tablePanel() {
    JPanel panel = Theme.card();
    panel.setLayout(new BorderLayout());
    Theme.styleTable(table);
    UiUtils.setColumnWidths(table, 145, 80, 180, 470, 70);
    table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    UiUtils.colorColumn(table, 4, value -> "未读".equals(value) ? Theme.RED : Theme.MUTED);
    JScrollPane scrollPane = new JScrollPane(table);
    scrollPane.setBorder(BorderFactory.createEmptyBorder());
    panel.add(scrollPane, BorderLayout.CENTER);
    JLabel footer = Theme.muted("通知保留在系统中不可删除；同一业务事件只会生成一条通知。");
    footer.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
    panel.add(footer, BorderLayout.SOUTH);
    return panel;
  }

  @Override
  public void refreshData() {
    try {
      notifications = market.notifications().listFor(user.getUserId());
      model.setRowCount(0);
      for (Notification notification : notifications) {
        model.addRow(
            new Object[] {
              UiUtils.dateTime(notification.getCreatedAt()),
              notification.getType().label(),
              notification.getTitle(),
              UiUtils.truncated(notification.getContent(), 60),
              notification.isRead() ? "已读" : "未读"
            });
      }
      int unread = market.notifications().unreadCount(user.getUserId());
      summary.setText("共 " + notifications.size() + " 条，未读 " + unread + " 条");
      if (!notifications.isEmpty()) {
        table.setRowSelectionInterval(0, 0);
      }
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }

  private void markSelected() {
    int row = UiUtils.selectedModelRow(table);
    if (row < 0 || row >= notifications.size()) {
      UiUtils.info(this, "请先选择一条通知");
      return;
    }
    try {
      market.notifications().markRead(notifications.get(row).getNotificationId(), user.getUserId());
      refreshData();
      if (shell != null) {
        shell.refreshUnread();
      }
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }

  private void markAll() {
    try {
      int changed = market.notifications().markAllRead(user.getUserId());
      refreshData();
      if (shell != null) {
        shell.refreshUnread();
      }
      UiUtils.info(this, "已将 " + changed + " 条通知标记为已读");
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }
}
