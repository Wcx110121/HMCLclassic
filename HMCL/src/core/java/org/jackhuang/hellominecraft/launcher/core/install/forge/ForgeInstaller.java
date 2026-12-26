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
package org.jackhuang.hellominecraft.launcher.core.install.forge;

import org.jackhuang.hellominecraft.launcher.core.install.InstallProfile;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.jackhuang.hellominecraft.util.C;
import org.jackhuang.hellominecraft.util.logging.HMCLog;
import org.jackhuang.hellominecraft.launcher.core.service.IMinecraftService;
import org.jackhuang.hellominecraft.util.tasks.Task;
import org.jackhuang.hellominecraft.util.system.FileUtils;
import org.jackhuang.hellominecraft.util.NetUtils;
import org.jackhuang.hellominecraft.launcher.core.version.MinecraftLibrary;
import org.jackhuang.hellominecraft.util.MessageBox;
import org.jackhuang.hellominecraft.util.system.IOUtils;

/**
 *
 * @author huangyuhui
 */
public class ForgeInstaller extends Task {

    private volatile Process installerProcess;
    private String expectedGame;
    private String installedId;
    private volatile org.jackhuang.hellominecraft.util.system.JavaDownload runtimeDownload;

    public void setExpectedGame(String game) {
        expectedGame = game;
    }

    public String getInstalledId() {
        return installedId;
    }

    @Override
    public boolean abort() {
        super.abort();
        org.jackhuang.hellominecraft.util.system.JavaDownload runtime = runtimeDownload;
        if (runtime != null)
            runtime.abort();
        Process process = installerProcess;
        if (process != null)
            process.destroyForcibly();
        return true;
    }

    public File gameDir;
    public File forgeInstaller;
    public IMinecraftService mp;

    public ForgeInstaller(IMinecraftService mp, File forgeInstaller) {
        this.gameDir = mp.baseDirectory();
        this.forgeInstaller = forgeInstaller;
        this.mp = mp;
    }

    @Override
    public void executeTask() throws Exception {
        HMCLog.log("Extracting install profiles...");

        ZipFile zipFile = new ZipFile(forgeInstaller);
        try {
            ZipEntry entry = zipFile.getEntry("install_profile.json");
            String content = NetUtils.getStreamContent(zipFile.getInputStream(entry));
            InstallProfile profile = C.GSON.fromJson(content, InstallProfile.class);
            if (profile == null || profile.install == null) {
                installModern(content);
                return;
            }
            if (expectedGame != null && !expectedGame.equals(profile.install.getMinecraft()))
                throw new java.io.IOException("Incompatible Forge base");
            installedId = profile.install.getTarget();
            File from = new File(gameDir, "versions" + File.separator + profile.install.getMinecraft());
            if (!from.exists())
                if (MessageBox.Show(C.i18n("install.no_version_if_intall")) == MessageBox.YES_OPTION) {
                    if (!mp.version().install(profile.install.getMinecraft(), null))
                        throw new IllegalStateException(C.i18n("install.no_version"));
                } else
                    throw new IllegalStateException(C.i18n("install.no_version"));
            File to = new File(gameDir, "versions" + File.separator + profile.install.getTarget());
            if (!to.exists() && !to.mkdirs())
                HMCLog.warn("Failed to make new version folder " + to);
            HMCLog.log("Copying jar..." + profile.install.getMinecraft() + ".jar to " + profile.install.getTarget() + ".jar");
            FileUtils.copyFile(new File(from, profile.install.getMinecraft() + ".jar"),
                               new File(to, profile.install.getTarget() + ".jar"));
            HMCLog.log("Creating new version profile..." + profile.install.getTarget() + ".json");
            FileUtils.write(new File(to, profile.install.getTarget() + ".json"), C.GSON.toJson(profile.versionInfo));
            HMCLog.log("Extracting universal forge pack..." + profile.install.getFilePath());
            entry = zipFile.getEntry(profile.install.getFilePath());
            InputStream is = zipFile.getInputStream(entry);
            MinecraftLibrary forge = new MinecraftLibrary(profile.install.getPath());
            File file = new File(gameDir, "libraries/" + forge.getDownloadInfo().path);
            if (file.getParentFile().mkdirs())
                HMCLog.warn("Failed to make library directory " + file.getParent());
            FileOutputStream fos = new FileOutputStream(file);
            try {
                IOUtils.copyStream(is, fos);
            } finally {
                IOUtils.closeQuietly(fos);
                IOUtils.closeQuietly(is);
            }
            if (expectedGame == null)
                mp.version().refreshVersions();
        } finally {
            zipFile.close();
        }
    }

