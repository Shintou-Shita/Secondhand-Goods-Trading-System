package com.campus.market.ui;

import com.campus.market.Marketplace;
import com.campus.market.domain.Product;
import com.campus.market.domain.ProductStatus;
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

/** 卖家商品工作台。 */
public final class SellerDashboardPanel extends JPanel implements Refreshable {

  private final Marketplace market;
  private final User user;
  private final AppShell shell;
  private final DefaultTableModel model =
      new DefaultTableModel(new Object[] {"编号", "标题", "分类", "价格", "状态", "版本", "更新时间", "违规标记"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
          return false;
        }
      };
  private final JTable table = new JTable(model);
  private List<Product> products = List.of();

  public SellerDashboardPanel(Marketplace market, User user, AppShell shell) {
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
    JLabel title = Theme.title("我的商品", 20);
    title.setAlignmentX(LEFT_ALIGNMENT);
    texts.add(title);
    JLabel hint = Theme.muted("草稿和审核未通过商品可修改后提交；已发布商品可直接修改描述和图片。");
    hint.setAlignmentX(LEFT_ALIGNMENT);
    texts.add(hint);
    panel.add(texts, BorderLayout.WEST);

    JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 7, 4));
    actions.setOpaque(false);
    JButton create = Theme.primary("新建商品");
    create.addActionListener(event -> openEditor(null));
    actions.add(create);
    JButton edit = Theme.secondary("编辑");
    edit.addActionListener(event -> editSelected());
    actions.add(edit);
    JButton submit = Theme.secondary("提交审核");
    submit.addActionListener(event -> submitSelected());
    actions.add(submit);
    JButton off = Theme.warning("下架");
    off.addActionListener(event -> offShelfSelected());
    actions.add(off);
    JButton view = Theme.secondary("查看");
    view.addActionListener(event -> viewSelected());
    actions.add(view);
    JButton refresh = Theme.secondary("刷新");
    refresh.addActionListener(event -> refreshData());
    actions.add(refresh);
    panel.add(actions, BorderLayout.EAST);
    return panel;
  }

  private JPanel tablePanel() {
    JPanel panel = Theme.card();
    panel.setLayout(new BorderLayout());
    Theme.styleTable(table);
    UiUtils.setColumnWidths(table, 60, 320, 100, 100, 100, 60, 145, 80);
    table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    UiUtils.colorColumn(
        table,
        4,
        value ->
            Arrays.stream(ProductStatus.values())
                .filter(status -> status.label().equals(value))
                .findFirst()
                .map(UiUtils::productColor)
                .orElse(Theme.MUTED));
    JScrollPane scrollPane = new JScrollPane(table);
    scrollPane.setBorder(BorderFactory.createEmptyBorder());
    panel.add(scrollPane, BorderLayout.CENTER);
    JLabel footer = Theme.muted("已预约商品不能直接下架；审核期间不能编辑；违规下架为卖家终态。");
    footer.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
    panel.add(footer, BorderLayout.SOUTH);
    return panel;
  }

  @Override
  public void refreshData() {
    try {
      products = market.catalog().listSellerProducts(user.getUserId());
      model.setRowCount(0);
      for (Product product : products) {
        model.addRow(
            new Object[] {
              product.getProductId(),
              product.getTitle(),
              market.catalog().categoryName(product.getCategoryId()),
              Theme.money(product.getPrice()),
              product.getStatus().label(),
              product.getVersion(),
              UiUtils.dateTime(product.getUpdatedAt()),
              product.isViolationFlag() ? "是" : "否"
            });
      }
      if (!products.isEmpty()) {
        table.setRowSelectionInterval(0, 0);
      }
      if (shell != null) {
        shell.refreshUnread();
      }
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }

  private Product selected() {
    int row = UiUtils.selectedModelRow(table);
    return row < 0 || row >= products.size() ? null : products.get(row);
  }

  private void openEditor(Product product) {
    ProductEditorDialog dialog =
        new ProductEditorDialog(UiUtils.windowOf(this), market, user, product, this::refreshData);
    dialog.setVisible(true);
  }

  private void editSelected() {
    Product product = selected();
    if (product == null) {
      UiUtils.info(this, "请先选择一件商品");
      return;
    }
    if (product.getStatus() == ProductStatus.PENDING_REVIEW
        || product.getStatus() == ProductStatus.RESERVED
        || product.getStatus() == ProductStatus.SOLD
        || product.getStatus() == ProductStatus.VIOLATED_OFF) {
      UiUtils.info(this, "当前状态不能编辑商品，请等待审核或先处理预约");
      return;
    }
    openEditor(product);
  }

  private void submitSelected() {
    Product product = selected();
    if (product == null) {
      UiUtils.info(this, "请先选择一件商品");
      return;
    }
    if (!UiUtils.confirm(this, "确定将《" + product.getTitle() + "》提交审核吗？")) {
      return;
    }
    try {
      market.catalog().submitForReview(user.getUserId(), product.getProductId());
      UiUtils.info(this, "已提交审核，请等待管理员处理");
      refreshData();
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }

  private void offShelfSelected() {
    Product product = selected();
    if (product == null) {
      UiUtils.info(this, "请先选择一件商品");
      return;
    }
    if (!UiUtils.confirm(this, "确定下架《" + product.getTitle() + "》吗？")) {
      return;
    }
    try {
      market.catalog().offShelf(user.getUserId(), product.getProductId());
      UiUtils.info(this, "商品已下架；修改后可重新提交审核");
      refreshData();
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }

  private void viewSelected() {
    Product product = selected();
    if (product == null) {
      UiUtils.info(this, "请先选择一件商品");
      return;
    }
    try {
      new ProductDetailDialog(UiUtils.windowOf(this), market, user, product).setVisible(true);
      refreshData();
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }
}
