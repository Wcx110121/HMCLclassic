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

import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.event.ItemEvent;
import java.awt.event.KeyEvent;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;
import org.jackhuang.hellominecraft.util.C;
import org.jackhuang.hellominecraft.launcher.core.auth.IAuthenticator;
import org.jackhuang.hellominecraft.launcher.setting.Profile;
import org.jackhuang.hellominecraft.util.MessageBox;
import org.jackhuang.hellominecraft.util.StrUtils;
import org.jackhuang.hellominecraft.launcher.core.version.MinecraftVersion;
import org.jackhuang.hellominecraft.launcher.setting.Settings;
import org.jackhuang.hellominecraft.launcher.core.mod.ModpackManager;
import org.jackhuang.hellominecraft.launcher.core.service.IMinecraftService;
import org.jackhuang.hellominecraft.launcher.ui.modpack.ModpackWizard;
import org.jackhuang.hellominecraft.launcher.util.HMCLMinecraftService;
import org.jackhuang.hellominecraft.util.ui.GraphicsUtils;
import org.jackhuang.hellominecraft.util.Event;
import org.jackhuang.hellominecraft.lookandfeel.comp.ConstomButton;
import org.jackhuang.hellominecraft.util.func.Consumer;
import org.jackhuang.hellominecraft.util.system.FileUtils;
import org.jackhuang.hellominecraft.util.tasks.TaskWindow;
import org.jackhuang.hellominecraft.util.ui.SwingUtils;
import org.jackhuang.hellominecraft.util.ui.wizard.api.WizardDisplayer;

/**
 *
 * @author huangyuhui
 */
public class MainPagePanel extends AnimatedPanel {

    /**
     * Creates new form MainPagePanel
     */
    public MainPagePanel() {
    }

