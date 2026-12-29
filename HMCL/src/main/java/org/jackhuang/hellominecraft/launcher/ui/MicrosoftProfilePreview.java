package org.jackhuang.hellominecraft.launcher.ui;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import javax.swing.ImageIcon;
import org.jackhuang.hellominecraft.util.C;

// Display only. The authenticator still verifies the session before the game can start.
final class MicrosoftProfilePreview {
    final String name;
    final String skinUrl;
    private final int[] pixels;

    MicrosoftProfilePreview(String name, String skinUrl, ImageIcon icon) {
        this.name = name;
        this.skinUrl = skinUrl;
        if (icon == null) {
            pixels = null;
        } else {
            BufferedImage face = (BufferedImage) icon.getImage();
            pixels = face.getRGB(0, 0, face.getWidth(), face.getHeight(), null, 0, face.getWidth());
        }
    }

    ImageIcon avatar(int size) {
        if (pixels == null || pixels.length == 0)
            return null;
        int side = (int) Math.sqrt(pixels.length);
        if (side * side != pixels.length)
            return null;
        BufferedImage face = new BufferedImage(side, side, BufferedImage.TYPE_INT_ARGB);
        face.setRGB(0, 0, side, side, pixels, 0, side);
        if (side == size)
            return new ImageIcon(face);

        // Keep older cached faces visible while the saved account is being restored.
        BufferedImage scaled = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D graphics = scaled.createGraphics();
        try {
            graphics.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                java.awt.RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            graphics.drawImage(face, 0, 0, size, size, null);
        } finally {
            graphics.dispose();
        }
        return new ImageIcon(scaled);
    }

    static MicrosoftProfilePreview read(Path path) {
        try {
            if (!Files.isRegularFile(path) || Files.size(path) > 65536)
                return null;
            String json = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
            MicrosoftProfilePreview preview = C.GSON.fromJson(json, MicrosoftProfilePreview.class);
            return preview != null && preview.name != null && preview.name.matches("[A-Za-z0-9_]{1,16}")
                ? preview : null;
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    void save(Path path) {
        try {
            Path pending = Files.createTempFile(path.getParent(), "preview-", ".tmp");
            try {
                Files.write(pending, C.GSON.toJson(this).getBytes(StandardCharsets.UTF_8));
                Files.move(pending, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(pending);
            }
        } catch (IOException ignored) {
            // Losing a preview must not interrupt sign-in.
        }
    }
}
