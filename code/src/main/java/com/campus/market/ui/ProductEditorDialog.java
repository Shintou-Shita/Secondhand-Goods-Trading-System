package com.campus.market.ui;

import com.campus.market.Marketplace;
import com.campus.market.domain.Category;
import com.campus.market.domain.Product;
import com.campus.market.domain.ProductCondition;
import com.campus.market.domain.ProductStatus;
import com.campus.market.domain.User;
import com.campus.market.domain.value.ProductDraft;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;

/** 商品新建与编辑对话框。已发布商品只能修改描述和图片。 */
public final class ProductEditorDialog extends JDialog {

  private final Marketplace market;
  private final User user;
  private final Product product;
  private final Runnable onSaved;
  private final List<Category> categories;
  private final JComboBox<String> categoryBox = new JComboBox<>();
  private final JComboBox<String> conditionBox = new JComboBox<>();
  private final JComboBox<String> campusBox = new JComboBox<>();
  private final JTextField titleField = Theme.textField(30);
  private final JTextField priceField = Theme.textField(12);
  private final JTextArea descriptionArea = new JTextArea(8, 42);
  private final JTextArea imagesArea = new JTextArea(5, 42);

  public ProductEditorDialog(
      Window owner, Marketplace market, User user, Product product, Runnable onSaved) {
    super(owner, product == null ? "新建商品" : "编辑商品", ModalityType.APPLICATION_MODAL);
    this.market = market;
    this.user = user;
    this.product = product;
    this.onSaved = onSaved;
    this.categories = market.catalog().categories();
    setSize(820, 760);
    setLocationRelativeTo(owner);
    setLayout(new BorderLayout());
    add(header(), BorderLayout.NORTH);
    add(form(), BorderLayout.CENTER);
    add(actions(), BorderLayout.SOUTH);
    fillFields();
  }

  private JPanel header() {
    JPanel panel = Theme.card();
    panel.setLayout(new BorderLayout());
    JPanel texts = new JPanel();
    texts.setOpaque(false);
    texts.setLayout(new javax.swing.BoxLayout(texts, javax.swing.BoxLayout.Y_AXIS));
    JLabel title = Theme.title(product == null ? "发布新商品" : "编辑商品", 22);
    title.setAlignmentX(LEFT_ALIGNMENT);
    texts.add(title);
    JLabel hint =
        Theme.muted(
            product != null && product.getStatus() == ProductStatus.PUBLISHED
                ? "已发布商品可直接修改描述和图片；标题、价格、分类、成色和校区需先下架后修改。"
                : "商品提交审核前会校验标题、价格、描述和图片数量。");
    hint.setAlignmentX(LEFT_ALIGNMENT);
    texts.add(hint);
    panel.add(texts, BorderLayout.WEST);
    if (product != null) {
      JLabel status = new JLabel("当前状态：" + product.getStatus().label());
      status.setFont(Theme.font(Font.BOLD, 13));
      status.setForeground(UiUtils.productColor(product.getStatus()));
      panel.add(status, BorderLayout.EAST);
    }
    return panel;
  }

