package com.campus.market.ui;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.JPanel;

/** 渐变背景面板，用于登录页品牌区。 */
public class GradientPanel extends JPanel {

  private final Color start;
  private final Color end;

  public GradientPanel(Color start, Color end) {
    this.start = start;
    this.end = end;
    setOpaque(false);
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g2 = (Graphics2D) graphics.create();
    g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    g2.setPaint(new GradientPaint(0, 0, start, getWidth(), getHeight(), end));
    g2.fillRect(0, 0, getWidth(), getHeight());
    g2.dispose();
    super.paintComponent(graphics);
  }
}
