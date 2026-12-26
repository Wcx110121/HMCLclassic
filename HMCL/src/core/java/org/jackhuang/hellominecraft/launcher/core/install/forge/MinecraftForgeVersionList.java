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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jackhuang.hellominecraft.util.C;
import org.jackhuang.hellominecraft.util.ArrayUtils;
import org.jackhuang.hellominecraft.launcher.core.download.DownloadType;
import org.jackhuang.hellominecraft.util.StrUtils;
import org.jackhuang.hellominecraft.launcher.core.install.InstallerVersionList;
import org.jackhuang.hellominecraft.launcher.core.install.InstallerVersionNewerComparator;
import org.jackhuang.hellominecraft.util.tasks.Task;
import org.jackhuang.hellominecraft.util.tasks.TaskInfo;
import org.jackhuang.hellominecraft.util.tasks.download.HTTPGetTask;

/**
 *
 * @author huangyuhui
 */
public class MinecraftForgeVersionList extends InstallerVersionList {

    private static volatile MinecraftForgeVersionList instance;

    public static MinecraftForgeVersionList getInstance() {
        if (instance == null)
            instance = new MinecraftForgeVersionList();
        return instance;
    }

    public MinecraftForgeVersionRoot root;
    public Map<String, List<InstallerVersion>> versionMap;
    public List<InstallerVersion> versions;

    @Override
    public Task refresh(String[] needed) {
        return new TaskInfo(C.i18n("install.forge.get_list")) {
            HTTPGetTask task = new HTTPGetTask(DownloadType.getSuggestedDownloadType().getProvider().getParsedDownloadURL(C.URL_FORGE_LIST));

            @Override
            public Collection<Task> getDependTasks() {
                return Arrays.asList(task);
            }

            @Override
            public void executeTask() throws Throwable {
                if (!areDependTasksSucceeded)
                    return;
                String s = task.getResult();
                if (StrUtils.isBlank(s))
                    throw new IllegalStateException("Empty Forge version list");

                versionMap = new HashMap<>();
                versions = new ArrayList<>();
                final String webpath = "https://maven.minecraftforge.net/net/minecraftforge/forge/";
                Matcher m = Pattern.compile("<version>([^<]+)</version>").matcher(s);
                while (m.find()) {
                    String dir = m.group(1).trim();
                    int dash = dir.indexOf('-');
                    if (dash <= 0)
                        continue;
                    String rawMc = dir.substring(0, dash);
                    String formatted = StrUtils.formatVersion(rawMc);
                    String mcver = formatted == null ? rawMc : formatted;
                    String forgever = dir.substring(dash + 1);
                    InstallerVersion iv = new InstallerVersion(forgever, mcver);
                    String url = DownloadType.getSuggestedDownloadType().getProvider().getParsedDownloadURL(
                            webpath + dir + "/forge-" + dir + "-installer.jar");
                    iv.installer = url;
                    iv.universal = url;
                    ArrayUtils.tryGetMapWithList(versionMap, mcver).add(iv);
                    versions.add(iv);
                }
                if (versions.isEmpty())
                    throw new IllegalStateException("No Forge version found");

                for (List<InstallerVersion> al : versionMap.values())
                    Collections.sort(al, new InstallerVersionNewerComparator());
                Collections.sort(versions, new InstallerVersionComparator());
            }
        };
    }

    @Override
    public List<InstallerVersion> getVersionsImpl(String mcVersion) {
        if (versions == null || versionMap == null)
            return null;
        if (StrUtils.isBlank(mcVersion))
            return versions;
        List c = versionMap.get(mcVersion);
        if (c == null)
            return java.util.Collections.emptyList();
        Collections.sort(c, InstallerVersionComparator.INSTANCE);
        return c;
    }

    @Override
    public String getName() {
        return "Forge - MinecraftForge Offical Site";
    }
}
