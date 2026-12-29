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

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.event.WindowEvent;
import java.awt.event.WindowListener;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.jackhuang.hellominecraft.util.C;
import org.jackhuang.hellominecraft.util.logging.HMCLog;
import org.jackhuang.hellominecraft.launcher.Main;
import org.jackhuang.hellominecraft.launcher.setting.Settings;
import org.jackhuang.hellominecraft.launcher.core.auth.IAuthenticator;
import org.jackhuang.hellominecraft.util.ui.GraphicsUtils;
import org.jackhuang.hellominecraft.lookandfeel.Theme;
import org.jackhuang.hellominecraft.util.MessageBox;
import org.jackhuang.hellominecraft.util.StrUtils;
import org.jackhuang.hellominecraft.util.ui.DropShadowBorder;
import org.jackhuang.hellominecraft.util.ui.TintablePanel;
import org.jackhuang.hellominecraft.util.ui.BasicColors;
import org.jackhuang.hellominecraft.util.ui.SwingUtils;
import org.jackhuang.hellominecraft.util.system.OS;

/**
 *
 * @author huangyuhui
 */
public final class MainFrame extends DraggableFrame {

    public static final MainFrame INSTANCE = new MainFrame();

    final MainPagePanel mainPage = new MainPagePanel();
    TintablePanel centralPanel;
    JPanel header, infoSwap, realPanel;
    CardLayout infoLayout;
    JLabel backgroundLabel, windowTitle;
    private javax.swing.JWindow shadow;
    String defaultTitle;

    private int tempW, tempH;

    void setContentSize(int w, int h) {
        setSize(w, h);
        tempW = w;
        tempH = h;
    }

