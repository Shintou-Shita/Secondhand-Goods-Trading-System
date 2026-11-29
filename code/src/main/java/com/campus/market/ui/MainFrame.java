package com.campus.market.ui;

import com.campus.market.Marketplace;
import com.campus.market.domain.User;
import java.awt.CardLayout;
import java.awt.Dimension;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.Timer;

/** 主窗口。登录、注册和登录后的工作区通过 CardLayout 切换。 */
public final class MainFrame extends JFrame {

  private static final String CARD_LOGIN = "login";
  private static final String CARD_REGISTER = "register";
  private static final String CARD_HOME = "home";

  private final Marketplace market;
  private final CardLayout cards = new CardLayout();
  private final JPanel root = new JPanel(cards);
  private final LoginPanel loginPanel;
  private final RegisterPanel registerPanel;
  private AppShell shell;
  private User currentUser;

  public MainFrame(Marketplace market) {
    super("拾光集市 · 校园二手交易平台");
    this.market = market;
    this.loginPanel = new LoginPanel(this, market);
    this.registerPanel = new RegisterPanel(this, market);
    root.add(loginPanel, CARD_LOGIN);
    root.add(registerPanel, CARD_REGISTER);
    setContentPane(root);
    setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
    setSize(1240, 820);
    setMinimumSize(new Dimension(1080, 720));
    setLocationRelativeTo(null);
    addWindowListener(
        new java.awt.event.WindowAdapter() {
          @Override
          public void windowClosing(java.awt.event.WindowEvent event) {
            market.close();
          }
        });
    Timer sessionTimer = new Timer(30_000, event -> checkSession());
    sessionTimer.start();
  }

  public void showLogin() {
    if (shell != null) {
      root.remove(shell);
      shell = null;
    }
    currentUser = null;
    loginPanel.reset();
    cards.show(root, CARD_LOGIN);
    setTitle("拾光集市 · 校园二手交易平台");
  }

  public void showRegister() {
    cards.show(root, CARD_REGISTER);
  }

  public void showHome(User user) {
    currentUser = user;
    if (shell != null) {
      root.remove(shell);
    }
    shell = new AppShell(market, user, this);
    root.add(shell, CARD_HOME);
    cards.show(root, CARD_HOME);
    setTitle("拾光集市 · " + user.getUsername() + "（" + user.getRole().label() + "）");
    revalidate();
    repaint();
  }

  public void logout() {
    if (UiUtils.confirm(this, "确定退出当前账号吗？")) {
      market.logout();
      showLogin();
    }
  }

  public Marketplace market() {
    return market;
  }

  private void checkSession() {
    if (shell != null && currentUser != null && market.isSessionExpired()) {
      UiUtils.info(this, "会话已超过 30 分钟无操作，请重新登录");
      market.logout();
      showLogin();
    }
  }
}
