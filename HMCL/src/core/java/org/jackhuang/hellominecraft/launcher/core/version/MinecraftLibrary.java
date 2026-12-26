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
package org.jackhuang.hellominecraft.launcher.core.version;

import com.google.gson.annotations.SerializedName;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import org.jackhuang.hellominecraft.util.system.OS;
import org.jackhuang.hellominecraft.util.system.Platform;
import org.jackhuang.hellominecraft.util.StrUtils;

/**
 *
 * @author huangyuhui
 */
public class MinecraftLibrary extends IMinecraftLibrary {

    @SerializedName("rules")
    public ArrayList<Rules> rules;
    @SerializedName("url")
    public String url;
    public String sha1;
    public int size;
    @SerializedName("natives")
    public Natives natives;
    @SerializedName("extract")
    public Extract extract;
    @SerializedName("downloads")
    public LibrariesDownloadInfo downloads;

    public MinecraftLibrary(String name) {
        super(name);
    }

    public MinecraftLibrary(ArrayList<Rules> rules, String url, Natives natives, String name, Extract extract, LibraryDownloadInfo downloads) {
        super(name);
        this.rules = rules == null ? null : (ArrayList<Rules>) rules.clone();
        this.url = url;
        this.natives = natives == null ? null : (Natives) natives.clone();
        this.extract = extract == null ? null : (Extract) extract.clone();
    }

    /**
     * is the library allowed to load.
     *
     * @return
     */
    @Override
    public boolean allow() {
        if (rules == null)
            return true;
        boolean allowed = false;
        for (Rules rule : rules) {
            String action = rule.action();
            if (action != null)
                allowed = "allow".equals(action);
        }
        return allowed;
    }

    private String formatArch(String nati) {
        return nati == null ? "" : nati.replace("${arch}", Platform.getPlatform().getBit());
    }

    private String getNative() {
        switch (OS.os()) {
        case WINDOWS:
            return formatArch(natives.windows);
        case OSX:
            return formatArch(natives.osx);
        default:
            return formatArch(natives.linux);
        }
    }

    @Override
    public boolean isRequiredToUnzip() {
        return natives != null && allow();
    }

    public String formatName() {
        String[] s = name.split(":");
        if (s.length < 3)
            return null;
        String last = s[s.length - 1];
        int separator = last.indexOf('@');
        String extension = separator < 0 ? "jar" : last.substring(separator + 1);
        String version = s[2].split("@", 2)[0];
        StringBuilder sb = new StringBuilder(s[0].replace('.', '/')).append('/').append(s[1])
            .append('/').append(version).append('/').append(s[1]).append('-').append(version);
        if (natives != null)
            sb.append('-').append(getNative());
        else if (s.length > 3)
            sb.append('-').append(separator < 0 ? last : last.substring(0, separator));
        return sb.append('.').append(extension).toString();
    }

    @Override
    public File getFilePath(File gameDir) {
        LibraryDownloadInfo info = getDownloadInfo();
        if (info == null)
            return null;
        return new File(gameDir, "libraries/" + info.path);
    }

    @Override
    public Extract getDecompressExtractRules() {
        return extract == null ? new Extract() : extract;
    }

    public LibraryDownloadInfo getDownloadInfo() {
        if (downloads == null)
            downloads = new LibrariesDownloadInfo();
        LibraryDownloadInfo info;
        if (natives != null) {
            if (downloads.classifiers == null)
                downloads.classifiers = new HashMap<>();
            if (!downloads.classifiers.containsKey(getNative()))
                downloads.classifiers.put(getNative(), info = new LibraryDownloadInfo());
            else
                info = downloads.classifiers.get(getNative());
        } else if (downloads.artifact == null)
            downloads.artifact = info = new LibraryDownloadInfo();
        else
            info = downloads.artifact;
        if (StrUtils.isBlank(info.path)) {
            info.path = formatName();
            if (info.path == null)
                return null;
        }
        if (info.sha1 == null)
            info.sha1 = sha1;
        if (info.size == 0)
            info.size = size;
        info.forgeURL = this.url;
        return info;
    }
}
