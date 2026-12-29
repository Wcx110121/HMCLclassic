package org.jackhuang.hellominecraft.launcher.ui;

import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import javax.swing.Icon;

final class LogoutIcon implements Icon {
    private final Path2D path = new Path2D.Double();

    LogoutIcon() {
        // PCL1CE, Pages/formHomeRight.xaml, btnMojangLogout.
        path.moveTo(51.0071, 19.0027);
        path.lineTo(51.0071, 27.0038);
        path.lineTo(48.0067, 27.0038);
        path.lineTo(48.0067, 22.0031);
        path.lineTo(25.0035, 22.0031);
        path.lineTo(25.0035, 54.0075);
        path.lineTo(48.0067, 54.0075);
        path.lineTo(48.0067, 49.0068);
        path.lineTo(51.0071, 49.0068);
        path.lineTo(51.0071, 57.008);
        path.lineTo(22.1698, 57.008);
        path.lineTo(22.0031, 19.0027);
        path.closePath();
        path.moveTo(30.0042, 35.0049);
        path.lineTo(45.2563, 35.0049);
        path.lineTo(37.005, 28.0039);
        path.lineTo(47.0066, 28.0039);
        path.lineTo(58.5082, 38.0053);
        path.lineTo(47.0066, 48.0067);
        path.lineTo(37.005, 48.0067);
        path.lineTo(45.2563, 41.0057);
        path.lineTo(30.0042, 41.0057);
        path.closePath();
        Rectangle2D bounds = path.getBounds2D();
        java.awt.geom.AffineTransform transform = java.awt.geom.AffineTransform.getScaleInstance(
            getIconWidth() / bounds.getWidth(), getIconHeight() / bounds.getHeight());
        transform.translate(-bounds.getX(), -bounds.getY());
        path.transform(transform);
    }

    @Override public int getIconWidth() { return 14; }
    @Override public int getIconHeight() { return 15; }

    @Override
    public void paintIcon(Component component, Graphics graphics, int x, int y) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.translate(x, y);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.fill(path);
        } finally {
            g.dispose();
        }
    }
}
