/*
 * Hello Minecraft! Launcher.
 * Copyright (C) 2013  huangyuhui <huanghongxun2008@126.com>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see {http://www.gnu.org/licenses/}.
 */
package org.jackhuang.hellominecraft.launcher.ui;

import java.awt.Graphics;
import java.awt.Graphics2D;
import javax.swing.JPanel;
import javax.swing.Timer;
import org.jackhuang.hellominecraft.launcher.setting.Settings;

/**
 *
 * @author huangyuhui
 */
public class AnimatedPanel extends JPanel implements Selectable {

    private static final long SLIDE_DURATION_NANOS = 160000000L;
    private static final int SLIDE_DISTANCE = 50;
    private final Timer timer;
    private long slideStart;
    private int slideDirection = 1;

    public AnimatedPanel() {
        timer = new Timer(16, e -> {
            if (System.nanoTime() - slideStart >= SLIDE_DURATION_NANOS)
                ((Timer) e.getSource()).stop();
            repaint();
        });
    }

    public void animate() {
        if (slideDirection != 0 && Settings.getInstance().isEnableAnimation()) {
            slideStart = System.nanoTime();
            timer.restart();
            repaint();
        }
    }

    @Override
    public void paint(Graphics g) {
        if (!timer.isRunning() || !(g instanceof Graphics2D)) {
            super.paint(g);
            return;
        }
        double progress = Math.min(1.0, (double) (System.nanoTime() - slideStart) / SLIDE_DURATION_NANOS);
        double remaining = 1 - Math.sin(progress * Math.PI / 2);
        int offset = (int) Math.round(slideDirection * SLIDE_DISTANCE * remaining);
        if (offset == 0) {
            super.paint(g);
            return;
        }
        Graphics2D gg = (Graphics2D) g;
        int width = this.getWidth();
        int height = this.getHeight();
        if (isOpaque()) {
            gg.setColor(getBackground());
            gg.fillRect(0, 0, width, height);
        }
        Graphics2D shifted = (Graphics2D) gg.create();
        try {
            shifted.translate(offset, 0);
            super.paint(shifted);
        } finally {
            shifted.dispose();
        }
    }

    boolean selected = false;

    @Override
    public boolean isSelected() {
        return selected;
    }

    final void onSelect(int indexChange) {
        if (!isSelected())
            slideDirection = Integer.signum(indexChange);
        onSelect();
    }

    @Override
    public void onSelect() {
        if (!selected)
            animate();
        selected = true;
    }

    @Override
    public void onLeave() {
        timer.stop();
        selected = false;
    }

    boolean created = false;

    @Override
    public void onCreate() {
        created = true;
    }

    @Override
    public boolean isCreated() {
        return created;
    }
}
