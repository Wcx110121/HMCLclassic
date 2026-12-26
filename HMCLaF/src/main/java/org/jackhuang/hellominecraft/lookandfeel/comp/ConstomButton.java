/*
 * Copyright 2013 huangyuhui <huanghongxun2008@126.com>
 * 
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 * 
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 * 
 * You should have received a copy of the GNU General Public License
 * along with this program.
 */
package org.jackhuang.hellominecraft.lookandfeel.comp;

import java.awt.Color;
import javax.swing.Timer;
import org.jackhuang.hellominecraft.util.ui.GraphicsUtils;

/**
 *
 * @author huangyuhui
 */
public class ConstomButton extends javax.swing.JButton {
    public Color normalFg = GraphicsUtils.getWebColorWithAlpha("DDDDDD6F"), normalBg = GraphicsUtils.getWebColorWithAlpha("DDDDDD6F"),
	    prelightFg = GraphicsUtils.getWebColorWithAlpha("FFFFFF7F"), prelightBg = GraphicsUtils.getWebColorWithAlpha("FFFFFF7F"),
	    activeFg = GraphicsUtils.getWebColorWithAlpha("EAEDF83F"), activeBg = GraphicsUtils.getWebColorWithAlpha("EAEDF83F");
    public int drawPercent = 0;
    public long lastDrawTime = 0;
    public int radix = 0;
    public boolean notDraw = false;

    private static final long HOVER_DURATION_NANOS = 144000000L;
    private final Timer hoverTimer = new Timer(16, e -> updateHover());
    private int hoverFrom;
    private int hoverTo;
    private long hoverStart;

    public ConstomButton() {
        setRolloverEnabled(true);
        addChangeListener(e -> {
            int target = isEnabled() && getModel().isRollover() ? 100 : 0;
            if (target == hoverTo)
                return;
            hoverFrom = drawPercent;
            hoverTo = target;
            hoverStart = System.nanoTime();
            if (hoverFrom != hoverTo)
                hoverTimer.start();
            else
                hoverTimer.stop();
        });
    }

    private void updateHover() {
        double progress = (double) (System.nanoTime() - hoverStart) / HOVER_DURATION_NANOS;
        int percent = hoverFrom + (int) Math.round((hoverTo - hoverFrom) * Math.min(progress, 1.0));
        if (progress >= 1.0)
            hoverTimer.stop();
        if (percent != drawPercent) {
            drawPercent = percent;
            repaint();
        }
    }

    @Override
    public void removeNotify() {
        super.removeNotify();
        hoverTimer.stop();
        drawPercent = 0;
        hoverTo = 0;
    }
}