    MainFrame() {
        setUndecorated(true);
        defaultTitle = Main.makeTitle();
        setContentSize(802, 511);
        setDefaultCloseOperation(3);
        setTitle(Main.makeTitle());
        initComponents();
        loadBackground();

        if (MainFrame.this.isUndecorated())
            setResizable(false);

        this.addWindowListener(new WindowListener() {
            @Override
            public void windowOpened(WindowEvent e) {
            }

            @Override
            public void windowClosing(WindowEvent e) {
                closing();
            }

            @Override
            public void windowClosed(WindowEvent e) {
            }

            @Override
            public void windowIconified(WindowEvent e) {
            }

            @Override
            public void windowDeiconified(WindowEvent e) {
            }

            @Override
            public void windowActivated(WindowEvent e) {
                if (!MainFrame.this.isUndecorated()) {
                    int w = tempW + getWidth() - getContentPane().getWidth(), h = tempH + getHeight() - getContentPane().getHeight();
                    setSize(w, h);
                    setResizable(false);
                    setLocationRelativeTo(null);
                }
            }

            @Override
            public void windowDeactivated(WindowEvent e) {
            }
        });

        addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentShown(java.awt.event.ComponentEvent e) { syncShadow(); }
            @Override public void componentMoved(java.awt.event.ComponentEvent e) { syncShadow(); }
            @Override public void componentResized(java.awt.event.ComponentEvent e) { syncShadow(); }
            @Override public void componentHidden(java.awt.event.ComponentEvent e) { syncShadow(); }
        });
        addWindowStateListener(e -> syncShadow());
        ((JPanel) getContentPane()).setOpaque(true);
        setLocationRelativeTo(null);

        Settings.getInstance().themeChangedEvent.register(this::reloadColor);

        SwingUtilities.invokeLater(() -> selectTab("main"));
    }

    // Keep the main frame opaque. Windows may resize translucent surfaces on HiDPI displays.
    void syncShadow() {
        if (!isShowing() || (getExtendedState() & ICONIFIED) != 0 || !Settings.getInstance().isEnableShadow()) {
            if (shadow != null) {
                shadow.dispose();
                shadow = null;
            }
            return;
        }
        try {
            if (shadow == null) {
                shadow = new javax.swing.JWindow(this);
                shadow.setFocusableWindowState(false);
                shadow.setAutoRequestFocus(false);
                shadow.setBackground(new Color(0, 0, 0, 0));
                JPanel surface = new JPanel();
                surface.setOpaque(false);
                surface.setBorder(new DropShadowBorder(borderColor, 4));
                shadow.setContentPane(surface);
            }
            int margin = shadow.getContentPane().getInsets().left;
            java.awt.Rectangle bounds = getBounds();
            bounds.grow(margin, margin);
            if (!bounds.equals(shadow.getBounds())) {
                shadow.setBounds(bounds);
                java.awt.geom.Area ring = new java.awt.geom.Area(new java.awt.Rectangle(bounds.getSize()));
                ring.subtract(new java.awt.geom.Area(new java.awt.Rectangle(margin, margin, getWidth(), getHeight())));
                shadow.setShape(ring);
            }
            if (!shadow.isVisible())
                shadow.setVisible(true);
        } catch (UnsupportedOperationException | java.awt.IllegalComponentStateException | IllegalArgumentException ex) {
            HMCLog.warn("Window shadows unavailable", ex);
            Settings.getInstance().setEnableShadow(false);
            syncShadow();
        }
    }

    private void initComponents() {
        initBorderColor(Settings.getInstance().getTheme());

        realPanel = new JPanel();
        realPanel.setLayout(null);

        header = new JPanel();
        header.setBounds(0, 0, 800, 30);
        realPanel.add(header);
        header.setOpaque(true);
        header.setLayout(new BoxLayout(header, BoxLayout.LINE_AXIS));
        header.setBorder(BorderFactory.createEmptyBorder(0, 2, 0, 5));
        header.setBackground(borderColor);
        header.setForeground(BasicColors.COLOR_WHITE_TEXT);

        ImageIcon headerIcon = Main.getIcon("icon.png");
        this.setIconImage(headerIcon.getImage());
        headerIcon = SwingUtils.scaleImage(headerIcon, 16, 16);
        JLabel headerLabel = new JLabel(headerIcon);
        headerLabel.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 0));
        header.add(headerLabel);

        header.add(Box.createRigidArea(new Dimension(8, 0)));

        initializeTab(mainPage, "main");
        initializeTab(new GameSettingsPanel(this), "game");
        initializeTab(new LauncherSettingsPanel(), "launcher");

        header.add(Box.createHorizontalGlue());

        JPanel rightHeaderPanel = new JPanel();
        rightHeaderPanel.setOpaque(false);
        rightHeaderPanel.setLayout(new BoxLayout(rightHeaderPanel, BoxLayout.PAGE_AXIS));
        rightHeaderPanel.setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 0));

        JPanel windowGadgetPanel = new JPanel();
        windowGadgetPanel.setOpaque(false);
        windowGadgetPanel.setLayout(new BoxLayout(windowGadgetPanel, BoxLayout.LINE_AXIS));
        windowGadgetPanel.setAlignmentX(1.0F);

        ImageIcon minimizeIcon = Main.getIcon("minimize.png");
        JButton minimizeButton = new JButton(minimizeIcon);
        minimizeButton.setBorder(BorderFactory.createEmptyBorder());
        minimizeButton.setContentAreaFilled(false);
        minimizeButton.setCursor(new Cursor(12));
        minimizeButton.setFocusable(false);
        minimizeButton.addActionListener((e) -> MainFrame.this.minimizeWindow());
        windowGadgetPanel.add(minimizeButton);

        ImageIcon closeIcon = Main.getIcon("close.png");
        JButton closeButton = new JButton(closeIcon);
        closeButton.setBorder(BorderFactory.createEmptyBorder());
        closeButton.setContentAreaFilled(false);
        closeButton.addActionListener((e) -> MainFrame.this.closeWindow());
        closeButton.setCursor(new Cursor(12));
        closeButton.setFocusable(false);
        windowGadgetPanel.add(closeButton);
        rightHeaderPanel.add(windowGadgetPanel);

        windowTitle = new JLabel(defaultTitle);
        windowTitle.setForeground(BasicColors.COLOR_WHITE_TEXT);
        header.add(windowTitle);
        header.add(Box.createHorizontalGlue());
        header.add(rightHeaderPanel);

        this.centralPanel = new TintablePanel();
        this.centralPanel.setTintColor(BasicColors.COLOR_CENTRAL_BACK);
        realPanel.add(this.centralPanel);
        JPanel truePanel = new JPanel();
        truePanel.setLayout(new BorderLayout());

        this.infoSwap = new JPanel();
        this.infoLayout = new CardLayout();
        this.infoSwap.setLayout(infoLayout);
        this.infoSwap.setOpaque(false);

        tabWrapper = new JPanel[tabHeader.size()];
        for (int i = 0; i < tabHeader.size(); i++) {
            tabWrapper[i] = new JPanel();
            tabWrapper[i].setLayout(new GridLayout());
            infoSwap.add(tabWrapper[i], tabHeader.get(i).getActionCommand());
        }

        truePanel.add(this.infoSwap, "Center");
        centralPanel.setLayout(null);
        centralPanel.add(truePanel);
        truePanel.setBounds(0, 0, 800, 480);
        centralPanel.setBounds(0, 30, 800, 480);

        setLayout(null);
        realPanel.setBounds(1, 0, 800, 510);
        add(realPanel);
    }

    private final ActionListener tabListener = e -> MainFrame.this.selectTab(e.getActionCommand());

    private void initializeTab(AnimatedPanel inst, String cmd) {
        HeaderTab tab = new HeaderTab(C.i18n("launcher.title." + cmd));
        tab.setActionCommand(cmd);
        tab.setForeground(BasicColors.COLOR_WHITE_TEXT);
        tab.setBackground(borderColorDarker);
        tab.setLayout(null);
        tab.addActionListener(tabListener);
        header.add(tab);
        tabHeader.add(tab);
        tabContent.add(inst);
    }

    private final List<HeaderTab> tabHeader = new ArrayList<>();
    private JPanel tabWrapper[];
    private final List<AnimatedPanel> tabContent = new ArrayList<>();

    public void selectTab(String tabName) {
        int chosen = -1;
        AnimatedPanel onCreate = null, onSelect = null;
        for (int i = 0; i < tabHeader.size(); i++)
            if (tabName.equalsIgnoreCase(tabHeader.get(i).getActionCommand())) {
                if (!tabContent.get(i).isCreated()) {
                    onCreate = tabContent.get(i);
                    tabWrapper[i].add(tabContent.get(i));
                } else if (tabContent.get(i).isSelected())
                    continue;
                chosen = i;
                break;
            }
        if (chosen != -1) {
            int previous = -1;
            for (int i = 0; i < tabHeader.size(); i++)
                if (i != chosen && tabContent.get(i) != null && tabContent.get(i).isSelected()) {
                    previous = i;
                    tabContent.get(i).onLeave();
                }
            for (int i = 0; i < tabHeader.size(); i++)
                if (i == chosen) {
                    for (int j = 0; j < tabHeader.size(); j++)
                        if (j != i)
                            tabHeader.get(j).setIsActive(false);
                    tabHeader.get(i).setIsActive(true);
                    onSelect = tabContent.get(i);
                }

            this.infoLayout.show(this.infoSwap, tabName);
            if (onCreate != null)
                onCreate.onCreate();
            if (onSelect != null)
                onSelect.onSelect(previous < 0 ? 0 : chosen - previous);
        }
    }

    protected void closing() {
        for (int i = 0; i < tabHeader.size(); i++)
            if (tabContent.get(i) != null && tabContent.get(i).isSelected())
                tabContent.get(i).onLeave();
    }

    protected void closeWindow() {
        closing();
        System.exit(0);
    }

    protected void minimizeWindow() {
        setState(1);
    }

    ImageIcon background;

    public void loadBackground() {
        background = SwingUtils.searchBackgroundImage(Main.getIcon(Settings.getInstance().getTheme().settings.get("Customized.MainFrame.background_image")), Settings.getInstance().getBgpath(), 800, 480);
        if (background != null)
            if (backgroundLabel == null) {
                backgroundLabel = new JLabel(background);
                backgroundLabel.setBounds(0, 0, 800, 480);
                centralPanel.add(backgroundLabel, -1);
            } else
                backgroundLabel.setIcon(background);
        else
            HMCLog.warn("No background image here! The background will be empty!");
    }

    public JPanel getTitleBar() {
        return header;
    }

    boolean isShowedMessage = false;

    public void closeMessage() {
        if (isShowedMessage) {
            isShowedMessage = false;
            windowTitle.setText(defaultTitle);
            windowTitle.setForeground(Settings.UPDATE_CHECKER.OUT_DATED ? Color.red : Color.white);
        }
    }

    public void showMessage(String message) {
        isShowedMessage = true;
        windowTitle.setText(message);
        windowTitle.setForeground(Color.white);
    }

    public static void showMainFrame() {
        IAuthenticator l = Settings.getInstance().getAuthenticator();
        if (l instanceof org.jackhuang.hellominecraft.launcher.core.auth.MicrosoftAuthenticator) {
            if (!l.isLoggedIn() && !((org.jackhuang.hellominecraft.launcher.core.auth.MicrosoftAuthenticator) l).hasSavedSession())
                INSTANCE.showMessage(C.i18n("login.microsoft_prompt"));
        } else if (StrUtils.isBlank(l.getUserName()))
            SwingUtilities.invokeLater(() -> MainFrame.INSTANCE.showMessage(C.i18n("ui.message.first_load")));
        if (l.hasPassword() && !l.isLoggedIn())
            SwingUtilities.invokeLater(() -> MainFrame.INSTANCE.showMessage(C.i18n("ui.message.enter_password")));
        INSTANCE.setVisible(true);
        if (OS.os() == OS.LINUX) {
            // Work around OpenJDK X11/Gnome not sending ConfigureNotify for undecorated frames,
            // which leaves the content unpainted (all gray) until the size changes.
            SwingUtilities.invokeLater(() -> {
                INSTANCE.setSize(INSTANCE.getWidth() + 1, INSTANCE.getHeight());
                INSTANCE.setSize(INSTANCE.getWidth() - 1, INSTANCE.getHeight());
                INSTANCE.validate();
                INSTANCE.repaint();
            });
        }
    }

    Color borderColor;
    Color borderColorDarker;

    private void initBorderColor(Theme t) {
        borderColor = GraphicsUtils.getWebColor(t.settings.get("Customized.MainFrame.background"));
        borderColorDarker = GraphicsUtils.getWebColor(t.settings.get("Customized.MainFrame.selected_background"));
        getContentPane().setBackground(borderColor);
    }

    public void reloadColor(Theme t) {
        initBorderColor(t);
        if (shadow != null) {
            ((DropShadowBorder) ((JPanel) shadow.getContentPane()).getBorder()).setColor(borderColor);
            shadow.repaint();
        }
        header.setBackground(borderColor);
        for (HeaderTab tab : tabHeader)
            tab.setBackground(borderColorDarker);
        repaint();
    }

    public void invokeUpdate() {
        defaultTitle = Main.makeTitle() + C.i18n("update.found");
        windowTitle.addMouseListener(MouseListenerImpl.INSTANCE);
        if (!isShowedMessage) {
            windowTitle.setText(defaultTitle);
            windowTitle.setForeground(Color.red);
        }
    }

    private static class MouseListenerImpl implements MouseListener {

        public static final MouseListenerImpl INSTANCE = new MouseListenerImpl();

        @Override
        public void mouseClicked(MouseEvent e) {
            Settings.UPDATE_CHECKER.checkOutdate();
        }

        @Override
        public void mousePressed(MouseEvent e) {
        }

        @Override
        public void mouseReleased(MouseEvent e) {
        }

        @Override
        public void mouseEntered(MouseEvent e) {
        }

        @Override
        public void mouseExited(MouseEvent e) {
        }
    }

    public void failed(String s) {
        if (s != null)
            MessageBox.Show(s);
        closeMessage();
    }

    LaunchingUIDaemon daemon = new LaunchingUIDaemon();

    final HashMap<String, Runnable> actions = new HashMap<>();

    void invokeAction(String name) {
        if (actions.containsKey(name))
            actions.get(name).run();
    }
}
