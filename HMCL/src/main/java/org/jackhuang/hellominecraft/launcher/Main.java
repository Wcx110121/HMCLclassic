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
package org.jackhuang.hellominecraft.launcher;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.Authenticator;
import java.net.PasswordAuthentication;
import java.security.GeneralSecurityException;
import java.security.cert.X509Certificate;
import java.text.ParseException;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.X509TrustManager;
import javax.swing.ImageIcon;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import org.jackhuang.hellominecraft.util.logging.HMCLog;
import org.jackhuang.hellominecraft.launcher.api.PluginManager;
import org.jackhuang.hellominecraft.launcher.core.launch.GameLauncher;
import org.jackhuang.hellominecraft.launcher.util.CrashReporter;
import org.jackhuang.hellominecraft.util.logging.Configuration;
import org.jackhuang.hellominecraft.util.logging.appender.ConsoleAppender;
import org.jackhuang.hellominecraft.util.logging.layout.DefaultLayout;
import org.jackhuang.hellominecraft.util.ui.LogWindow;
import org.jackhuang.hellominecraft.launcher.setting.Settings;
import org.jackhuang.hellominecraft.launcher.util.upgrade.IUpgrader;
import org.jackhuang.hellominecraft.launcher.ui.MainFrame;
import org.jackhuang.hellominecraft.launcher.util.DefaultPlugin;
import org.jackhuang.hellominecraft.lookandfeel.HelloMinecraftLookAndFeel;
import org.jackhuang.hellominecraft.util.MathUtils;
import org.jackhuang.hellominecraft.util.StrUtils;
import org.jackhuang.hellominecraft.util.lang.SupportedLocales;
import org.jackhuang.hellominecraft.util.VersionNumber;

/**
 *
 * @author huangyuhui
 */
public final class Main implements Runnable {

