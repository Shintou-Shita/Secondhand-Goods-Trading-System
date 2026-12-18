package com.campus.market.ui;

import com.campus.market.Marketplace;
import com.campus.market.domain.Category;
import com.campus.market.domain.Product;
import com.campus.market.domain.ProductCondition;
import com.campus.market.domain.SortOrder;
import com.campus.market.domain.User;
import com.campus.market.domain.value.PageResult;
import com.campus.market.domain.value.ProductQuery;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.math.BigDecimal;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

/** 买家商品大厅：组合筛选、分页和查看详情。 */
public final class BuyerMarketPanel extends JPanel implements Refreshable {

  private final Marketplace market;
  private final User user;
  private final AppShell shell;
  private final JTextField keywordField = Theme.textField(14);
  private final JTextField minPriceField = Theme.textField(6);
  private final JTextField maxPriceField = Theme.textField(6);
  private final JComboBox<String> categoryBox = new JComboBox<>();
  private final JComboBox<String> conditionBox = new JComboBox<>();
  private final JComboBox<String> campusBox = new JComboBox<>();
  private final JComboBox<String> sortBox = new JComboBox<>();
  private final DefaultTableModel model =
      new DefaultTableModel(new Object[] {"标题", "分类", "成色", "校区", "价格", "状态", "发布时间"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
          return false;
        }
      };
  private final JTable table = new JTable(model);
  private final JLabel pageLabel = Theme.muted("第 0 / 0 页");
  private final JButton previousButton = Theme.secondary("上一页");
  private final JButton nextButton = Theme.secondary("下一页");
  private List<Category> categories = List.of();
  private List<Product> products = List.of();
  private int currentPage = 1;
  private int totalPages;

