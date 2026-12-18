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

/** 管理员商品总览，只读。 */
public final class AdminProductsPanel extends JPanel implements Refreshable {

  private final Marketplace market;
  private final User admin;
  private final DefaultTableModel model =
      new DefaultTableModel(
          new Object[] {"编号", "标题", "卖家", "分类", "价格", "状态", "违规", "版本", "更新时间"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
          return false;
        }
      };
  private final JTable table = new JTable(model);
  private List<Product> products = List.of();

  public AdminProductsPanel(Marketplace market, User admin, AppShell shell) {
    this.market = market;
    this.admin = admin;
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
    JLabel title = Theme.title("商品总览", 20);
    title.setAlignmentX(LEFT_ALIGNMENT);
    texts.add(title);
    JLabel hint = Theme.muted("管理员只能查看商品，不能代替卖家发布或修改商品。");
    hint.setAlignmentX(LEFT_ALIGNMENT);
    texts.add(hint);
    panel.add(texts, BorderLayout.WEST);
    JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
    actions.setOpaque(false);
    JButton view = Theme.secondary("查看详情");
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
    UiUtils.setColumnWidths(table, 60, 300, 100, 100, 100, 100, 70, 60, 145);
    table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    UiUtils.colorColumn(
        table,
        5,
        value ->
            Arrays.stream(ProductStatus.values())
                .filter(status -> status.label().equals(value))
                .findFirst()
                .map(UiUtils::productColor)
                .orElse(Theme.MUTED));
    JScrollPane scrollPane = new JScrollPane(table);
    scrollPane.setBorder(BorderFactory.createEmptyBorder());
    panel.add(scrollPane, BorderLayout.CENTER);
    return panel;
  }

  @Override
  public void refreshData() {
    try {
      products = market.catalog().listAllProducts(admin.getUserId());
      model.setRowCount(0);
      for (Product product : products) {
        model.addRow(
            new Object[] {
              product.getProductId(),
              product.getTitle(),
              market.usernameOf(product.getSellerId()),
              market.catalog().categoryName(product.getCategoryId()),
              Theme.money(product.getPrice()),
              product.getStatus().label(),
              product.isViolationFlag() ? "是" : "否",
              product.getVersion(),
              UiUtils.dateTime(product.getUpdatedAt())
            });
      }
      if (!products.isEmpty()) {
        table.setRowSelectionInterval(0, 0);
      }
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }

  private void viewSelected() {
    int row = UiUtils.selectedModelRow(table);
    if (row < 0 || row >= products.size()) {
      UiUtils.info(this, "请先选择一件商品");
      return;
    }
    try {
      new ProductDetailDialog(UiUtils.windowOf(this), market, admin, products.get(row))
          .setVisible(true);
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }
}