    private static final X509TrustManager XTM = new X509TrustManager() {
        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType) {
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType) {
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return new X509Certificate[0];
        }
    };
    private static final HostnameVerifier HNV = (hostname, session) -> true;

    static {
        SSLContext sslContext = null;

        try {
            sslContext = SSLContext.getInstance("TLS");
            X509TrustManager[] xtmArray = new X509TrustManager[] { XTM };
            sslContext.init(null, xtmArray, new java.security.SecureRandom());
        } catch (GeneralSecurityException gse) {
        }
        if (sslContext != null)
            HttpsURLConnection.setDefaultSSLSocketFactory(sslContext.getSocketFactory());

        HttpsURLConnection.setDefaultHostnameVerifier(HNV);
    }

    public static final String LAUNCHER_NAME = "Hello Minecraft! Launcher";
    public static final String LAUNCHER_VERSION = "@HELLO_MINECRAFT_LAUNCHER_VERSION_FOR_GRADLE_REPLACING@";
    public static final int MINIMUM_LAUNCHER_VERSION = 16;

    public static VersionNumber getVersionNumber() {
        return VersionNumber.check(LAUNCHER_VERSION);
    }

    /**
     * Make the main window title.
     *
     * @return the MainWindow title.
     */
    public static String makeTitle() {
        return LAUNCHER_NAME + ' ' + LAUNCHER_VERSION;
    }

    public static String shortTitle() {
        return "HMCL" + ' ' + LAUNCHER_VERSION;
    }

    public static final Main INSTANCE = new Main();
    private static HelloMinecraftLookAndFeel LOOK_AND_FEEL;

    private static final Logger LOGGER = Logger.getLogger(Main.class.getName());

    @SuppressWarnings({ "CallToPrintStackTrace", "UseSpecificCatch" })
    public static void main(String[] args) throws IOException {
        {
            PluginManager.getPlugin(DefaultPlugin.class);
            if (IUpgrader.NOW_UPGRADER.parseArguments(getVersionNumber(), args))
                return;

            System.setProperty("java.net.useSystemProxies", "true");
            Thread.setDefaultUncaughtExceptionHandler(new CrashReporter(true));

            try {
                File file = new File("hmcl.log");
                if (!file.exists() && !file.createNewFile())
                    HMCLog.warn("Failed to create log file " + file);
                Configuration.DEFAULT.appenders.add(new ConsoleAppender("File", new DefaultLayout(), true, new FileOutputStream(file), true));
            } catch (IOException ex) {
                LOGGER.log(Level.SEVERE, "Failed to add log appender File because an error occurred while creating or opening hmcl.log", ex);
            }

            HMCLog.log("*** " + Main.makeTitle() + " ***");

            SupportedLocales language = SupportedLocales.def;
            for (SupportedLocales candidate : SupportedLocales.values())
                if (candidate.name().equals(Settings.getInstance().getLocalization()))
                    language = candidate;
            SupportedLocales.NOW_LOCALE = language;
            Locale.setDefault(language.self);

            LogWindow.INSTANCE.clean();
            LogWindow.INSTANCE.setTerminateGame(GameLauncher.PROCESS_MANAGER::stopAllProcesses);

            refreshTheme();

            Settings.UPDATE_CHECKER.outdated.register(IUpgrader.NOW_UPGRADER);
            Settings.UPDATE_CHECKER.process(false).reg(t -> Main.invokeUpdate()).execute();

            applyProxy();

            try {
                SwingUtilities.invokeAndWait(() -> PluginManager.plugin().showUI());
            } catch (Throwable t) {
                new CrashReporter(false).uncaughtException(Thread.currentThread(), t);
                System.exit(1);
            }
        }
    }

    private static boolean proxyConfigured;

    public static void applyProxy() {
        org.jackhuang.hellominecraft.launcher.setting.Config settings = Settings.getInstance();
        String host = settings.getProxyHost().trim();
        String port = settings.getProxyPort().trim();
        int number = MathUtils.canParseInt(port) ? Integer.parseInt(port) : 0;
        boolean enabled = !host.isEmpty() && number > 0 && number <= 65535;
        if (!enabled && !proxyConfigured)
            return;
        for (String protocol : new String[] {"http", "https"}) {
            if (enabled) {
                System.setProperty(protocol + ".proxyHost", host);
                System.setProperty(protocol + ".proxyPort", port);
            } else {
                System.clearProperty(protocol + ".proxyHost");
                System.clearProperty(protocol + ".proxyPort");
            }
        }
        proxyConfigured = enabled;
        String username = settings.getProxyUserName();
        String password = settings.getProxyPassword();
        Authenticator.setDefault(enabled && StrUtils.isNotBlank(username) && StrUtils.isNotBlank(password)
                ? new Authenticator() {
                    @Override
                    protected PasswordAuthentication getPasswordAuthentication() {
                        if (getRequestorType() != RequestorType.PROXY || !host.equalsIgnoreCase(getRequestingHost())
                                || getRequestingPort() != number)
                            return null;
                        return new PasswordAuthentication(username, password.toCharArray());
                    }
                } : null);
    }

    public static void refreshTheme() {
        try {
            LOOK_AND_FEEL = new HelloMinecraftLookAndFeel(Settings.getInstance().getTheme().settings);
            UIManager.setLookAndFeel(LOOK_AND_FEEL);
            for (java.awt.Window window : java.awt.Window.getWindows())
                if (window.isDisplayable())
                    SwingUtilities.updateComponentTreeUI(window);
        } catch (ParseException | UnsupportedLookAndFeelException ex) {
            HMCLog.warn("Failed to apply theme", ex);
        }
    }

    public static void restart() throws IOException {
        Settings.save();
        java.util.List<String> command = new java.util.ArrayList<>();
        command.add(org.jackhuang.hellominecraft.util.system.IOUtils.getJavaDir());
        String clientId = System.getProperty("hmcl.microsoft.clientId");
        if (clientId != null)
            command.add("-Dhmcl.microsoft.clientId=" + clientId);
        command.add("-cp");
        command.add(System.getProperty("java.class.path"));
        command.add(Main.class.getName());
        new ProcessBuilder(command).start();
        System.exit(0);
    }

    @Override
    public void run() {
        GameLauncher.PROCESS_MANAGER.stopAllProcesses();
    }

    public static void invokeUpdate() {
        SwingUtilities.invokeLater(() -> MainFrame.INSTANCE.invokeUpdate());
    }

    public static ImageIcon getIcon(String path) {
        try {
            return new ImageIcon(Main.class.getResource("/org/jackhuang/hellominecraft/launcher/" + path));
        } catch (Exception e) {
            HMCLog.err("Failed to load icon", e);
            return null;
        }
    }
}