  public BuyerMarketPanel(Marketplace market, User user, AppShell shell) {
    this.market = market;
    this.user = user;
    this.shell = shell;
    setLayout(new BorderLayout(0, 12));
    setBackground(Theme.BG);
    setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));
    add(filters(), BorderLayout.NORTH);
    add(tablePanel(), BorderLayout.CENTER);
    add(pager(), BorderLayout.SOUTH);
    loadCategories();
    refreshData();
  }

  private JPanel filters() {
    JPanel wrapper = Theme.card();
    wrapper.setLayout(new BoxLayout(wrapper, BoxLayout.Y_AXIS));
    JLabel title = Theme.title("发现校园好物", 20);
    title.setAlignmentX(LEFT_ALIGNMENT);
    wrapper.add(title);
    JLabel hint = Theme.muted("关键词、分类、价格、成色和校区可组合筛选；只展示已发布商品。");
    hint.setAlignmentX(LEFT_ALIGNMENT);
    wrapper.add(hint);
    wrapper.add(javax.swing.Box.createVerticalStrut(10));

    JPanel rowOne = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 3));
    rowOne.setOpaque(false);
    rowOne.setAlignmentX(LEFT_ALIGNMENT);
    rowOne.add(Theme.muted("关键词"));
    keywordField.setPreferredSize(new Dimension(190, 34));
    rowOne.add(keywordField);
    rowOne.add(Theme.muted("分类"));
    categoryBox.setPreferredSize(new Dimension(130, 34));
    rowOne.add(categoryBox);
    rowOne.add(Theme.muted("成色"));
    conditionBox.setPreferredSize(new Dimension(140, 34));
    rowOne.add(conditionBox);
    rowOne.add(Theme.muted("校区"));
    campusBox.setPreferredSize(new Dimension(110, 34));
    rowOne.add(campusBox);
    wrapper.add(rowOne);

    JPanel rowTwo = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 3));
    rowTwo.setOpaque(false);
    rowTwo.setAlignmentX(LEFT_ALIGNMENT);
    rowTwo.add(Theme.muted("价格"));
    minPriceField.setPreferredSize(new Dimension(80, 34));
    maxPriceField.setPreferredSize(new Dimension(80, 34));
    rowTwo.add(minPriceField);
    rowTwo.add(new JLabel("—"));
    rowTwo.add(maxPriceField);
    rowTwo.add(Theme.muted("排序"));
    sortBox.addItem("最新发布");
    sortBox.addItem("价格从低到高");
    sortBox.addItem("价格从高到低");
    sortBox.setPreferredSize(new Dimension(140, 34));
    rowTwo.add(sortBox);
    JButton search = Theme.primary("搜索");
    search.addActionListener(event -> loadPage(1));
    rowTwo.add(search);
    JButton reset = Theme.secondary("重置");
    reset.addActionListener(event -> resetFilters());
    rowTwo.add(reset);
    wrapper.add(rowTwo);
    return wrapper;
  }

  private JPanel tablePanel() {
    JPanel panel = Theme.card();
    panel.setLayout(new BorderLayout());
    JPanel toolbar = new JPanel(new BorderLayout());
    toolbar.setOpaque(false);
    toolbar.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));
    JLabel title = Theme.title("商品列表", 16);
    toolbar.add(title, BorderLayout.WEST);
    JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
    actions.setOpaque(false);
    JButton view = Theme.primary("查看详情");
    view.addActionListener(event -> openSelected());
    actions.add(view);
    JButton refresh = Theme.secondary("刷新");
    refresh.addActionListener(event -> refreshData());
    actions.add(refresh);
    toolbar.add(actions, BorderLayout.EAST);
    panel.add(toolbar, BorderLayout.NORTH);
    Theme.styleTable(table);
    UiUtils.setColumnWidths(table, 300, 110, 120, 90, 90, 80, 150);
    table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    table.addMouseListener(
        new MouseAdapter() {
          @Override
          public void mouseClicked(MouseEvent event) {
            if (event.getClickCount() == 2) {
              openSelected();
            }
          }
        });
    UiUtils.colorColumn(table, 5, value -> Theme.TEAL);
    JScrollPane scrollPane = new JScrollPane(table);
    scrollPane.setBorder(BorderFactory.createEmptyBorder());
    panel.add(scrollPane, BorderLayout.CENTER);
    return panel;
  }

  private JPanel pager() {
    JPanel pager = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
    pager.setOpaque(false);
    previousButton.addActionListener(event -> loadPage(currentPage - 1));
    nextButton.addActionListener(event -> loadPage(currentPage + 1));
    pager.add(pageLabel);
    pager.add(previousButton);
    pager.add(nextButton);
    return pager;
  }

  private void loadCategories() {
    categories = market.catalog().categories();
    categoryBox.removeAllItems();
    categoryBox.addItem("全部分类");
    for (Category category : categories) {
      categoryBox.addItem(category.getName());
    }
    conditionBox.removeAllItems();
    conditionBox.addItem("全部成色");
    for (ProductCondition condition : ProductCondition.values()) {
      conditionBox.addItem(condition.label());
    }
    campusBox.removeAllItems();
    campusBox.addItem("全部校区");
    for (String campus : com.campus.market.service.CatalogService.CAMPUSES) {
      campusBox.addItem(campus);
    }
  }

  private void resetFilters() {
    keywordField.setText("");
    minPriceField.setText("");
    maxPriceField.setText("");
    categoryBox.setSelectedIndex(0);
    conditionBox.setSelectedIndex(0);
    campusBox.setSelectedIndex(0);
    sortBox.setSelectedIndex(0);
    loadPage(1);
  }

  private void loadPage(int page) {
    try {
      ProductQuery query =
          new ProductQuery(
              keywordField.getText(),
              selectedCategoryId(),
              parsePrice(minPriceField.getText(), "最低价"),
              parsePrice(maxPriceField.getText(), "最高价"),
              selectedCondition(),
              selectedCampus(),
              selectedSort(),
              Math.max(page, 1),
              20);
      PageResult<Product> result = market.catalog().search(query, user.getUserId());
      if (result.items().isEmpty() && result.total() > 0 && page > result.totalPages()) {
        loadPage(result.totalPages());
        return;
      }
      currentPage = result.page();
      totalPages = result.totalPages();
      products = result.items();
      model.setRowCount(0);
      for (Product product : products) {
        model.addRow(
            new Object[] {
              product.getTitle(),
              market.catalog().categoryName(product.getCategoryId()),
              product.getCondition() == null ? "-" : product.getCondition().label(),
              product.getCampus(),
              Theme.money(product.getPrice()),
              product.getStatus().label(),
              UiUtils.dateTime(product.getPublishedAt())
            });
      }
      pageLabel.setText(
          result.total() == 0
              ? "暂无商品"
              : "第 " + currentPage + " / " + totalPages + " 页，共 " + result.total() + " 件");
      previousButton.setEnabled(result.hasPrevious());
      nextButton.setEnabled(result.hasNext());
      if (!products.isEmpty()) {
        table.setRowSelectionInterval(0, 0);
      }
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }

  private long selectedCategoryId() {
    int index = categoryBox.getSelectedIndex();
    if (index <= 0 || index > categories.size()) {
      return 0;
    }
    return categories.get(index - 1).getCategoryId();
  }

  private ProductCondition selectedCondition() {
    int index = conditionBox.getSelectedIndex();
    if (index <= 0) {
      return null;
    }
    return ProductCondition.values()[index - 1];
  }

  private String selectedCampus() {
    int index = campusBox.getSelectedIndex();
    return index <= 0 ? null : (String) campusBox.getSelectedItem();
  }

  private SortOrder selectedSort() {
    return switch (sortBox.getSelectedIndex()) {
      case 1 -> SortOrder.PRICE_ASC;
      case 2 -> SortOrder.PRICE_DESC;
      default -> SortOrder.PUBLISHED_DESC;
    };
  }

  private BigDecimal parsePrice(String text, String field) {
    if (text == null || text.isBlank()) {
      return null;
    }
    try {
      return new BigDecimal(text.trim());
    } catch (NumberFormatException ex) {
      throw new com.campus.market.exception.ValidationException(field + "必须是数字");
    }
  }

  private void openSelected() {
    int row = UiUtils.selectedModelRow(table);
    if (row < 0 || row >= products.size()) {
      UiUtils.info(this, "请先选择一件商品");
      return;
    }
    Product product = products.get(row);
    try {
      Product latest = market.catalog().getForViewer(product.getProductId(), user.getUserId());
      new ProductDetailDialog(UiUtils.windowOf(this), market, user, latest).setVisible(true);
      refreshData();
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }

  @Override
  public void refreshData() {
    loadPage(currentPage == 0 ? 1 : currentPage);
    if (shell != null) {
      shell.refreshUnread();
    }
  }
}
