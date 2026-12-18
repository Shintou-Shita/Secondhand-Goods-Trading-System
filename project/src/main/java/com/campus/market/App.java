package com.campus.market;

import com.campus.market.ui.MainFrame;
import com.campus.market.ui.Theme;
import java.awt.GraphicsEnvironment;
import java.nio.file.Path;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/** 桌面应用入口。 */
public final class App {

  private App() {}

  public static void main(String[] args) {
    if (GraphicsEnvironment.isHeadless()) {
      System.err.println("当前环境为 headless，无法启动 Swing 桌面界面。请在有图形界面的环境运行。");
      return;
    }
    SwingUtilities.invokeLater(
        () -> {
          try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            Theme.install();
            Path dataFile = resolveDataFile(args);
            Marketplace market = Marketplace.open(dataFile);
            Runtime.getRuntime().addShutdownHook(new Thread(market::close));
            MainFrame frame = new MainFrame(market);
            frame.setVisible(true);
            System.out.println("拾光集市已启动，数据文件：" + dataFile.toAbsolutePath());
            System.out.println("演示账号：admin/admin123，linxiao/seller123，xiaobei/buyer123");
          } catch (Exception ex) {
            ex.printStackTrace();
            JOptionPane.showMessageDialog(
                null, "应用启动失败：" + ex.getMessage(), "启动失败", JOptionPane.ERROR_MESSAGE);
          }
        });
  }

  private static Path resolveDataFile(String[] args) {
    String property = System.getProperty("market.data");
    if (property != null && !property.isBlank()) {
      return Path.of(property);
    }
    for (String arg : args) {
      if (arg.startsWith("--data=")) {
        return Path.of(arg.substring("--data=".length()));
      }
    }
    return Path.of("data", "market.json");
  }
}
