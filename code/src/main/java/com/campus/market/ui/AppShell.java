package com.campus.market.ui;

import com.campus.market.Marketplace;
import com.campus.market.domain.Role;
import com.campus.market.domain.User;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Insets;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

/** 登录后的工作区，按角色提供不同的侧边导航。 */
public final class AppShell extends JPanel {

  private final Marketplace market;
  private final User user;
  private final MainFrame frame;
  private final CardLayout cards = new CardLayout();
  private final JPanel content = new JPanel(cards);
  private final Map<String, JButton> navButtons = new LinkedHashMap<>();
  private final Map<String, Refreshable> refreshables = new LinkedHashMap<>();
  private final JLabel unreadLabel = new JLabel();
  private final JPanel sidebar = new JPanel();

  public AppShell(Marketplace market, User user, MainFrame frame) {
    this.market = market;
    this.user = user;
    this.frame = frame;
    setLayout(new BorderLayout());
    setBackground(Theme.BG);
    add(header(), BorderLayout.NORTH);
    JPanel body = new JPanel(new BorderLayout());
    body.setBackground(Theme.BG);
    buildSidebar();
    body.add(sidebar, BorderLayout.WEST);
    content.setBackground(Theme.BG);
    body.add(content, BorderLayout.CENTER);
    add(body, BorderLayout.CENTER);
    buildRoleWorkspace();
    show(firstKey());
    refreshUnread();
  }

  private JPanel header() {
    JPanel header = new JPanel(new BorderLayout());
    header.setBackground(Color.WHITE);
    header.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.BORDER),
            BorderFactory.createEmptyBorder(12, 24, 12, 24)));

    JPanel left = new JPanel();
    left.setOpaque(false);
    left.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 10, 0));
    JLabel logo = new JLabel("拾光集市");
    logo.setFont(Theme.font(Font.BOLD, 22));
    logo.setForeground(Theme.TEAL_DARK);
    left.add(logo);
    JLabel tag = Theme.muted("校园二手 · " + user.getRole().label() + "工作台");
    left.add(tag);
    header.add(left, BorderLayout.WEST);

    JPanel right = new JPanel();
    right.setOpaque(false);
    right.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 12, 0));
    JButton notification = Theme.secondary("通知");
    notification.addActionListener(event -> show("notifications"));
    unreadLabel.setFont(Theme.font(Font.BOLD, 12));
    unreadLabel.setForeground(Theme.RED);
    JPanel notificationPanel = new JPanel();
    notificationPanel.setOpaque(false);
    notificationPanel.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 4, 8));
    notificationPanel.add(notification);
    notificationPanel.add(unreadLabel);
    right.add(notificationPanel);

    JLabel name = new JLabel(user.getUsername());
    name.setFont(Theme.font(Font.BOLD, 14));
    name.setForeground(Theme.INK);
    right.add(name);
    JButton logout = Theme.secondary("退出");
    logout.addActionListener(event -> frame.logout());
    right.add(logout);
    header.add(right, BorderLayout.EAST);
    return header;
  }

  private void buildSidebar() {
    sidebar.setBackground(new Color(0xEAF3F1));
    sidebar.setPreferredSize(new Dimension(196, 0));
    sidebar.setLayout(new javax.swing.BoxLayout(sidebar, javax.swing.BoxLayout.Y_AXIS));
    sidebar.setBorder(BorderFactory.createEmptyBorder(22, 14, 22, 14));
    JLabel label = Theme.muted("功能导航");
    label.setAlignmentX(LEFT_ALIGNMENT);
    label.setBorder(BorderFactory.createEmptyBorder(0, 8, 12, 0));
    sidebar.add(label);
  }

  private void buildRoleWorkspace() {
    if (user.getRole() == Role.BUYER) {
      addPage("market", "商品大厅", new BuyerMarketPanel(market, user, this));
      addPage("reservations", "我的预约", new BuyerReservationsPanel(market, user, this));
      addPage("notifications", "站内通知", new NotificationPanel(market, user, this));
    } else if (user.getRole() == Role.SELLER) {
      addPage("products", "我的商品", new SellerDashboardPanel(market, user, this));
      addPage("reservations", "预约管理", new SellerReservationsPanel(market, user, this));
      addPage("stats", "经营统计", new SellerStatsPanel(market, user, this));
      addPage("notifications", "站内通知", new NotificationPanel(market, user, this));
    } else {
      addPage("review", "商品审核", new AdminReviewPanel(market, user, this));
      addPage("reports", "举报处理", new AdminReportPanel(market, user, this));
      addPage("products", "商品总览", new AdminProductsPanel(market, user, this));
      addPage("logs", "操作日志", new AdminLogPanel(market, user, this));
      addPage("notifications", "站内通知", new NotificationPanel(market, user, this));
    }
  }

  private void addPage(String key, String title, JPanel panel) {
    content.add(panel, key);
    refreshables.put(key, panel instanceof Refreshable refreshable ? refreshable : () -> {});
    JButton button = navButton(title);
    button.addActionListener(event -> show(key));
    navButtons.put(key, button);
    sidebar.add(button);
    sidebar.add(javax.swing.Box.createVerticalStrut(6));
  }

  private JButton navButton(String title) {
    JButton button = new JButton(title);
    button.setHorizontalAlignment(SwingConstants.LEFT);
    button.setFont(Theme.font(Font.PLAIN, 15));
    button.setForeground(Theme.INK);
    button.setBackground(new Color(0xEAF3F1));
    button.setBorderPainted(false);
    button.setFocusPainted(false);
    button.setOpaque(true);
    button.setMargin(new Insets(10, 12, 10, 12));
    button.setMaximumSize(new Dimension(168, 42));
    button.setAlignmentX(LEFT_ALIGNMENT);
    button.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
    return button;
  }

  public void show(String key) {
    if (!refreshables.containsKey(key)) {
      return;
    }
    cards.show(content, key);
    for (Map.Entry<String, JButton> entry : navButtons.entrySet()) {
      boolean active = entry.getKey().equals(key);
      entry.getValue().setBackground(active ? Theme.TEAL : new Color(0xEAF3F1));
      entry.getValue().setForeground(active ? Color.WHITE : Theme.INK);
    }
    refreshables.get(key).refreshData();
    refreshUnread();
  }

  /** 更新顶栏未读数；通知面板自身在切换或标记已读时刷新。 */
  public void refreshUnread() {
    int unread = market.notifications().unreadCount(user.getUserId());
    unreadLabel.setText(unread > 0 ? String.valueOf(unread) : "");
  }

  public Marketplace market() {
    return market;
  }

  public User user() {
    return user;
  }

  public MainFrame frame() {
    return frame;
  }

  private String firstKey() {
    return navButtons.keySet().stream().findFirst().orElse("notifications");
  }
}
