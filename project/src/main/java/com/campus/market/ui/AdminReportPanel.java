package com.campus.market.ui;

import com.campus.market.Marketplace;
import com.campus.market.domain.Product;
import com.campus.market.domain.Report;
import com.campus.market.domain.ReportStatus;
import com.campus.market.domain.User;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.event.ListSelectionEvent;
import javax.swing.table.DefaultTableModel;

/** 管理员举报处理。 */
public final class AdminReportPanel extends JPanel implements Refreshable {

  private final Marketplace market;
  private final User admin;
  private final AppShell shell;
  private final DefaultTableModel model =
      new DefaultTableModel(new Object[] {"编号", "商品", "举报人", "原因", "提交时间", "状态"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
          return false;
        }
      };
  private final JTable table = new JTable(model);
  private final JTextArea detailArea = UiUtils.readOnlyArea("请选择待处理举报查看详情。", 7);
  private List<Report> reports = List.of();

  public AdminReportPanel(Marketplace market, User admin, AppShell shell) {
    this.market = market;
    this.admin = admin;
    this.shell = shell;
    setLayout(new BorderLayout(0, 12));
    setBackground(Theme.BG);
    setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));
    add(header(), BorderLayout.NORTH);
    add(content(), BorderLayout.CENTER);
    refreshData();
  }

  private JPanel header() {
    JPanel panel = Theme.card();
    panel.setLayout(new BorderLayout());
    JPanel texts = new JPanel();
    texts.setOpaque(false);
    texts.setLayout(new javax.swing.BoxLayout(texts, javax.swing.BoxLayout.Y_AXIS));
    JLabel title = Theme.title("举报处理", 20);
    title.setAlignmentX(LEFT_ALIGNMENT);
    texts.add(title);
    JLabel hint = Theme.muted("确认违规会下架未售出商品并取消有效预约；已售出商品仅增加违规标记。");
    hint.setAlignmentX(LEFT_ALIGNMENT);
    texts.add(hint);
    panel.add(texts, BorderLayout.WEST);

    JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 7, 4));
    actions.setOpaque(false);
    JButton refresh = Theme.secondary("刷新");
    refresh.addActionListener(event -> refreshData());
    actions.add(refresh);
    JButton view = Theme.secondary("查看商品");
    view.addActionListener(event -> viewSelected());
    actions.add(view);
    JButton disable = Theme.warning("停用卖家");
    disable.addActionListener(event -> disableSeller());
    actions.add(disable);
    JButton reject = Theme.secondary("驳回");
    reject.addActionListener(event -> rejectSelected());
    actions.add(reject);
    JButton confirm = Theme.danger("确认违规");
    confirm.addActionListener(event -> confirmSelected());
    actions.add(confirm);
    panel.add(actions, BorderLayout.EAST);
    return panel;
  }

  private JPanel content() {
    JPanel panel = Theme.card();
    panel.setLayout(new BorderLayout(0, 10));
    Theme.styleTable(table);
    UiUtils.setColumnWidths(table, 60, 340, 100, 100, 145, 90);
    table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    table.getSelectionModel().addListSelectionListener(this::selectionChanged);
    UiUtils.colorColumn(
        table,
        5,
        value ->
            java.util.Arrays.stream(ReportStatus.values())
                .filter(status -> status.label().equals(value))
                .findFirst()
                .map(UiUtils::reportColor)
                .orElse(Theme.MUTED));
    JScrollPane tableScroll = new JScrollPane(table);
    tableScroll.setBorder(BorderFactory.createEmptyBorder());
    JPanel detail = new JPanel(new BorderLayout());
    detail.setOpaque(false);
    JLabel label = Theme.title("举报详情", 14);
    label.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));
    detail.add(label, BorderLayout.NORTH);
    detail.add(new JScrollPane(detailArea), BorderLayout.CENTER);
    JSplitPane splitPane = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tableScroll, detail);
    splitPane.setResizeWeight(0.65);
    splitPane.setBorder(BorderFactory.createEmptyBorder());
    splitPane.setDividerSize(8);
    panel.add(splitPane, BorderLayout.CENTER);
    JLabel footer = Theme.muted("停用卖家将级联下架其待审核、已发布、已预约商品，并取消相关有效预约。");
    footer.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
    panel.add(footer, BorderLayout.SOUTH);
    return panel;
  }

  @Override
  public void refreshData() {
    try {
      reports = market.reports().pendingReports(admin.getUserId());
      model.setRowCount(0);
      for (Report report : reports) {
        Product product = market.reports().productOf(report);
        model.addRow(
            new Object[] {
              report.getReportId(),
              product.getTitle(),
              market.usernameOf(report.getReporterId()),
              report.getReason(),
              UiUtils.dateTime(report.getCreatedAt()),
              report.getStatus().label()
            });
      }
      if (!reports.isEmpty()) {
        table.setRowSelectionInterval(0, 0);
      } else {
        detailArea.setText("当前没有待处理举报。");
      }
      if (shell != null) {
        shell.refreshUnread();
      }
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }

  private void selectionChanged(ListSelectionEvent event) {
    if (event.getValueIsAdjusting()) {
      return;
    }
    Report report = selected();
    if (report == null) {
      return;
    }
    try {
      Product product = market.reports().productOf(report);
      detailArea.setText(
          "商品："
              + product.getTitle()
              + "（"
              + product.getStatus().label()
              + "，卖家 "
              + market.usernameOf(product.getSellerId())
              + "）\n举报人："
              + market.usernameOf(report.getReporterId())
              + "    原因："
              + report.getReason()
              + "    版本：v"
              + report.getVersion()
              + "\n\n举报说明：\n"
              + report.getDetail()
              + "\n\n商品描述：\n"
              + product.getDescription());
      detailArea.setCaretPosition(0);
    } catch (RuntimeException ex) {
      detailArea.setText(ex.getMessage());
    }
  }

  private Report selected() {
    int row = UiUtils.selectedModelRow(table);
    return row < 0 || row >= reports.size() ? null : reports.get(row);
  }

  private void rejectSelected() {
    Report report = selected();
    if (report == null) {
      UiUtils.info(this, "请先选择一条举报");
      return;
    }
    String note = UiUtils.prompt(this, "请输入驳回说明（可选）");
    if (note == null) {
      return;
    }
    try {
      market
          .reports()
          .handle(
              admin.getUserId(),
              report.getReportId(),
              ReportStatus.REJECTED,
              note,
              report.getVersion());
      UiUtils.info(this, "举报已驳回，举报人会收到通知");
      refreshData();
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }

  private void confirmSelected() {
    Report report = selected();
    if (report == null) {
      UiUtils.info(this, "请先选择一条举报");
      return;
    }
    String note = UiUtils.prompt(this, "请输入处理说明（可选）");
    if (note == null) {
      return;
    }
    if (!UiUtils.confirm(this, "确认该商品违规吗？未售出商品将被下架。")) {
      return;
    }
    try {
      market
          .reports()
          .handle(
              admin.getUserId(),
              report.getReportId(),
              ReportStatus.CONFIRMED,
              note,
              report.getVersion());
      UiUtils.info(this, "已确认违规并完成处置");
      refreshData();
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }

  private void disableSeller() {
    Report report = selected();
    if (report == null) {
      UiUtils.info(this, "请先选择一条举报");
      return;
    }
    Product product;
    try {
      product = market.reports().productOf(report);
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
      return;
    }
    String reason = UiUtils.prompt(this, "请输入停用卖家原因（2-200 字）");
    if (reason == null || reason.isBlank()) {
      return;
    }
    if (!UiUtils.confirm(
        this, "确定停用卖家 " + market.usernameOf(product.getSellerId()) + " 吗？其商品会被级联下架。")) {
      return;
    }
    try {
      int affected =
          market.reports().disableSeller(admin.getUserId(), product.getSellerId(), reason);
      UiUtils.info(this, "卖家已停用，共下架 " + affected + " 件商品");
      refreshData();
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }

  private void viewSelected() {
    Report report = selected();
    if (report == null) {
      UiUtils.info(this, "请先选择一条举报");
      return;
    }
    try {
      Product product = market.reports().productOf(report);
      new ProductDetailDialog(UiUtils.windowOf(this), market, admin, product).setVisible(true);
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }
}
