package com.campus.market.ui;

import com.campus.market.Marketplace;
import com.campus.market.domain.OperationLog;
import com.campus.market.domain.User;
import com.campus.market.domain.value.LogQuery;
import com.campus.market.domain.value.PageResult;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SpinnerDateModel;
import javax.swing.table.DefaultTableModel;

/** 管理员操作日志查询。日志只读，不提供修改和删除入口。 */
public final class AdminLogPanel extends JPanel implements Refreshable {

  private final Marketplace market;
  private final User admin;
  private final JSpinner fromSpinner = new JSpinner();
  private final JSpinner toSpinner = new JSpinner();
  private final JTextField operatorField = Theme.textField(10);
  private final JTextField actionField = Theme.textField(12);
  private final JComboBox<String> objectBox =
      new JComboBox<>(
          new String[] {"全部对象", "USER", "PRODUCT", "RESERVATION", "REPORT", "CATEGORY"});
  private final DefaultTableModel model =
      new DefaultTableModel(new Object[] {"时间", "操作人", "角色", "对象", "对象ID", "动作", "结果", "详情"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
          return false;
        }
      };
  private final JTable table = new JTable(model);
  private final JLabel pageLabel = Theme.muted("第 0 / 0 页");
  private int currentPage = 1;
  private int totalPages;

  public AdminLogPanel(Marketplace market, User admin, AppShell shell) {
    this.market = market;
    this.admin = admin;
    setLayout(new BorderLayout(0, 12));
    setBackground(Theme.BG);
    setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));
    add(filters(), BorderLayout.NORTH);
    add(tablePanel(), BorderLayout.CENTER);
    initDates();
    query(1);
  }

  private JPanel filters() {
    JPanel panel = Theme.card();
    panel.setLayout(new javax.swing.BoxLayout(panel, javax.swing.BoxLayout.Y_AXIS));
    JPanel rowOne = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 3));
    rowOne.setOpaque(false);
    JLabel title = Theme.title("操作日志", 20);
    rowOne.add(title);
    rowOne.add(Theme.muted("只追加、不可修改或删除；关键操作与业务状态同事务记录。"));
    panel.add(rowOne);

    JPanel rowTwo = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 3));
    rowTwo.setOpaque(false);
    rowTwo.add(Theme.muted("开始"));
    rowTwo.add(fromSpinner);
    rowTwo.add(Theme.muted("结束"));
    rowTwo.add(toSpinner);
    rowTwo.add(Theme.muted("操作人"));
    operatorField.setPreferredSize(new Dimension(120, 32));
    rowTwo.add(operatorField);
    rowTwo.add(Theme.muted("对象"));
    objectBox.setPreferredSize(new Dimension(120, 32));
    rowTwo.add(objectBox);
    rowTwo.add(Theme.muted("动作"));
    actionField.setPreferredSize(new Dimension(130, 32));
    rowTwo.add(actionField);
    JButton query = Theme.primary("查询");
    query.addActionListener(event -> query(1));
    rowTwo.add(query);
    JButton reset = Theme.secondary("重置");
    reset.addActionListener(event -> resetFilters());
    rowTwo.add(reset);
    panel.add(rowTwo);
    return panel;
  }

  private JPanel tablePanel() {
    JPanel panel = Theme.card();
    panel.setLayout(new BorderLayout());
    Theme.styleTable(table);
    UiUtils.setColumnWidths(table, 145, 100, 75, 95, 65, 165, 80, 380);
    UiUtils.colorColumn(table, 6, value -> "SUCCESS".equals(value) ? Theme.TEAL : Theme.RED);
    JScrollPane scrollPane = new JScrollPane(table);
    scrollPane.setBorder(BorderFactory.createEmptyBorder());
    panel.add(scrollPane, BorderLayout.CENTER);

    JPanel pager = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
    pager.setOpaque(false);
    JButton previous = Theme.secondary("上一页");
    previous.addActionListener(event -> query(currentPage - 1));
    JButton next = Theme.secondary("下一页");
    next.addActionListener(event -> query(currentPage + 1));
    pager.add(pageLabel);
    pager.add(previous);
    pager.add(next);
    panel.add(pager, BorderLayout.SOUTH);
    return panel;
  }

  private void initDates() {
    LocalDate today = LocalDate.now();
    setSpinner(fromSpinner, today.minusDays(30));
    setSpinner(toSpinner, today);
  }

  private void setSpinner(JSpinner spinner, LocalDate date) {
    Date value = Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant());
    spinner.setModel(new SpinnerDateModel(value, null, null, java.util.Calendar.DAY_OF_MONTH));
    spinner.setEditor(new JSpinner.DateEditor(spinner, "yyyy-MM-dd"));
    spinner.setPreferredSize(new Dimension(115, 32));
  }

  private void resetFilters() {
    LocalDate today = LocalDate.now();
    setSpinner(fromSpinner, today.minusDays(30));
    setSpinner(toSpinner, today);
    operatorField.setText("");
    actionField.setText("");
    objectBox.setSelectedIndex(0);
    query(1);
  }

  private void query(int page) {
    try {
      LocalDateTime from = toDate((Date) fromSpinner.getValue()).atStartOfDay();
      LocalDateTime to = toDate((Date) toSpinner.getValue()).atTime(23, 59, 59, 999_000_000);
      String objectType =
          objectBox.getSelectedIndex() <= 0 ? "" : (String) objectBox.getSelectedItem();
      LogQuery logQuery =
          new LogQuery(
              from,
              to,
              operatorField.getText(),
              objectType,
              actionField.getText(),
              Math.max(1, page),
              50);
      PageResult<OperationLog> result = market.audit().query(admin.getUserId(), logQuery);
      if (result.items().isEmpty() && result.total() > 0 && page > result.totalPages()) {
        query(result.totalPages());
        return;
      }
      currentPage = result.page();
      totalPages = result.totalPages();
      model.setRowCount(0);
      for (OperationLog log : result.items()) {
        model.addRow(
            new Object[] {
              UiUtils.dateTime(log.getCreatedAt()),
              log.getOperatorName(),
              log.getRole() == null ? "系统" : log.getRole().label(),
              log.getObjectType(),
              log.getObjectId(),
              log.getAction(),
              log.getResult(),
              UiUtils.truncated(log.getDetail(), 60)
            });
      }
      pageLabel.setText(
          result.total() == 0
              ? "暂无日志"
              : "第 " + currentPage + " / " + totalPages + " 页，共 " + result.total() + " 条");
      if (!result.items().isEmpty()) {
        table.setRowSelectionInterval(0, 0);
      }
    } catch (RuntimeException ex) {
      UiUtils.error(this, ex);
    }
  }

  private LocalDate toDate(Date date) {
    return LocalDate.ofInstant(date.toInstant(), ZoneId.systemDefault());
  }

  @Override
  public void refreshData() {
    query(currentPage == 0 ? 1 : currentPage);
  }
}
