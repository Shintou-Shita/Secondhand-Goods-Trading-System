package com.campus.market.ui;

import com.campus.market.Marketplace;
import com.campus.market.domain.Product;
import com.campus.market.domain.ProductStatus;
import com.campus.market.domain.Role;
import com.campus.market.domain.User;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.SpinnerDateModel;

/** 商品详情与预约对话框。 */
public final class ProductDetailDialog extends JDialog {

  private final Marketplace market;
  private final User user;
  private final Product product;
  private final JSpinner expectedSpinner = new JSpinner();
  private final JTextArea noteArea = new JTextArea(3, 28);

  public ProductDetailDialog(Window owner, Marketplace market, User user, Product product) {
    super(owner, "商品详情", ModalityType.APPLICATION_MODAL);
    this.market = market;
    this.user = user;
    this.product = product;
    setSize(780, 700);
    setLocationRelativeTo(owner);
    setLayout(new BorderLayout());
    add(header(), BorderLayout.NORTH);
    add(body(), BorderLayout.CENTER);
    add(actions(), BorderLayout.SOUTH);
  }

  private JPanel header() {
    GradientPanel panel = new GradientPanel(new Color(0x0B5D57), new Color(0x14A394));
    panel.setLayout(new BorderLayout());
    panel.setBorder(BorderFactory.createEmptyBorder(22, 28, 22, 28));
    JPanel left = new JPanel();
    left.setOpaque(false);
    left.setLayout(new javax.swing.BoxLayout(left, javax.swing.BoxLayout.Y_AXIS));
    JLabel title = new JLabel(product.getTitle());
    title.setFont(Theme.font(Font.BOLD, 23));
    title.setForeground(Color.WHITE);
    title.setAlignmentX(LEFT_ALIGNMENT);
    left.add(title);
    left.add(javax.swing.Box.createVerticalStrut(6));
    JLabel meta =
        new JLabel(
            market.catalog().categoryName(product.getCategoryId())
                + " · "
                + product.getCondition().label()
                + " · "
                + product.getCampus());
    meta.setFont(Theme.font(Font.PLAIN, 13));
    meta.setForeground(new Color(0xD8F5EF));
    meta.setAlignmentX(LEFT_ALIGNMENT);
    left.add(meta);
    panel.add(left, BorderLayout.WEST);

    JPanel right = new JPanel();
    right.setOpaque(false);
    right.setLayout(new javax.swing.BoxLayout(right, javax.swing.BoxLayout.Y_AXIS));
    JLabel price = new JLabel(Theme.money(product.getPrice()));
    price.setFont(Theme.font(Font.BOLD, 30));
    price.setForeground(Color.WHITE);
    price.setAlignmentX(RIGHT_ALIGNMENT);
    right.add(price);
    JLabel status = new JLabel(product.getStatus().label());
    status.setFont(Theme.font(Font.BOLD, 13));
    status.setForeground(new Color(0xFFE3B0));
    status.setAlignmentX(RIGHT_ALIGNMENT);
    right.add(status);
    panel.add(right, BorderLayout.EAST);
    return panel;
  }

  private JScrollPane body() {
    JPanel card = Theme.card();
    card.setLayout(new GridBagLayout());
    GridBagConstraints constraints = new GridBagConstraints();
    constraints.gridx = 0;
    constraints.gridy = 0;
    constraints.anchor = GridBagConstraints.NORTHWEST;
    constraints.fill = GridBagConstraints.HORIZONTAL;
    constraints.weightx = 1;

    constraints.insets = new Insets(0, 0, 8, 0);
    card.add(sectionTitle("商品信息"), constraints);

    constraints.gridy++;
    constraints.insets = new Insets(0, 0, 14, 0);
    String seller = market.usernameOf(product.getSellerId());
    JLabel info =
        new JLabel(
            "卖家："
                + seller
                + "    商品编号："
                + product.getProductId()
                + "    版本：v"
                + product.getVersion());
    info.setForeground(Theme.MUTED);
    card.add(info, constraints);

    constraints.gridy++;
    constraints.insets = new Insets(0, 0, 6, 0);
    card.add(sectionTitle("商品描述"), constraints);
    constraints.gridy++;
    constraints.weighty = 1;
    constraints.fill = GridBagConstraints.BOTH;
    constraints.insets = new Insets(0, 0, 14, 0);
    JTextArea description = UiUtils.readOnlyArea(product.getDescription(), 8);
    card.add(new JScrollPane(description), constraints);

    constraints.gridy++;
    constraints.weighty = 0;
    constraints.fill = GridBagConstraints.HORIZONTAL;
    constraints.insets = new Insets(0, 0, 6, 0);
    card.add(sectionTitle("商品图片（" + product.getImages().size() + " 张）"), constraints);
    constraints.gridy++;
    StringBuilder images = new StringBuilder();
    product
        .getImages()
        .forEach(
            image ->
                images
                    .append(image.getSortOrder() + 1)
                    .append(". ")
                    .append(image.getUrl())
                    .append('\n'));
    constraints.insets = new Insets(0, 0, 14, 0);
    card.add(UiUtils.readOnlyArea(images.toString(), 3), constraints);

    constraints.gridy++;
    constraints.insets = new Insets(0, 0, 8, 0);
    card.add(reservationSection(), constraints);
    JScrollPane scrollPane = new JScrollPane(card);
    scrollPane.setBorder(BorderFactory.createEmptyBorder());
    scrollPane.getViewport().setBackground(Theme.BG);
    scrollPane.getVerticalScrollBar().setUnitIncrement(16);
    return scrollPane;
  }