    private void installModern(String content) throws Exception {
        com.google.gson.JsonObject profile = new com.google.gson.JsonParser().parse(content).getAsJsonObject();
        if (!profile.has("minecraft") || !profile.has("version") || !profile.has("processors"))
            throw new java.io.IOException("Unsupported Forge install profile");
        String baseId = profile.get("minecraft").getAsString();
        String target = profile.get("version").getAsString();
        if (expectedGame != null && !expectedGame.equals(baseId))
            throw new java.io.IOException("Incompatible installer: " + baseId);
        if (!org.jackhuang.hellominecraft.launcher.core.version.MinecraftVersion.isValidFolderName(target))
            throw new java.io.IOException("Invalid installer target");
        installedId = target;
        org.jackhuang.hellominecraft.launcher.core.version.MinecraftVersion base = mp.version().getVersionById(baseId);
        if (base == null || !base.getJar(gameDir).isFile())
            throw new java.io.IOException(C.i18n("install.no_version") + " " + baseId);
        int major = base.getRequiredJavaMajor(mp.version());
        org.jackhuang.hellominecraft.util.system.Java java = org.jackhuang.hellominecraft.util.system.Java.forMajorVersion(major);
        if (java == null) {
            try {
                runtimeDownload = new org.jackhuang.hellominecraft.util.system.JavaDownload(major);
                runtimeDownload.setProgressProviderListener(ppl).runWithException();
            } catch (Throwable error) {
                throw new java.io.IOException("Java " + major + " required for Forge", error);
            }
            runtimeDownload = null;
            java = org.jackhuang.hellominecraft.util.system.Java.forMajorVersion(major);
        }
        File executable = new File(java.getJava());
        if ("javaw.exe".equalsIgnoreCase(executable.getName()))
            executable = new File(executable.getParentFile(), "java.exe");
        File versionFile = new File(mp.version().versionRoot(target), target + ".json");
        boolean existing = versionFile.exists();
        if (isAborted())
            throw new InterruptedException();
        Process process = new ProcessBuilder(executable.getAbsolutePath(), "-jar", forgeInstaller.getAbsolutePath(),
            "--installClient", gameDir.getAbsolutePath()).directory(gameDir).redirectErrorStream(true).start();
        installerProcess = process;
        boolean completed = false;
        try (java.io.BufferedReader output = new java.io.BufferedReader(new java.io.InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = output.readLine()) != null) {
                if (isAborted())
                    throw new InterruptedException("Forge installation cancelled");
                HMCLog.log(line);
            }
            if (process.waitFor() != 0 || !versionFile.isFile())
                throw new java.io.IOException("Installer failed: " + target);
            completed = true;
        } finally {
            process.destroy();
            installerProcess = null;
            if (!completed && !existing) {
                if (versionFile.exists() && !versionFile.delete())
                    HMCLog.warn("Cannot remove incomplete installer profile " + versionFile);
                versionFile.getParentFile().delete();
            }
        }
        if (expectedGame == null)
            mp.version().refreshVersions();
    }

    @Override
    public String getInfo() {
        return C.i18n("install.forge.install");
    }

}
