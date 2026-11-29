package com.campus.market.ui;

import com.campus.market.Marketplace;
import com.campus.market.domain.User;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingConstants;

/** 登录界面。 */
public final class LoginPanel extends JPanel {

  private final MainFrame frame;
  private final Marketplace market;
  private final JTextField accountField = Theme.textField(22);
  private final JPasswordField passwordField = new JPasswordField(22);

  public LoginPanel(MainFrame frame, Marketplace market) {
    this.frame = frame;
    this.market = market;
    setLayout(new BorderLayout());
    setBackground(Theme.BG);
    add(brandPanel(), BorderLayout.WEST);
    add(formPanel(), BorderLayout.CENTER);
  }

  private JPanel brandPanel() {
    GradientPanel panel = new GradientPanel(new Color(0x0B5D57), new Color(0x129A8C));
    panel.setPreferredSize(new Dimension(520, 0));
    panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
    panel.setBorder(BorderFactory.createEmptyBorder(120, 64, 60, 64));

    JLabel logo = new JLabel("拾光集市");
    logo.setFont(Theme.font(Font.BOLD, 44));
    logo.setForeground(Color.WHITE);
    logo.setAlignmentX(LEFT_ALIGNMENT);
    panel.add(logo);

    JLabel english = new JLabel("CAMPUS  SECOND-HAND  MARKET");
    english.setFont(Theme.font(Font.PLAIN, 12));
    english.setForeground(new Color(0xC9F0E9));
    english.setAlignmentX(LEFT_ALIGNMENT);
    panel.add(Box.createVerticalStrut(8));
    panel.add(english);

    panel.add(Box.createVerticalStrut(44));
    JLabel slogan = new JLabel("让闲置物品，在校园里继续发光。");
    slogan.setFont(Theme.font(Font.PLAIN, 20));
    slogan.setForeground(new Color(0xE8FAF6));
    slogan.setAlignmentX(LEFT_ALIGNMENT);
    panel.add(slogan);

    panel.add(Box.createVerticalStrut(34));
    addFeature(panel, "真实审核", "商品经过管理员审核后才会公开");
    addFeature(panel, "预约交易", "在线预约，线下验货，状态全程可追踪");
    addFeature(panel, "安全可追溯", "关键操作留痕，违规商品及时下架");
    panel.add(Box.createVerticalGlue());

    JLabel footer = new JLabel("软件工程实验三 · Java Swing 实现");
    footer.setFont(Theme.font(Font.PLAIN, 12));
    footer.setForeground(new Color(0xB9E8E0));
    footer.setAlignmentX(LEFT_ALIGNMENT);
    panel.add(footer);
    return panel;
  }

  private void addFeature(JPanel parent, String title, String description) {
    JLabel titleLabel = new JLabel("●  " + title);
    titleLabel.setFont(Theme.font(Font.BOLD, 15));
    titleLabel.setForeground(Color.WHITE);
    titleLabel.setAlignmentX(LEFT_ALIGNMENT);
    JLabel descriptionLabel = new JLabel("    " + description);
    descriptionLabel.setFont(Theme.font(Font.PLAIN, 13));
    descriptionLabel.setForeground(new Color(0xC9F0E9));
    descriptionLabel.setAlignmentX(LEFT_ALIGNMENT);
    parent.add(titleLabel);
    parent.add(Box.createVerticalStrut(3));
    parent.add(descriptionLabel);
    parent.add(Box.createVerticalStrut(18));
  }

  private JPanel formPanel() {
    JPanel wrapper = new JPanel(new GridBagLayout());
    wrapper.setBackground(Theme.BG);
    JPanel card = Theme.card();
    card.setLayout(new GridBagLayout());
    card.setPreferredSize(new Dimension(440, 520));

    GridBagConstraints constraints = new GridBagConstraints();
    constraints.gridx = 0;
    constraints.gridy = 0;
    constraints.gridwidth = 2;
    constraints.anchor = GridBagConstraints.WEST;
    constraints.insets = new Insets(4, 4, 4, 4);

    JLabel title = Theme.title("欢迎回来", 28);
    card.add(title, constraints);

    constraints.gridy++;
    constraints.insets = new Insets(2, 4, 30, 4);
    card.add(Theme.muted("登录后继续浏览和交易校园闲置"), constraints);

    constraints.gridy++;
    constraints.insets = new Insets(4, 4, 6, 4);
    card.add(fieldLabel("用户名 / 手机号"), constraints);

    constraints.gridy++;
    constraints.fill = GridBagConstraints.HORIZONTAL;
    constraints.weightx = 1;
    constraints.insets = new Insets(0, 4, 16, 4);
    accountField.setPreferredSize(new Dimension(320, 38));
    card.add(accountField, constraints);

    constraints.gridy++;
    constraints.insets = new Insets(4, 4, 6, 4);
    card.add(fieldLabel("密码"), constraints);

    constraints.gridy++;
    constraints.insets = new Insets(0, 4, 24, 4);
    passwordField.setPreferredSize(new Dimension(320, 38));
    passwordField.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(Theme.BORDER),
            BorderFactory.createEmptyBorder(7, 10, 7, 10)));
    card.add(passwordField, constraints);

    constraints.gridy++;
    JButton loginButton = Theme.primary("登录");
    loginButton.setPreferredSize(new Dimension(320, 42));
    loginButton.addActionListener(event -> login());
    card.add(loginButton, constraints);

    constraints.gridy++;
    constraints.insets = new Insets(12, 4, 26, 4);
    JButton registerLink = new JButton("还没有账号？立即注册");
    registerLink.setBorderPainted(false);
    registerLink.setContentAreaFilled(false);
    registerLink.setForeground(Theme.TEAL);
    registerLink.setFont(Theme.font(Font.PLAIN, 13));
    registerLink.setHorizontalAlignment(SwingConstants.LEFT);
    registerLink.addActionListener(event -> frame.showRegister());
    card.add(registerLink, constraints);

    constraints.gridy++;
    constraints.insets = new Insets(0, 4, 0, 4);
    JPanel demo = new JPanel();
    demo.setOpaque(false);
    demo.setLayout(new BoxLayout(demo, BoxLayout.Y_AXIS));
    JLabel demoTitle = Theme.muted("演示账号（密码均为字母 + 数字）");
    demo.add(demoTitle);
    demo.add(Box.createVerticalStrut(5));
    demo.add(Theme.muted("管理员  admin / admin123"));
    demo.add(Theme.muted("卖家    linxiao / seller123"));
    demo.add(Theme.muted("买家    xiaobei / buyer123"));
    card.add(demo, constraints);

    wrapper.add(card);
    passwordField.addActionListener(event -> login());
    accountField.addActionListener(event -> passwordField.requestFocusInWindow());
    return wrapper;
  }

  private JLabel fieldLabel(String text) {
    JLabel label = new JLabel(text);
    label.setFont(Theme.font(Font.BOLD, 13));
    label.setForeground(Theme.INK);
    return label;
  }

  public void reset() {
    accountField.setText("");
    passwordField.setText("");
    accountField.requestFocusInWindow();
  }

  private void login() {
    String account = accountField.getText();
    String password = new String(passwordField.getPassword());
    try {
      User user = market.login(account, password);
      passwordField.setText("");
      frame.showHome(user);
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }
}
