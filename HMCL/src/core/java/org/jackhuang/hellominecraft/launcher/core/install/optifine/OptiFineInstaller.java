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
package org.jackhuang.hellominecraft.launcher.core.install.optifine;

import java.io.File;
import java.util.ArrayList;
import java.util.zip.ZipFile;
import java.util.zip.ZipEntry;
import org.jackhuang.hellominecraft.util.C;
import org.jackhuang.hellominecraft.launcher.core.install.InstallerVersionList;
import org.jackhuang.hellominecraft.launcher.core.service.IMinecraftService;
import org.jackhuang.hellominecraft.util.tasks.Task;
import org.jackhuang.hellominecraft.util.tasks.communication.PreviousResult;
import org.jackhuang.hellominecraft.util.tasks.communication.PreviousResultRegistrar;
import org.jackhuang.hellominecraft.util.system.FileUtils;
import org.jackhuang.hellominecraft.launcher.core.version.MinecraftLibrary;
import org.jackhuang.hellominecraft.launcher.core.version.MinecraftVersion;
import org.jackhuang.hellominecraft.util.logging.HMCLog;

/**
 *
 * @author huangyuhui
 */
public class OptiFineInstaller extends Task implements PreviousResultRegistrar<File> {

    public File installer;
    public IMinecraftService service;
    public InstallerVersionList.InstallerVersion version;
    public String installId;

    public OptiFineInstaller(IMinecraftService service, String installId, InstallerVersionList.InstallerVersion version) {
        this(service, installId, version, null);
    }

    public OptiFineInstaller(IMinecraftService service, String installId, InstallerVersionList.InstallerVersion version, File installer) {
        this.service = service;
        this.installId = installId;
        this.installer = installer;
        this.version = version;
    }

    @Override
    public void executeTask() throws Exception {
        if (installId == null)
            throw new Exception(C.i18n("install.no_version"));
        MinecraftVersion base = service.version().getVersionById(installId);
        if (base == null)
            throw new IllegalArgumentException(C.i18n("install.no_version"));
        String selfId = version.mcVersion + "_" + version.selfVersion.replace(' ', '_');
        MinecraftVersion mv = new MinecraftVersion();
        mv.id = installId + "-" + version.selfVersion;
        mv.inheritsFrom = base.id;
        mv.type = base.type;
        mv.mainClass = base.mainClass;
        mv.libraries = new java.util.ArrayList<>();
        MinecraftLibrary optifine = new MinecraftLibrary("optifine:OptiFine:" + selfId);
        mv.libraries.add(optifine);
        try (ZipFile zipFile = new ZipFile(installer)) {
            if (zipFile.getEntry("optifine/OptiFineTweaker.class") != null) {
                if (!mv.mainClass.startsWith("net.minecraft.launchwrapper.")) {
                    mv.mainClass = "net.minecraft.launchwrapper.Launch";
                    ZipEntry wrapper = zipFile.getEntry("launchwrapper-of.txt");
                    if (wrapper == null) {
                        mv.libraries.add(new MinecraftLibrary("net.minecraft:launchwrapper:1.12"));
                    } else {
                        String number = org.jackhuang.hellominecraft.util.NetUtils.getStreamContent(zipFile.getInputStream(wrapper)).trim();
                        if (!number.matches("[0-9.]+"))
                            throw new java.io.IOException("Invalid OptiFine wrapper version");
                        ZipEntry embedded = zipFile.getEntry("launchwrapper-of-" + number + ".jar");
                        if (embedded == null)
                            throw new java.io.IOException("Missing OptiFine launch wrapper");
                        MinecraftLibrary library = new MinecraftLibrary("optifine:launchwrapper-of:" + number);
                        File path = library.getFilePath(service.baseDirectory());
                        java.nio.file.Files.createDirectories(path.toPath().getParent());
                        try (java.io.InputStream input = zipFile.getInputStream(embedded)) {
                            java.nio.file.Files.copy(input, path.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                        }
                        mv.libraries.add(library);
                    }
                }
                String tweak = "optifine.OptiFineTweaker";
                if (base.arguments != null || base.minecraftArguments == null) {
                    mv.arguments = new com.google.gson.JsonObject();
                    com.google.gson.JsonArray game = new com.google.gson.JsonArray();
                    game.add(new com.google.gson.JsonPrimitive("--tweakClass"));
                    game.add(new com.google.gson.JsonPrimitive(tweak));
                    mv.arguments.add("game", game);
                } else if (!base.minecraftArguments.contains("FMLTweaker"))
                    mv.minecraftArguments = base.minecraftArguments + " --tweakClass " + tweak;
            } else if (zipFile.getEntry("META-INF/services/cpw.mods.modlauncher.api.ITransformationService") == null) {
                throw new java.io.IOException("Unsupported OptiFine installer: " + version.selfVersion);
            }
        }
        FileUtils.copyFile(installer, optifine.getFilePath(service.baseDirectory()));
        File loc = new File(service.baseDirectory(), "versions/" + mv.id);
        if (!loc.exists() && !loc.mkdirs())
            HMCLog.warn("Failed to make directories: " + loc);
        File json = new File(loc, mv.id + ".json");
        FileUtils.write(json, C.GSON.toJson(mv, MinecraftVersion.class));

        service.version().refreshVersions();
    }

    @Override
    public String getInfo() {
        return "OptiFine Installer";
    }

    ArrayList<PreviousResult<File>> pre = new ArrayList();

    @Override
    public Task registerPreviousResult(PreviousResult pr) {
        pre.add(pr);
        return this;
    }

}