  private JPanel reservationSection() {
    JPanel panel = new JPanel(new GridBagLayout());
    panel.setOpaque(false);
    GridBagConstraints constraints = new GridBagConstraints();
    constraints.gridx = 0;
    constraints.gridy = 0;
    constraints.gridwidth = 3;
    constraints.anchor = GridBagConstraints.WEST;
    constraints.fill = GridBagConstraints.HORIZONTAL;
    constraints.insets = new Insets(4, 0, 6, 0);
    panel.add(sectionTitle("发起预约"), constraints);

    constraints.gridwidth = 3;
    constraints.gridy++;
    JLabel hint = Theme.muted("期望交易时间需在当前时间之后 30 天内；提交后卖家有 24 小时确认。");
    panel.add(hint, constraints);

    boolean canReserve =
        user.getRole() == Role.BUYER
            && product.getStatus() == ProductStatus.PUBLISHED
            && product.getSellerId() != user.getUserId();
    if (!canReserve) {
      constraints.gridy++;
      constraints.insets = new Insets(6, 0, 0, 0);
      String message;
      if (user.getRole() != Role.BUYER) {
        message = "当前账号为" + user.getRole().label() + "，不能在买家端发起预约。";
      } else if (product.getSellerId() == user.getUserId()) {
        message = "这是你发布的商品，不能预约自己的商品。";
      } else if (product.getStatus() == ProductStatus.RESERVED) {
        message = "该商品已被预约，暂不可发起新的预约。";
      } else {
        message = "该商品当前状态为“" + product.getStatus().label() + "”，暂不可预约。";
      }
      JLabel note = new JLabel(message);
      note.setForeground(Theme.AMBER);
      panel.add(note, constraints);
      return panel;
    }

    constraints.gridwidth = 1;
    constraints.gridy++;
    constraints.insets = new Insets(8, 0, 4, 10);
    panel.add(Theme.muted("期望时间"), constraints);
    constraints.gridx = 1;
    LocalDateTime defaultTime = LocalDateTime.now().plusDays(1).withHour(15).withMinute(0);
    Date defaultDate = Date.from(defaultTime.atZone(ZoneId.systemDefault()).toInstant());
    SpinnerDateModel dateModel =
        new SpinnerDateModel(defaultDate, null, null, java.util.Calendar.MINUTE);
    expectedSpinner.setModel(dateModel);
    expectedSpinner.setEditor(new JSpinner.DateEditor(expectedSpinner, "yyyy-MM-dd HH:mm"));
    expectedSpinner.setPreferredSize(new Dimension(190, 34));
    panel.add(expectedSpinner, constraints);

    constraints.gridx = 2;
    constraints.insets = new Insets(8, 8, 4, 0);
    panel.add(Theme.muted("备注（可选，200 字以内）"), constraints);

    constraints.gridx = 0;
    constraints.gridy++;
    constraints.gridwidth = 3;
    constraints.fill = GridBagConstraints.BOTH;
    constraints.insets = new Insets(0, 0, 0, 0);
    noteArea.setLineWrap(true);
    noteArea.setWrapStyleWord(true);
    noteArea.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(Theme.BORDER),
            BorderFactory.createEmptyBorder(8, 10, 8, 10)));
    panel.add(noteArea, constraints);
    return panel;
  }

  private JPanel actions() {
    JPanel panel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 12));
    panel.setBackground(Theme.BG);
    JButton close = Theme.secondary("关闭");
    close.addActionListener(event -> dispose());
    panel.add(close);
    if (user.getRole() == Role.BUYER
        && product.getStatus() == ProductStatus.PUBLISHED
        && product.getSellerId() != user.getUserId()) {
      JButton reserve = Theme.primary("提交预约");
      reserve.addActionListener(event -> submitReservation());
      panel.add(reserve);
    }
    return panel;
  }

  private void submitReservation() {
    Date date = (Date) expectedSpinner.getValue();
    LocalDateTime expected = LocalDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault());
    try {
      market
          .reservations()
          .reserve(user.getUserId(), product.getProductId(), expected, noteArea.getText());
      UiUtils.info(this, "预约已提交，请等待卖家确认。可在“我的预约”中查看状态。");
      dispose();
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }

  private JLabel sectionTitle(String text) {
    JLabel label = new JLabel(text);
    label.setFont(Theme.font(Font.BOLD, 15));
    label.setForeground(Theme.INK);
    return label;
  }
}
