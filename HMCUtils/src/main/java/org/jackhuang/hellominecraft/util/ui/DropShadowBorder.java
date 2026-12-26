/*
 * Hello Minecraft!.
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
package org.jackhuang.hellominecraft.util.ui;

import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.image.BufferedImage;
import javax.swing.border.AbstractBorder;

public class DropShadowBorder extends AbstractBorder {

    private Color color;
    private final int thickness;
    private final Insets insets;
    private BufferedImage shadow;

    public DropShadowBorder(Color color) {
        this(color, 3);
    }

    public DropShadowBorder(Color color, int thickness) {
        this.thickness = thickness;
        this.color = color;

        this.insets = new Insets(thickness * 4, thickness * 4, thickness * 4, thickness * 4);
    }

    public void setColor(Color c) {
        if (!color.equals(c)) {
            color = c;
            shadow = null;
        }
    }

    @Override
    public Insets getBorderInsets(Component c) {
        return this.insets;
    }

    @Override
    public Insets getBorderInsets(Component c, Insets insets) {
        return getBorderInsets(c);
    }

    @Override
    public void paintBorder(Component c, Graphics g, int x, int y, int width, int height) {
        if (width <= 0 || height <= 0)
            return;
        if (shadow == null || shadow.getWidth() != width || shadow.getHeight() != height) {
            shadow = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g2 = shadow.createGraphics();
            g2.setColor(this.color);
            int border = this.thickness * 4;
            g2.fillRect(border, border + border / 6, width - border * 2, height - border * 2);
            g2.dispose();

            FastBlurFilter blur = new FastBlurFilter(this.thickness);
            shadow = blur.filter(shadow, null);
            shadow = blur.filter(shadow, null);
            shadow = blur.filter(shadow, null);
            shadow = blur.filter(shadow, null);

        }
        g.drawImage(shadow, x, y, null);
    }
}