    void initGui() {
        initComponents();
        microsoftButton = new ConstomButton();
        microsoftButton.setName("microsoftSignInButton");
        microsoftButton.setText(C.i18n("login.microsoft_sign_in"));
        microsoftButton.setFont(microsoftButton.getFont().deriveFont(java.awt.Font.BOLD, 13.0F));
        microsoftButton.normalBg = new Color(0x0964A8);
        microsoftButton.normalFg = new Color(0x07568F);
        microsoftButton.prelightBg = new Color(0x0A5692);
        microsoftButton.prelightFg = new Color(0x074779);
        microsoftButton.activeBg = microsoftButton.activeFg = new Color(0x063B66);
        microsoftButton.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        microsoftButton.addActionListener(e -> signInWithMicrosoft());
        pnlPassword.add(microsoftButton, "microsoft");
        javax.swing.JPanel purchase = new javax.swing.JPanel(new java.awt.BorderLayout());
        purchase.setOpaque(false);
        javax.swing.JTextArea purchaseNote = new javax.swing.JTextArea(C.i18n("login.offline_support"));
        purchaseNote.setForeground(new Color(0x9F2222));
        purchaseNote.setEditable(false);
        purchaseNote.setFocusable(false);
        purchaseNote.setOpaque(false);
        purchaseNote.setLineWrap(true);
        purchaseNote.setWrapStyleWord(false);
        purchaseNote.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 3, 0, 3));
        purchase.add(purchaseNote, java.awt.BorderLayout.CENTER);
        ConstomButton buy = new ConstomButton();
        buy.setText(C.i18n("login.buy_minecraft"));
        buy.setPreferredSize(new Dimension(0, 30));
        buy.addActionListener(e -> SwingUtils.openLink("https://www.minecraft.net/store/minecraft-java-bedrock-edition-pc"));
        purchase.add(buy, java.awt.BorderLayout.SOUTH);
        pnlPassword.add(purchase, "offline");
        jPanel3.setLayout(new java.awt.BorderLayout(6, 0));
        jPanel3.setOpaque(false);
        avatar = new javax.swing.JLabel("", javax.swing.SwingConstants.CENTER);
        avatar.setPreferredSize(new Dimension(58, 58));
        avatar.setOpaque(true);
        avatar.setBackground(new Color(0xE1E4E8));
        jPanel3.add(avatar, java.awt.BorderLayout.WEST);
        jPanel3.add(btnLogout, java.awt.BorderLayout.CENTER);
        updateLogoutTheme(Settings.getInstance().getTheme());
        Settings.getInstance().themeChangedEvent.register(this::updateLogoutTheme);

        pnlButtons = new javax.swing.JPanel();
        pnlButtons.setLayout(null);

        int w = 150, h = 50;
        btnRun = new ConstomButton();
        btnRun.setBounds(0, 0, w, h);
        pnlButtons.add(btnRun);

        btnRun.setText(C.i18n("ui.button.run"));
        btnRun.setFont(btnRun.getFont().deriveFont(15.0F));
        btnRun.addActionListener(e -> {
            IAuthenticator auth = Settings.getInstance().getAuthenticator();
            if ("microsoft".equals(auth.id()) && !auth.isLoggedIn())
                microsoftButton.doClick();
            else
                MainFrame.INSTANCE.daemon.runGame(Settings.getLastProfile());
        });

        this.add(pnlButtons);
        pnlButtons.setBounds(0, 0, w, h);

        this.setSize(new Dimension(DEFAULT_WIDTH, DEFAULT_HEIGHT));
        this.pnlButtons.setLocation(DEFAULT_WIDTH - pnlButtons.getWidth() - 25, DEFAULT_HEIGHT - pnlButtons.getHeight() - 25);
        pnlMore.setBounds(0, 0, pnlMore.getWidth(), DEFAULT_HEIGHT);
        pnlMore.setBackground(GraphicsUtils.getWebColorWithAlpha("FFFFFF7F"));

        Settings.getInstance().authChangedEvent.register(onAuthChanged);
        Settings.profileLoadingEvent.register(onLoadingProfiles);
        Settings.profileChangedEvent.register(onSelectedProfilesChanged);

        MainFrame.INSTANCE.daemon.customizedSuccessEvent = this::prepareAuths;

        prepareAuths();
        IAuthenticator selected = Settings.getInstance().getAuthenticator();
        if (selected instanceof org.jackhuang.hellominecraft.launcher.core.auth.MicrosoftAuthenticator)
            restoreMicrosoftSession((org.jackhuang.hellominecraft.launcher.core.auth.MicrosoftAuthenticator) selected);
    }

    private void restoreMicrosoftSession(org.jackhuang.hellominecraft.launcher.core.auth.MicrosoftAuthenticator auth) {
        if (!auth.hasSavedSession())
            return;
        microsoftButton.setEnabled(false);
        new javax.swing.SwingWorker<Boolean, Void>() {
            @Override
            protected Boolean doInBackground() throws Exception {
                return auth.restore();
            }

            @Override
            protected void done() {
                microsoftButton.setEnabled(true);
                try {
                    if (get()) {
                        prepareAuths();
                        MainFrame.INSTANCE.closeMessage();
                        if (auth.getStorageNotice() != null)
                            MainFrame.INSTANCE.showMessage(auth.getStorageNotice());
                    }
                } catch (Exception error) {
                    if (Settings.getInstance().getAuthenticator() == auth)
                        MainFrame.INSTANCE.showMessage(C.i18n("login.microsoft_restore_failed"));
                }
            }
        }.execute();
    }

    private JPanel createProfilePanel() {
        return new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                g.setColor(getBackground());
                g.fillRect(0, 0, getWidth(), getHeight());
                super.paintComponent(g);
            }
        };
    }

    /**
     * This method is called from within the constructor to initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is always
     * regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        pnlMore = createProfilePanel();
        txtPlayerName = new javax.swing.JTextField();
        jLabel7 = new javax.swing.JLabel();
        cboLoginMode = new javax.swing.JComboBox();
        lblUserName = new javax.swing.JLabel();
        jLabel10 = new javax.swing.JLabel();
        cboProfiles = new javax.swing.JComboBox();
        lblVersion = new javax.swing.JLabel();
        cboVersions = new javax.swing.JComboBox();
        pnlPassword = new javax.swing.JPanel();
        jPanel1 = new javax.swing.JPanel();
        jLabel9 = new javax.swing.JLabel();
        txtPassword = new javax.swing.JPasswordField();
        jPanel3 = new javax.swing.JPanel();
        btnLogout = new ConstomButton();
        btnImportModpack = new javax.swing.JButton();
        btnExportModpack = new javax.swing.JButton();

        setLayout(null);

        pnlMore.setBackground(new java.awt.Color(204, 204, 204));
        pnlMore.setOpaque(false);

        txtPlayerName.addFocusListener(new java.awt.event.FocusAdapter() {
            public void focusGained(java.awt.event.FocusEvent evt) {
                txtPlayerNameFocusGained(evt);
            }
            public void focusLost(java.awt.event.FocusEvent evt) {
                txtPlayerNameFocusLost(evt);
            }
        });
        txtPlayerName.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                txtPlayerNameKeyPressed(evt);
            }
        });

        jLabel7.setText(C.i18n("login.type")); // NOI18N

        cboLoginMode.addItemListener(new java.awt.event.ItemListener() {
            public void itemStateChanged(java.awt.event.ItemEvent evt) {
                cboLoginModeItemStateChanged(evt);
            }
        });

        lblUserName.setText(C.i18n("login.username")); // NOI18N

        jLabel10.setText(C.i18n("ui.label.profile")); // NOI18N

        cboProfiles.addItemListener(new java.awt.event.ItemListener() {
            public void itemStateChanged(java.awt.event.ItemEvent evt) {
                cboProfilesItemStateChanged(evt);
            }
        });

        lblVersion.setText(C.i18n("ui.label.version")); // NOI18N
        lblVersion.setToolTipText(C.i18n("ui.label.version")); // NOI18N

        cboVersions.addItemListener(new java.awt.event.ItemListener() {
            public void itemStateChanged(java.awt.event.ItemEvent evt) {
                cboVersionsItemStateChanged(evt);
            }
        });

        pnlPassword.setLayout(new java.awt.CardLayout());

        jLabel9.setText(C.i18n("ui.label.password")); // NOI18N

        txtPassword.addCaretListener(new javax.swing.event.CaretListener() {
            public void caretUpdate(javax.swing.event.CaretEvent evt) {
                txtPasswordCaretUpdate(evt);
            }
        });
        txtPassword.addFocusListener(new java.awt.event.FocusAdapter() {
            public void focusGained(java.awt.event.FocusEvent evt) {
                txtPasswordFocusGained(evt);
            }
        });
        txtPassword.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                txtPasswordActionPerformed(evt);
            }
        });
        txtPassword.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                txtPasswordKeyPressed(evt);
            }
        });

        javax.swing.GroupLayout jPanel1Layout = new javax.swing.GroupLayout(jPanel1);
        jPanel1.setLayout(jPanel1Layout);
        jPanel1Layout.setHorizontalGroup(
            jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel1Layout.createSequentialGroup()
                .addComponent(jLabel9)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(txtPassword))
        );
        jPanel1Layout.setVerticalGroup(
            jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, jPanel1Layout.createSequentialGroup()
                .addGap(0, 0, Short.MAX_VALUE)
                .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jLabel9, javax.swing.GroupLayout.PREFERRED_SIZE, 22, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(txtPassword, javax.swing.GroupLayout.PREFERRED_SIZE, 26, javax.swing.GroupLayout.PREFERRED_SIZE)))
        );

        pnlPassword.add(jPanel1, "card2");

        btnLogout.setText(C.i18n("ui.button.logout")); // NOI18N
        btnLogout.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnLogoutActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout jPanel3Layout = new javax.swing.GroupLayout(jPanel3);
        jPanel3.setLayout(jPanel3Layout);
        jPanel3Layout.setHorizontalGroup(
            jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(btnLogout, javax.swing.GroupLayout.DEFAULT_SIZE, 170, Short.MAX_VALUE)
        );
        jPanel3Layout.setVerticalGroup(
            jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(btnLogout, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
        );

        pnlPassword.add(jPanel3, "card3");

        btnImportModpack.setText(C.i18n("modpack.task.install")); // NOI18N
        btnImportModpack.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnImportModpackActionPerformed(evt);
            }
        });

        btnExportModpack.setText(C.i18n("modpack.task.save")); // NOI18N
        btnExportModpack.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnExportModpackActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout pnlMoreLayout = new javax.swing.GroupLayout(pnlMore);
        pnlMore.setLayout(pnlMoreLayout);
        pnlMoreLayout.setHorizontalGroup(
            pnlMoreLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(pnlMoreLayout.createSequentialGroup()
                .addContainerGap()
                .addGroup(pnlMoreLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(pnlPassword, javax.swing.GroupLayout.Alignment.TRAILING, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addGroup(pnlMoreLayout.createSequentialGroup()
                        .addGroup(pnlMoreLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(jLabel10, javax.swing.GroupLayout.Alignment.TRAILING)
                            .addComponent(lblVersion, javax.swing.GroupLayout.Alignment.TRAILING))
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addGroup(pnlMoreLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(cboProfiles, 0, 128, Short.MAX_VALUE)
                            .addComponent(cboVersions, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)))
                    .addGroup(pnlMoreLayout.createSequentialGroup()
                        .addGroup(pnlMoreLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(lblUserName)
                            .addComponent(jLabel7))
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addGroup(pnlMoreLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(cboLoginMode, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                            .addComponent(txtPlayerName)))
                    .addComponent(btnExportModpack, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(btnImportModpack, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                .addContainerGap())
        );
        pnlMoreLayout.setVerticalGroup(
            pnlMoreLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, pnlMoreLayout.createSequentialGroup()
                .addContainerGap()
                .addGroup(pnlMoreLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jLabel10)
                    .addComponent(cboProfiles, javax.swing.GroupLayout.PREFERRED_SIZE, 26, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(pnlMoreLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(cboVersions, javax.swing.GroupLayout.PREFERRED_SIZE, 26, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(lblVersion))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(pnlMoreLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jLabel7)
                    .addComponent(cboLoginMode, javax.swing.GroupLayout.PREFERRED_SIZE, 26, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(pnlMoreLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(lblUserName)
                    .addComponent(txtPlayerName, javax.swing.GroupLayout.PREFERRED_SIZE, 26, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(pnlPassword, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, 248, Short.MAX_VALUE)
                .addComponent(btnImportModpack)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(btnExportModpack)
                .addContainerGap())
        );

        add(pnlMore);
        pnlMore.setBounds(0, 0, 190, 480);
    }// </editor-fold>//GEN-END:initComponents

    private void txtPlayerNameFocusGained(java.awt.event.FocusEvent evt) {//GEN-FIRST:event_txtPlayerNameFocusGained
        MainFrame.INSTANCE.closeMessage();
    }//GEN-LAST:event_txtPlayerNameFocusGained

    private void txtPlayerNameFocusLost(java.awt.event.FocusEvent evt) {//GEN-FIRST:event_txtPlayerNameFocusLost
        IAuthenticator l = Settings.getInstance().getAuthenticator();
        if ("offline".equals(l.id()))
            l.setUserName(txtPlayerName.getText());
    }//GEN-LAST:event_txtPlayerNameFocusLost

    private void cboLoginModeItemStateChanged(java.awt.event.ItemEvent evt) {//GEN-FIRST:event_cboLoginModeItemStateChanged
        if (evt.getStateChange() != ItemEvent.SELECTED)
            return;
        if (preparingAuth)
            return;
        int selected = cboLoginMode.getSelectedIndex();
        if (selected >= 0)
            Settings.getInstance().setLoginType(loginIndices.get(selected));
    }//GEN-LAST:event_cboLoginModeItemStateChanged

    private void cboProfilesItemStateChanged(java.awt.event.ItemEvent evt) {//GEN-FIRST:event_cboProfilesItemStateChanged
        if (!isLoading && cboProfiles.getSelectedIndex() != -1 && !StrUtils.isBlank((String) cboProfiles.getSelectedItem()))
            Settings.getInstance().setLast((String) cboProfiles.getSelectedItem());
    }//GEN-LAST:event_cboProfilesItemStateChanged

    private void cboVersionsItemStateChanged(java.awt.event.ItemEvent evt) {//GEN-FIRST:event_cboVersionsItemStateChanged
        if (isLoading || evt.getStateChange() != ItemEvent.SELECTED || cboVersions.getSelectedIndex() < 0 || StrUtils.isBlank((String) cboVersions.getSelectedItem()))
            return;
        String mcv = (String) cboVersions.getSelectedItem();
        Settings.getLastProfile().setSelectedMinecraftVersion(mcv);
    }//GEN-LAST:event_cboVersionsItemStateChanged

    private void txtPasswordFocusGained(java.awt.event.FocusEvent evt) {//GEN-FIRST:event_txtPasswordFocusGained
        MainFrame.INSTANCE.closeMessage();
    }//GEN-LAST:event_txtPasswordFocusGained

    private void txtPasswordActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_txtPasswordActionPerformed
        MainFrame.INSTANCE.daemon.runGame(Settings.getLastProfile());
    }//GEN-LAST:event_txtPasswordActionPerformed

    private void btnLogoutActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnLogoutActionPerformed
        if (preparingAuth)
            return;

        IAuthenticator l = Settings.getInstance().getAuthenticator();
        if (l.isLoggedIn()) {
            l.logOut();
            avatarUrl = null;
            avatarImage = null;
            avatar.setIcon(null);
        }
        prepareAuths();
        if (l instanceof org.jackhuang.hellominecraft.launcher.core.auth.MicrosoftAuthenticator) {
            String notice = ((org.jackhuang.hellominecraft.launcher.core.auth.MicrosoftAuthenticator) l).getStorageNotice();
            if (notice != null)
                MainFrame.INSTANCE.showMessage(notice);
        }
        SwingUtilities.invokeLater(this::repaint);
    }//GEN-LAST:event_btnLogoutActionPerformed

    private void txtPlayerNameKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_txtPlayerNameKeyPressed
        if (evt.getKeyCode() == KeyEvent.VK_ENTER) {
            IAuthenticator l = Settings.getInstance().getAuthenticator();
            l.setUserName(txtPlayerName.getText());
            if (!l.hasPassword())
                MainFrame.INSTANCE.daemon.runGame(Settings.getLastProfile());
            else if (!l.isLoggedIn())
                txtPassword.requestFocus();
        }
    }//GEN-LAST:event_txtPlayerNameKeyPressed

    private void txtPasswordKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_txtPasswordKeyPressed
        if (evt.getKeyCode() == KeyEvent.VK_ENTER)
            MainFrame.INSTANCE.daemon.runGame(Settings.getLastProfile());
    }//GEN-LAST:event_txtPasswordKeyPressed

    private void btnImportModpackActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnImportModpackActionPerformed
        JFileChooser fc = new JFileChooser();
        fc.setFileSelectionMode(JFileChooser.FILES_ONLY);
        fc.setDialogTitle(C.i18n("modpack.choose"));
        fc.setMultiSelectionEnabled(false);
        fc.setFileFilter(new FileNameExtensionFilter(C.i18n("modpack") + " (*.zip, *.mrpack)", "zip", "mrpack"));
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION || fc.getSelectedFile() == null)
            return;
        String suggestedModpackId = JOptionPane.showInputDialog(C.i18n("modpack.name_prompt"), FileUtils.getBaseName(fc.getSelectedFile().getName()));
        if (suggestedModpackId == null)
            return;
        org.jackhuang.hellominecraft.launcher.setting.Profile profile = Settings.getLastProfile();
        org.jackhuang.hellominecraft.util.tasks.Task task = ModpackManager.install(MainFrame.INSTANCE, fc.getSelectedFile(), profile.service(), suggestedModpackId);
        if (TaskWindow.execute(task)) {
            profile.service().version().refreshVersions();
            if (task instanceof org.jackhuang.hellominecraft.launcher.core.mod.ModernModpack) {
                profile.getVersionSetting(suggestedModpackId).setGameDirType(
                    org.jackhuang.hellominecraft.launcher.core.version.GameDirType.VERSION_FOLDER);
                profile.setSelectedMinecraftVersion(suggestedModpackId);
            }
        }
    }//GEN-LAST:event_btnImportModpackActionPerformed

    private void btnExportModpackActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnExportModpackActionPerformed
        if (Settings.getLastProfile().service().version().getVersionCount() <= 0)
            return;
        WizardDisplayer.showWizard(new ModpackWizard(Settings.getLastProfile()).createWizard());
    }//GEN-LAST:event_btnExportModpackActionPerformed

    private void txtPasswordCaretUpdate(javax.swing.event.CaretEvent evt) {//GEN-FIRST:event_txtPasswordCaretUpdate
        if (Settings.getInstance().getAuthenticator().hasPassword())
            Settings.getInstance().getAuthenticator().setPassword(txtPassword.getText());
    }//GEN-LAST:event_txtPasswordCaretUpdate

    // <editor-fold defaultstate="collapsed" desc="Loads">
    private void signInWithMicrosoft() {
        IAuthenticator current = Settings.getInstance().getAuthenticator();
        if (!(current instanceof org.jackhuang.hellominecraft.launcher.core.auth.MicrosoftAuthenticator))
            return;
        org.jackhuang.hellominecraft.launcher.core.auth.MicrosoftAuthenticator auth =
            (org.jackhuang.hellominecraft.launcher.core.auth.MicrosoftAuthenticator) current;
        microsoftButton.setEnabled(false);
        new javax.swing.SwingWorker<org.jackhuang.hellominecraft.launcher.core.auth.MicrosoftAuthenticator.DeviceCode, Void>() {
            @Override
            protected org.jackhuang.hellominecraft.launcher.core.auth.MicrosoftAuthenticator.DeviceCode doInBackground() throws Exception {
                return auth.begin();
            }

            @Override
            protected void done() {
                try {
                    showDeviceCode(auth, get());
                } catch (Exception e) {
                    microsoftButton.setEnabled(true);
                    showSignInError(e);
                }
            }
        }.execute();
    }

    private void showDeviceCode(org.jackhuang.hellominecraft.launcher.core.auth.MicrosoftAuthenticator auth,
        org.jackhuang.hellominecraft.launcher.core.auth.MicrosoftAuthenticator.DeviceCode code) {
        javax.swing.JDialog dialog = new javax.swing.JDialog(MainFrame.INSTANCE, C.i18n("login.microsoft"), true);
        dialog.setDefaultCloseOperation(javax.swing.WindowConstants.DISPOSE_ON_CLOSE);
        javax.swing.JPanel content = new javax.swing.JPanel(new java.awt.GridLayout(0, 1, 6, 6));
        content.setBorder(javax.swing.BorderFactory.createEmptyBorder(12, 12, 12, 12));
        content.add(new javax.swing.JLabel(C.i18n("login.microsoft_device")));
        Color blue = new Color(0x0969B8);
        content.add(linkButton(code.page.toString(), blue, () -> SwingUtils.openLink(code.page.toString())));
        javax.swing.JButton copy = linkButton(code.userCode + "  " + C.i18n("login.copy_code"), blue, () -> {
            java.awt.datatransfer.StringSelection selection = new java.awt.datatransfer.StringSelection(code.userCode);
            java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(selection, selection);
        });
        copy.addActionListener(e -> copy.setText(code.userCode + "  " + C.i18n("login.code_copied")));
        content.add(copy);
        javax.swing.JButton cancel = new javax.swing.JButton(C.i18n("taskwindow.cancel"));
        cancel.addActionListener(e -> dialog.dispose());
        content.add(cancel);
        javax.swing.SwingWorker<Void, Void> poll = new javax.swing.SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                auth.complete(code);
                return null;
            }

            @Override
            protected void done() {
                microsoftButton.setEnabled(true);
                if (isCancelled())
                    return;
                dialog.dispose();
                try {
                    get();
                    prepareAuths();
                    MainFrame.INSTANCE.closeMessage();
                    if (auth.getStorageNotice() != null)
                        MainFrame.INSTANCE.showMessage(auth.getStorageNotice());
                } catch (Exception e) {
                    showSignInError(e);
                }
            }
        };
        dialog.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosed(java.awt.event.WindowEvent e) {
                if (!poll.isDone())
                    poll.cancel(true);
            }
        });
        dialog.setContentPane(content);
        dialog.pack();
        dialog.setLocationRelativeTo(this);
        poll.execute();
        dialog.setVisible(true);
    }

    private static javax.swing.JButton linkButton(String text, Color color, Runnable action) {
        javax.swing.JButton button = new javax.swing.JButton(text);
        button.setUI(new javax.swing.plaf.basic.BasicButtonUI());
        button.setForeground(color);
        button.setOpaque(false);
        button.setContentAreaFilled(false);
        button.setBorder(javax.swing.BorderFactory.createEmptyBorder(2, 2, 2, 2));
        button.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        button.addActionListener(e -> action.run());
        return button;
    }

    private void updateLogoutTheme(org.jackhuang.hellominecraft.lookandfeel.Theme theme) {
        ConstomButton button = (ConstomButton) btnLogout;
        button.normalBg = button.normalFg = GraphicsUtils.getWebColor(theme.settings.get("Customized.MainFrame.background"));
        button.prelightBg = button.prelightFg = GraphicsUtils.getWebColor(theme.settings.get("Customized.MainFrame.selected_background"));
        button.activeBg = button.activeFg = button.prelightBg.darker();
        button.repaint();
    }

    private javax.swing.JLabel avatar;
    private String avatarUrl;
    private javax.swing.Icon avatarImage;

    private void updateAvatar(IAuthenticator login) {
        if (!(login instanceof org.jackhuang.hellominecraft.launcher.core.auth.MicrosoftAuthenticator) || !login.isLoggedIn())
            return;
        org.jackhuang.hellominecraft.launcher.core.auth.MicrosoftAuthenticator microsoft =
            (org.jackhuang.hellominecraft.launcher.core.auth.MicrosoftAuthenticator) login;
        String url = microsoft.getSkinUrl();
        if (!java.util.Objects.equals(avatarUrl, url)) {
            avatarUrl = url;
            avatarImage = null;
            if (url != null) {
                new javax.swing.SwingWorker<javax.swing.Icon, Void>() {
                    @Override
                    protected javax.swing.Icon doInBackground() throws Exception {
                        return loadAvatar(url);
                    }

                    @Override
                    protected void done() {
                        if (!url.equals(microsoft.getSkinUrl()) || !url.equals(avatarUrl))
                            return;
                        try {
                            avatarImage = get();
                            avatar.setIcon(avatarImage);
                            if (avatarImage != null)
                                avatar.setText("");
                        } catch (Exception ignored) {
                            // A skin download failure leaves the player's initial visible.
                        }
                    }
                }.execute();
            }
        }
        avatar.setIcon(avatarImage);
        String name = login.getUserName();
        avatar.setText(avatarImage == null && name != null && !name.isEmpty() ? name.substring(0, 1).toUpperCase(java.util.Locale.ROOT) : "");
        avatar.setToolTipText(name);
    }

    private static javax.swing.Icon loadAvatar(String url) throws java.io.IOException {
        javax.net.ssl.HttpsURLConnection connection = (javax.net.ssl.HttpsURLConnection) new java.net.URL(url).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(6000);
        connection.setReadTimeout(6000);
        try {
            if (connection.getResponseCode() != 200)
                return null;
            try (java.io.InputStream input = connection.getInputStream()) {
                java.awt.image.BufferedImage skin = javax.imageio.ImageIO.read(input);
                if (skin == null || skin.getWidth() != 64 || (skin.getHeight() != 32 && skin.getHeight() != 64))
                    return null;
                java.awt.image.BufferedImage face = new java.awt.image.BufferedImage(58, 58, java.awt.image.BufferedImage.TYPE_INT_ARGB);
                java.awt.Graphics2D graphics = face.createGraphics();
                try {
                    graphics.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                    graphics.drawImage(skin, 0, 0, 58, 58, 8, 8, 16, 16, null);
                    graphics.drawImage(skin, 0, 0, 58, 58, 40, 8, 48, 16, null);
                } finally {
                    graphics.dispose();
                }
                return new javax.swing.ImageIcon(face);
            }
        } finally {
            connection.disconnect();
        }
    }

    private void showSignInError(Exception error) {
        Throwable cause = error.getCause() == null ? error : error.getCause();
        javax.swing.JOptionPane.showMessageDialog(this, cause.getMessage(), C.i18n("login.failed"),
            javax.swing.JOptionPane.ERROR_MESSAGE);
    }

    private final java.util.List<Integer> loginIndices = new java.util.ArrayList<>();
    private ConstomButton microsoftButton;

    private void prepareAuths() {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(this::prepareAuths);
            return;
        }
        preparingAuth = true;
        loginIndices.clear();
        cboLoginMode.removeAllItems();
        for (int index = 0; index < IAuthenticator.LOGINS.size(); index++) {
            if (Settings.getInstance().canUseLogin(index)) {
                loginIndices.add(index);
                cboLoginMode.addItem(IAuthenticator.LOGINS.get(index).getName());
            }
        }
        int loginType = Settings.getInstance().getLoginType();
        cboLoginMode.setSelectedIndex(loginIndices.indexOf(loginType));
        preparingAuth = false;
        Settings.getInstance().setLoginType(loginType);
    }
    //</editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Private Variables">
    boolean preparingAuth = true;
    private boolean isLoading = false;
    private javax.swing.JPanel pnlButtons;
    private ConstomButton btnRun;
    private static final int DEFAULT_WIDTH = 800, DEFAULT_HEIGHT = 480;
    //</editor-fold>

    @Override
    public void onCreate() {
        initGui();
        super.onCreate();
        Settings.onProfileLoading();
    }

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JButton btnExportModpack;
    private javax.swing.JButton btnImportModpack;
    private javax.swing.JButton btnLogout;
    private javax.swing.JComboBox cboLoginMode;
    private javax.swing.JComboBox cboProfiles;
    private javax.swing.JComboBox cboVersions;
    private javax.swing.JLabel jLabel10;
    private javax.swing.JLabel jLabel7;
    private javax.swing.JLabel jLabel9;
    private javax.swing.JPanel jPanel1;
    private javax.swing.JPanel jPanel3;
    private javax.swing.JLabel lblUserName;
    private javax.swing.JLabel lblVersion;
    private javax.swing.JPanel pnlMore;
    private javax.swing.JPanel pnlPassword;
    private javax.swing.JPasswordField txtPassword;
    private javax.swing.JTextField txtPlayerName;
    // End of variables declaration//GEN-END:variables

    final Event<IAuthenticator> onAuthChanged = (sender, l) -> {
        boolean microsoft = "microsoft".equals(l.id());
        boolean showName = !microsoft || l.isLoggedIn();
        lblUserName.setVisible(showName);
        txtPlayerName.setVisible(showName);
        txtPlayerName.setEditable(!microsoft);
        lblUserName.setText(C.i18n(l.hasPassword() ? "login.account" : "login.username"));
        boolean offline = "offline".equals(l.id());
        boolean verified = false;
        for (IAuthenticator login : IAuthenticator.LOGINS)
            if ("microsoft".equals(login.id()) && login.isLoggedIn())
                verified = true;
        boolean showPurchase = offline && !verified;
        pnlPassword.setVisible(microsoft || l.hasPassword() || showPurchase);
        CardLayout cards = (CardLayout) pnlPassword.getLayout();
        cards.show(pnlPassword, l.isLoggedIn() ? "card3" : microsoft ? "microsoft" : showPurchase ? "offline" : "card2");
        int cardHeight = l.isLoggedIn() ? 58 : showPurchase ? 72 : 38;
        javax.swing.GroupLayout layout = (javax.swing.GroupLayout) pnlMore.getLayout();
        pnlPassword.setMinimumSize(new Dimension(0, cardHeight));
        pnlPassword.setPreferredSize(new Dimension(170, cardHeight));
        pnlPassword.setMaximumSize(new Dimension(Short.MAX_VALUE, cardHeight));
        layout.invalidateLayout(pnlMore);
        updateAvatar(l);
        pnlMore.revalidate();
        pnlMore.repaint();
        String username = l.getUserName();
        if (username == null)
            username = "";
        txtPlayerName.setText(username);

        return true;
    };

    final Runnable onLoadingProfiles = this::loadProfiles;

    private void loadProfiles() {
        isLoading = true;
        DefaultComboBoxModel model = new DefaultComboBoxModel();
        for (Profile s : Settings.getProfilesFiltered())
            model.addElement(s.getName());
        cboProfiles.setModel(model);
        isLoading = false;
    }

    final Consumer<IMinecraftService> onRefreshedVersions = t -> {
        if (Settings.getLastProfile().service() == t)
            loadVersions();
    };

    boolean showedNoVersion = false;

    void loadVersions() {
        isLoading = true;
        cboVersions.removeAllItems();
        String selVersion = Settings.getLastProfile().getSelectedVersion();
        if (Settings.getLastProfile().service().version().getVersions().isEmpty()) {
            if (!showedNoVersion && ((HMCLMinecraftService) Settings.getLastProfile().service()).checkedModpack) {
                showedNoVersion = true;
                SwingUtilities.invokeLater(() -> {
                    if (MessageBox.Show(C.i18n("mainwindow.no_version"), MessageBox.YES_NO_OPTION) == MessageBox.YES_OPTION)
                        MainFrame.INSTANCE.invokeAction("showGameDownloads");
                });
            }
        } else {
            for (MinecraftVersion mcVersion : Settings.getLastProfile().service().version().getVersions()) {
                if (mcVersion.hidden)
                    continue;
                cboVersions.addItem(mcVersion.id);
            }
            versionChanged.accept(selVersion);
        }
        isLoading = false;
    }

    final Consumer<Boolean> launchingStateChanged = t -> SwingUtils.setEnabled(MainFrame.INSTANCE.getRootPane(), !t);

    final Consumer<String> versionChanged = this::versionChanged;

    void versionChanged(String selectedVersion) {
        isLoading = true;
        DefaultComboBoxModel model = (DefaultComboBoxModel) cboVersions.getModel();
        for (int i = 0; i < model.getSize(); ++i)
            if (model.getElementAt(i).equals(selectedVersion)) {
                model.setSelectedItem(selectedVersion);
                break;
            }
        cboVersions.setToolTipText(selectedVersion);
        isLoading = false;
    }

    final Consumer<Profile> onSelectedProfilesChanged = t -> {
        t.service().version().onRefreshedVersions.register(onRefreshedVersions);
        t.selectedVersionChangedEvent.register(versionChanged);
        t.launcher().launchingStateChanged.register(launchingStateChanged);

        isLoading = true;
        DefaultComboBoxModel model = (DefaultComboBoxModel) cboProfiles.getModel();
        for (int i = 0; i < model.getSize(); ++i)
            if (model.getElementAt(i).equals(t.getName())) {
                model.setSelectedItem(t.getName());
                break;
            }
        isLoading = false;
    };
}