  private JScrollPane form() {
    JPanel card = Theme.card();
    card.setLayout(new GridBagLayout());
    GridBagConstraints constraints = new GridBagConstraints();
    constraints.gridx = 0;
    constraints.gridy = 0;
    constraints.anchor = GridBagConstraints.NORTHWEST;
    constraints.insets = new Insets(5, 4, 5, 10);

    constraints.gridwidth = 2;
    constraints.fill = GridBagConstraints.HORIZONTAL;
    constraints.weightx = 1;
    card.add(fieldLabel("商品标题（5-60 字）"), constraints);
    constraints.gridy++;
    titleField.setPreferredSize(new Dimension(600, 36));
    card.add(titleField, constraints);

    constraints.gridy++;
    constraints.gridwidth = 1;
    constraints.weightx = 0;
    constraints.fill = GridBagConstraints.NONE;
    card.add(fieldLabel("分类"), constraints);
    constraints.gridx = 1;
    constraints.weightx = 1;
    constraints.fill = GridBagConstraints.HORIZONTAL;
    categoryBox.setPreferredSize(new Dimension(300, 36));
    card.add(categoryBox, constraints);

    constraints.gridx = 0;
    constraints.gridy++;
    constraints.weightx = 0;
    constraints.fill = GridBagConstraints.NONE;
    card.add(fieldLabel("价格（元）"), constraints);
    constraints.gridx = 1;
    constraints.weightx = 1;
    constraints.fill = GridBagConstraints.HORIZONTAL;
    priceField.setPreferredSize(new Dimension(180, 36));
    card.add(priceField, constraints);

    constraints.gridx = 0;
    constraints.gridy++;
    constraints.weightx = 0;
    constraints.fill = GridBagConstraints.NONE;
    card.add(fieldLabel("成色"), constraints);
    constraints.gridx = 1;
    constraints.weightx = 1;
    constraints.fill = GridBagConstraints.HORIZONTAL;
    conditionBox.setPreferredSize(new Dimension(180, 36));
    card.add(conditionBox, constraints);

    constraints.gridx = 0;
    constraints.gridy++;
    constraints.weightx = 0;
    constraints.fill = GridBagConstraints.NONE;
    card.add(fieldLabel("校区"), constraints);
    constraints.gridx = 1;
    constraints.weightx = 1;
    constraints.fill = GridBagConstraints.HORIZONTAL;
    campusBox.setPreferredSize(new Dimension(180, 36));
    card.add(campusBox, constraints);

    constraints.gridx = 0;
    constraints.gridy++;
    constraints.gridwidth = 2;
    constraints.weightx = 1;
    constraints.fill = GridBagConstraints.HORIZONTAL;
    card.add(fieldLabel("商品描述（10-2000 字）"), constraints);
    constraints.gridy++;
    constraints.fill = GridBagConstraints.BOTH;
    constraints.weighty = 1;
    descriptionArea.setLineWrap(true);
    descriptionArea.setWrapStyleWord(true);
    descriptionArea.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(Theme.BORDER),
            BorderFactory.createEmptyBorder(8, 10, 8, 10)));
    card.add(new JScrollPane(descriptionArea), constraints);

    constraints.gridy++;
    constraints.weighty = 0;
    constraints.fill = GridBagConstraints.HORIZONTAL;
    card.add(fieldLabel("图片地址（每行一张，1-9 张）"), constraints);
    constraints.gridy++;
    constraints.fill = GridBagConstraints.BOTH;
    constraints.weighty = 0;
    imagesArea.setLineWrap(true);
    imagesArea.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(Theme.BORDER),
            BorderFactory.createEmptyBorder(8, 10, 8, 10)));
    card.add(new JScrollPane(imagesArea), constraints);

    JScrollPane scrollPane = new JScrollPane(card);
    scrollPane.setBorder(BorderFactory.createEmptyBorder());
    scrollPane.getVerticalScrollBar().setUnitIncrement(16);
    return scrollPane;
  }

  private JPanel actions() {
    JPanel panel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 12));
    panel.setBackground(Theme.BG);
    JButton cancel = Theme.secondary("取消");
    cancel.addActionListener(event -> dispose());
    panel.add(cancel);
    JButton save = Theme.primary(product == null ? "保存草稿" : "保存修改");
    save.addActionListener(event -> save());
    panel.add(save);
    return panel;
  }

  private void fillFields() {
    categories.forEach(category -> categoryBox.addItem(category.getName()));
    for (ProductCondition condition : ProductCondition.values()) {
      conditionBox.addItem(condition.label());
    }
    for (String campus : com.campus.market.service.CatalogService.CAMPUSES) {
      campusBox.addItem(campus);
    }
    if (product == null) {
      conditionBox.setSelectedIndex(1);
      return;
    }
    titleField.setText(product.getTitle());
    priceField.setText(product.getPrice().toPlainString());
    descriptionArea.setText(product.getDescription());
    imagesArea.setText(
        product.getImages().stream()
            .map(image -> image.getUrl())
            .reduce((left, right) -> left + "\n" + right)
            .orElse(""));
    for (int index = 0; index < categories.size(); index++) {
      if (categories.get(index).getCategoryId() == product.getCategoryId()) {
        categoryBox.setSelectedIndex(index);
        break;
      }
    }
    conditionBox.setSelectedIndex(
        Arrays.asList(ProductCondition.values()).indexOf(product.getCondition()));
    campusBox.setSelectedItem(product.getCampus());
    if (product.getStatus() == ProductStatus.PUBLISHED) {
      titleField.setEnabled(false);
      priceField.setEnabled(false);
      categoryBox.setEnabled(false);
      conditionBox.setEnabled(false);
      campusBox.setEnabled(false);
    }
  }

  private void save() {
    List<String> images =
        Arrays.stream(imagesArea.getText().split("\\R"))
            .map(String::trim)
            .filter(line -> !line.isEmpty())
            .toList();
    try {
      if (product == null) {
        ProductDraft draft = draft(images);
        market.catalog().createDraft(user.getUserId(), draft);
        UiUtils.info(this, "商品草稿已保存，可在列表中提交审核");
      } else if (product.getStatus() == ProductStatus.PUBLISHED) {
        market
            .catalog()
            .updatePublishedContent(
                user.getUserId(), product.getProductId(), descriptionArea.getText(), images);
        UiUtils.info(this, "商品描述和图片已更新，修改前版本已保存");
      } else {
        ProductDraft draft = draft(images);
        market.catalog().updateDraft(user.getUserId(), product.getProductId(), draft);
        UiUtils.info(this, "商品修改已保存");
      }
      if (onSaved != null) {
        onSaved.run();
      }
      dispose();
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }

  private ProductDraft draft(List<String> images) {
    BigDecimal price;
    try {
      price = new BigDecimal(priceField.getText().trim());
    } catch (NumberFormatException ex) {
      throw new com.campus.market.exception.ValidationException("价格必须是数字，例如 199.00");
    }
    int categoryIndex = categoryBox.getSelectedIndex();
    if (categoryIndex < 0 || categoryIndex >= categories.size()) {
      throw new com.campus.market.exception.ValidationException("请选择商品分类");
    }
    ProductCondition condition = ProductCondition.values()[conditionBox.getSelectedIndex()];
    return new ProductDraft(
        categories.get(categoryIndex).getCategoryId(),
        titleField.getText(),
        descriptionArea.getText(),
        price,
        condition,
        (String) campusBox.getSelectedItem(),
        images);
  }

  private JLabel fieldLabel(String text) {
    JLabel label = new JLabel(text);
    label.setFont(Theme.font(Font.BOLD, 13));
    label.setForeground(Theme.INK);
    return label;
  }
}
