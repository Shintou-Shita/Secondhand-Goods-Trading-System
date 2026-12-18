package com.campus.market.ui;

import com.campus.market.Marketplace;
import com.campus.market.domain.Role;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;

/** 注册界面。 */
public final class RegisterPanel extends JPanel {

  private final MainFrame frame;
  private final Marketplace market;
  private final JTextField usernameField = Theme.textField(22);
  private final JTextField phoneField = Theme.textField(22);
  private final JTextField emailField = Theme.textField(22);
  private final JPasswordField passwordField = new JPasswordField(22);
  private final JPasswordField confirmField = new JPasswordField(22);
  private final JComboBox<String> roleBox = new JComboBox<>(new String[] {"买家", "卖家"});

  public RegisterPanel(MainFrame frame, Marketplace market) {
    this.frame = frame;
    this.market = market;
    setLayout(new BorderLayout());
    setBackground(Theme.BG);
    add(header(), BorderLayout.NORTH);
    add(form(), BorderLayout.CENTER);
  }

  private JPanel header() {
    JPanel panel = new JPanel(new BorderLayout());
    panel.setBackground(Theme.BG);
    panel.setBorder(javax.swing.BorderFactory.createEmptyBorder(28, 48, 10, 48));
    JLabel title = Theme.title("创建校园账号", 28);
    panel.add(title, BorderLayout.WEST);
    JButton back = Theme.secondary("返回登录");
    back.addActionListener(event -> frame.showLogin());
    panel.add(back, BorderLayout.EAST);
    return panel;
  }

  private JPanel form() {
    JPanel wrapper = new JPanel(new GridBagLayout());
    wrapper.setBackground(Theme.BG);
    JPanel card = Theme.card();
    card.setLayout(new GridBagLayout());
    card.setPreferredSize(new Dimension(560, 560));
    GridBagConstraints constraints = new GridBagConstraints();
    constraints.gridx = 0;
    constraints.gridy = 0;
    constraints.gridwidth = 2;
    constraints.anchor = GridBagConstraints.WEST;
    constraints.insets = new Insets(2, 4, 2, 4);
    card.add(Theme.muted("注册后可在买家或卖家身份下使用平台；管理员账号由平台预置。"), constraints);

    constraints.gridy++;
    constraints.insets = new Insets(16, 4, 16, 4);
    constraints.fill = GridBagConstraints.HORIZONTAL;
    card.add(separator(), constraints);

    addField(card, constraints, "用户名", usernameField, "3-20 个字符，支持中文、字母、数字和下划线");
    addField(card, constraints, "手机号", phoneField, "11 位手机号，用于登录和联系");
    addField(card, constraints, "邮箱", emailField, "用于找回账号，不会公开展示");
    addField(card, constraints, "密码", passwordField, "至少 8 位，必须同时包含字母和数字");
    addField(card, constraints, "确认密码", confirmField, "请再次输入密码");

    constraints.gridy++;
    constraints.gridwidth = 1;
    constraints.fill = GridBagConstraints.NONE;
    constraints.insets = new Insets(6, 4, 6, 4);
    card.add(fieldLabel("注册身份"), constraints);
    constraints.gridx = 1;
    roleBox.setPreferredSize(new Dimension(320, 36));
    card.add(roleBox, constraints);

    constraints.gridx = 0;
    constraints.gridy++;
    constraints.gridwidth = 2;
    constraints.fill = GridBagConstraints.HORIZONTAL;
    constraints.insets = new Insets(22, 4, 4, 4);
    JButton submit = Theme.primary("注册账号");
    submit.setPreferredSize(new Dimension(320, 42));
    submit.addActionListener(event -> submit());
    card.add(submit, constraints);

    wrapper.add(card);
    return wrapper;
  }

  private void addField(
      JPanel card,
      GridBagConstraints constraints,
      String label,
      javax.swing.JComponent field,
      String hint) {
    constraints.gridx = 0;
    constraints.gridy++;
    constraints.gridwidth = 1;
    constraints.fill = GridBagConstraints.NONE;
    constraints.insets = new Insets(4, 4, 4, 12);
    card.add(fieldLabel(label), constraints);

    constraints.gridx = 1;
    constraints.fill = GridBagConstraints.HORIZONTAL;
    constraints.insets = new Insets(4, 4, 4, 4);
    field.setPreferredSize(new Dimension(320, 36));
    if (field instanceof JPasswordField password) {
      password.setBorder(
          javax.swing.BorderFactory.createCompoundBorder(
              javax.swing.BorderFactory.createLineBorder(Theme.BORDER),
              javax.swing.BorderFactory.createEmptyBorder(7, 10, 7, 10)));
    }
    card.add(field, constraints);

    constraints.gridx = 0;
    constraints.gridy++;
    constraints.gridwidth = 2;
    constraints.insets = new Insets(0, 4, 10, 4);
    JLabel hintLabel = Theme.muted(hint);
    hintLabel.setFont(Theme.font(Font.PLAIN, 11));
    card.add(hintLabel, constraints);
  }

  private JLabel fieldLabel(String text) {
    JLabel label = new JLabel(text);
    label.setFont(Theme.font(Font.BOLD, 13));
    label.setForeground(Theme.INK);
    return label;
  }

  private JPanel separator() {
    JPanel panel = new JPanel();
    panel.setBackground(Theme.BORDER);
    panel.setPreferredSize(new Dimension(1, 1));
    return panel;
  }

  private void submit() {
    String password = new String(passwordField.getPassword());
    String confirm = new String(confirmField.getPassword());
    if (!password.equals(confirm)) {
      UiUtils.info(this, "两次输入的密码不一致，请重新输入");
      return;
    }
    Role role = roleBox.getSelectedIndex() == 1 ? Role.SELLER : Role.BUYER;
    try {
      market.register(
          usernameField.getText(), phoneField.getText(), emailField.getText(), password, role);
      UiUtils.info(this, "注册成功，请使用新账号登录");
      clear();
      frame.showLogin();
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }

  private void clear() {
    usernameField.setText("");
    phoneField.setText("");
    emailField.setText("");
    passwordField.setText("");
    confirmField.setText("");
    roleBox.setSelectedIndex(0);
  }
}
