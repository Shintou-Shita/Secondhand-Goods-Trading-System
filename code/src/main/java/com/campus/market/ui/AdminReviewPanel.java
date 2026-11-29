package com.campus.market.ui;

import com.campus.market.Marketplace;
import com.campus.market.domain.Product;
import com.campus.market.domain.ReviewStatus;
import com.campus.market.domain.ReviewTask;
import com.campus.market.domain.User;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.event.ListSelectionEvent;
import javax.swing.table.DefaultTableModel;

/** 管理员商品审核。 */
public final class AdminReviewPanel extends JPanel implements Refreshable {

  private final Marketplace market;
  private final User admin;
  private final AppShell shell;
  private final DefaultTableModel model =
      new DefaultTableModel(new Object[] {"任务号", "商品", "卖家", "价格", "提交时间", "状态"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
          return false;
        }
      };
  private final JTable table = new JTable(model);
  private final JTextArea detailArea = UiUtils.readOnlyArea("请选择待审核商品查看详情。", 7);
  private List<ReviewTask> tasks = List.of();

  public AdminReviewPanel(Marketplace market, User admin, AppShell shell) {
    this.market = market;
    this.admin = admin;
    this.shell = shell;
    setLayout(new BorderLayout(0, 12));
    setBackground(Theme.BG);
    setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));
    add(header(), BorderLayout.NORTH);
    add(content(), BorderLayout.CENTER);
    refreshData();
  }

  private JPanel header() {
    JPanel panel = Theme.card();
    panel.setLayout(new BorderLayout());
    JPanel texts = new JPanel();
    texts.setOpaque(false);
    texts.setLayout(new javax.swing.BoxLayout(texts, javax.swing.BoxLayout.Y_AXIS));
    JLabel title = Theme.title("商品审核", 20);
    title.setAlignmentX(LEFT_ALIGNMENT);
    texts.add(title);
    JLabel hint = Theme.muted("审核通过后商品立即发布；驳回必须填写理由，卖家会收到通知。");
    hint.setAlignmentX(LEFT_ALIGNMENT);
    texts.add(hint);
    panel.add(texts, BorderLayout.WEST);

    JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
    actions.setOpaque(false);
    JButton refresh = Theme.secondary("刷新");
    refresh.addActionListener(event -> refreshData());
    actions.add(refresh);
    JButton view = Theme.secondary("查看商品");
    view.addActionListener(event -> viewSelected());
    actions.add(view);
    JButton reject = Theme.danger("驳回");
    reject.addActionListener(event -> rejectSelected());
    actions.add(reject);
    JButton approve = Theme.primary("审核通过");
    approve.addActionListener(event -> approveSelected());
    actions.add(approve);
    panel.add(actions, BorderLayout.EAST);
    return panel;
  }

  private JPanel content() {
    JPanel panel = Theme.card();
    panel.setLayout(new BorderLayout(0, 10));
    Theme.styleTable(table);
    UiUtils.setColumnWidths(table, 70, 380, 100, 100, 145, 90);
    table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    table.getSelectionModel().addListSelectionListener(this::selectionChanged);
    JScrollPane tableScroll = new JScrollPane(table);
    tableScroll.setBorder(BorderFactory.createEmptyBorder());
    JPanel detail = new JPanel(new BorderLayout());
    detail.setOpaque(false);
    JLabel label = Theme.title("商品详情", 14);
    label.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));
    detail.add(label, BorderLayout.NORTH);
    detail.add(new JScrollPane(detailArea), BorderLayout.CENTER);
    JSplitPane splitPane = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tableScroll, detail);
    splitPane.setResizeWeight(0.68);
    splitPane.setBorder(BorderFactory.createEmptyBorder());
    splitPane.setDividerSize(8);
    panel.add(splitPane, BorderLayout.CENTER);
    JLabel footer = Theme.muted("提示：两位管理员同时审核时，版本号冲突的请求会被拒绝。");
    footer.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
    panel.add(footer, BorderLayout.SOUTH);
    return panel;
  }

  @Override
  public void refreshData() {
    try {
      tasks = market.reviews().pendingTasks(admin.getUserId());
      model.setRowCount(0);
      for (ReviewTask task : tasks) {
        Product product = market.catalog().getProduct(task.getProductId());
        model.addRow(
            new Object[] {
              task.getTaskId(),
              product.getTitle(),
              market.usernameOf(product.getSellerId()),
              Theme.money(product.getPrice()),
              UiUtils.dateTime(task.getCreatedAt()),
              task.getStatus().label()
            });
      }
      if (!tasks.isEmpty()) {
        table.setRowSelectionInterval(0, 0);
      } else {
        detailArea.setText("当前没有待审核商品。");
      }
      if (shell != null) {
        shell.refreshUnread();
      }
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }

  private void selectionChanged(ListSelectionEvent event) {
    if (event.getValueIsAdjusting()) {
      return;
    }
    ReviewTask task = selectedTask();
    if (task == null) {
      return;
    }
    try {
      Product product = market.catalog().getProduct(task.getProductId());
      detailArea.setText(
          "标题："
              + product.getTitle()
              + "\n分类："
              + market.catalog().categoryName(product.getCategoryId())
              + "    成色："
              + product.getCondition().label()
              + "    校区："
              + product.getCampus()
              + "    价格："
              + Theme.money(product.getPrice())
              + "\n卖家："
              + market.usernameOf(product.getSellerId())
              + "    版本：v"
              + product.getVersion()
              + "\n\n描述：\n"
              + product.getDescription()
              + "\n\n图片：\n"
              + product.getImages().stream()
                  .map(image -> (image.getSortOrder() + 1) + ". " + image.getUrl())
                  .reduce((left, right) -> left + "\n" + right)
                  .orElse(""));
      detailArea.setCaretPosition(0);
    } catch (RuntimeException ex) {
      detailArea.setText(ex.getMessage());
    }
  }

  private ReviewTask selectedTask() {
    int row = UiUtils.selectedModelRow(table);
    return row < 0 || row >= tasks.size() ? null : tasks.get(row);
  }

  private void approveSelected() {
    ReviewTask task = selectedTask();
    if (task == null) {
      UiUtils.info(this, "请先选择待审核商品");
      return;
    }
    try {
      Product product = market.catalog().getProduct(task.getProductId());
      if (!UiUtils.confirm(this, "确定审核通过《" + product.getTitle() + "》吗？")) {
        return;
      }
      market
          .reviews()
          .review(
              admin.getUserId(),
              task.getTaskId(),
              ReviewStatus.APPROVED,
              null,
              product.getVersion());
      UiUtils.info(this, "审核通过，商品已发布");
      refreshData();
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }

  private void rejectSelected() {
    ReviewTask task = selectedTask();
    if (task == null) {
      UiUtils.info(this, "请先选择待审核商品");
      return;
    }
    String reason = UiUtils.prompt(this, "请输入驳回理由（2-200 字）");
    if (reason == null || reason.isBlank()) {
      return;
    }
    try {
      Product product = market.catalog().getProduct(task.getProductId());
      market
          .reviews()
          .review(
              admin.getUserId(),
              task.getTaskId(),
              ReviewStatus.REJECTED,
              reason,
              product.getVersion());
      UiUtils.info(this, "已驳回，卖家会收到通知");
      refreshData();
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }

  private void viewSelected() {
    ReviewTask task = selectedTask();
    if (task == null) {
      UiUtils.info(this, "请先选择待审核商品");
      return;
    }
    try {
      Product product = market.catalog().getProduct(task.getProductId());
      new ProductDetailDialog(UiUtils.windowOf(this), market, admin, product).setVisible(true);
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }
}
