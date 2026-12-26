/*
 * $Id: MetroGraphicsUtils.java,v 1.9 2005/12/05 15:00:55 kizune Exp $
 *
 * Copyright 2004 Sun Microsystems, Inc., 4150 Network Circle,
 * Santa Clara, California 95054, U.S.A. All rights reserved.
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 *
 * This library is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this library; if not, write to the Free Software
 * Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA  02110-1301  USA
 */
package org.jackhuang.hellominecraft.lookandfeel.painter;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import javax.swing.plaf.synth.SynthConstants;
import javax.swing.plaf.synth.SynthContext;
import javax.swing.plaf.synth.SynthPainter;
import org.jackhuang.hellominecraft.lookandfeel.comp.ConstomButton;
import org.jackhuang.hellominecraft.util.ui.GraphicsUtils;

/**
 * Button painter based on the Nimbus style painter by Jasper Potts.
 */
public class ButtonPainter extends SynthPainter {

    private static final Color NORMAL = GraphicsUtils.getWebColor("D5D5D5");
    private static final Color HOVER = GraphicsUtils.getWebColor("A9A9A9");
    private static final Color ACTIVE = GraphicsUtils.getWebColor("222222");
    private static final Color DISABLED_OUTLINE = GraphicsUtils.getWebColor("C9CCD2");
    private static final Color DISABLED_FILL = GraphicsUtils.getWebColor("E3EFE9");

    @Override
    public void paintButtonBackground(SynthContext context, Graphics g, int x, int y, int w, int h) {
        int state = context.getComponentState();
        if ((state & SynthConstants.DISABLED) != 0)
            return;

        boolean pressed = (state & SynthConstants.PRESSED) != 0;
        if (context.getComponent() instanceof ConstomButton) {
            ConstomButton button = (ConstomButton) context.getComponent();
            Color outline = pressed ? button.activeFg : interpolate(button.normalFg, button.prelightFg, button.drawPercent);
            Color fill = pressed ? button.activeFg : interpolate(button.normalBg, button.prelightBg, button.drawPercent);
            if (button.radix > 0) {
                Graphics2D rounded = (Graphics2D) g.create();
                try {
                    rounded.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    RoundRectangle2D shape = new RoundRectangle2D.Float(x, y, w, h, button.radix, button.radix);
                    rounded.setColor(outline);
                    rounded.draw(shape);
                    rounded.setColor(fill);
                    rounded.fill(shape);
                } finally {
                    rounded.dispose();
                }
            } else {
                paintRectangle(g, x, y, w, h, outline, fill);
            }
        } else {
            Color color = pressed ? ACTIVE : normalColor(state);
            paintRectangle(g, x, y, w, h, color, color);
        }
    }

    @Override
    public void paintToggleButtonBackground(SynthContext context, Graphics g, int x, int y, int w, int h) {
        int state = context.getComponentState();
        if ((state & (SynthConstants.PRESSED | SynthConstants.SELECTED)) != 0)
            paintRectangle(g, x, y, w, h, ACTIVE, ACTIVE);
        else if ((state & SynthConstants.DISABLED) != 0)
            paintRectangle(g, x, y, w, h, DISABLED_OUTLINE, DISABLED_FILL);
        else {
            Color color = normalColor(state);
            paintRectangle(g, x, y, w, h, color, color);
        }
    }

    private static Color normalColor(int state) {
        return (state & SynthConstants.MOUSE_OVER) != 0 ? HOVER : NORMAL;
    }

    private static Color interpolate(Color start, Color end, int percent) {
        if (percent == 0)
            return start;
        if (percent == 100)
            return end;
        return GraphicsUtils.getMidWebColor(start, end, percent);
    }

    private static void paintRectangle(Graphics g, int x, int y, int w, int h, Color outline, Color fill) {
        Color previous = g.getColor();
        g.setColor(outline);
        g.drawRect(x, y, w, h);
        g.setColor(fill);
        g.fillRect(x, y, w, h);
        g.setColor(previous);
    }
}
