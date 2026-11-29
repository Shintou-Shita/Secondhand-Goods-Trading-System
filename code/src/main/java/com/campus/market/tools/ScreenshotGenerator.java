package com.campus.market.tools;

import com.campus.market.Marketplace;
import com.campus.market.domain.User;
import com.campus.market.infrastructure.TimeProvider;
import com.campus.market.ui.AppShell;
import com.campus.market.ui.LoginPanel;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/** 无显示器环境下的界面截图生成器。将 Swing 组件直接绘制到 BufferedImage， 用于实验报告中的运行界面展示。 */
public final class ScreenshotGenerator {

  private static final int WIDTH = 1240;
  private static final int HEIGHT = 820;

  private ScreenshotGenerator() {}

  public static void main(String[] args) throws Exception {
    Path output = Path.of(args.length > 0 ? args[0] : "screenshots");
    Files.createDirectories(output);
    TimeProvider clock = () -> LocalDateTime.of(2026, 11, 29, 10, 0);
    Marketplace market = Marketplace.demo(clock);

    render(new LoginPanel(null, market), output.resolve("01-登录界面.png"));

    User buyer = market.login("xiaobei", "buyer123");
    AppShell buyerShell = new AppShell(market, buyer, null);
    buyerShell.show("market");
    render(buyerShell, output.resolve("02-买家商品大厅.png"));

    User seller = market.login("linxiao", "seller123");
    AppShell sellerShell = new AppShell(market, seller, null);
    sellerShell.show("products");
    render(sellerShell, output.resolve("03-卖家工作台.png"));

    sellerShell.show("reservations");
    render(sellerShell, output.resolve("04-卖家预约管理.png"));

    sellerShell.show("stats");
    render(sellerShell, output.resolve("05-卖家经营统计.png"));

    User admin = market.login("admin", "admin123");
    AppShell adminShell = new AppShell(market, admin, null);
    adminShell.show("review");
    render(adminShell, output.resolve("06-管理员商品审核.png"));

    adminShell.show("reports");
    render(adminShell, output.resolve("07-管理员举报处理.png"));

    adminShell.show("logs");
    render(adminShell, output.resolve("08-管理员操作日志.png"));

    market.close();
    System.out.println("截图已生成：" + output.toAbsolutePath());
  }

  private static void render(Component component, Path file) throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          component.setSize(WIDTH, HEIGHT);
          if (component instanceof Container container) {
            layoutRecursively(container);
          }
          BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
          Graphics2D graphics = image.createGraphics();
          graphics.setRenderingHint(
              RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
          graphics.setRenderingHint(
              RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
          component.paint(graphics);
          graphics.dispose();
          try {
            ImageIO.write(image, "png", file.toFile());
          } catch (IOException ex) {
            throw new IllegalStateException("写入截图失败：" + file, ex);
          }
        });
    System.out.println(file.getFileName());
  }

  private static void layoutRecursively(Container container) {
    container.doLayout();
    for (Component child : container.getComponents()) {
      if (child instanceof Container nested) {
        layoutRecursively(nested);
      }
    }
  }
}
