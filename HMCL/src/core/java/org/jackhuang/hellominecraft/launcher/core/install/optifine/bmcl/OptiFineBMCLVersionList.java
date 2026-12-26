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
package org.jackhuang.hellominecraft.launcher.core.install.optifine.bmcl;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jackhuang.hellominecraft.util.C;
import org.jackhuang.hellominecraft.util.ArrayUtils;
import org.jackhuang.hellominecraft.launcher.core.install.InstallerVersionList;
import org.jackhuang.hellominecraft.launcher.core.install.optifine.OptiFineVersion;
import org.jackhuang.hellominecraft.util.StrUtils;
import org.jackhuang.hellominecraft.util.tasks.Task;
import org.jackhuang.hellominecraft.util.tasks.TaskInfo;
import org.jackhuang.hellominecraft.util.tasks.download.HTTPGetTask;

/**
 *
 * @author huangyuhui
 */
public class OptiFineBMCLVersionList extends InstallerVersionList {

    private static OptiFineBMCLVersionList instance;

    public static OptiFineBMCLVersionList getInstance() {
        if (null == instance)
            instance = new OptiFineBMCLVersionList();
        return instance;
    }

    public ArrayList<OptiFineVersion> root;
    public Map<String, List<InstallerVersion>> versionMap;
    public List<InstallerVersion> versions;

    @Override
    public Task refresh(String[] needed) {
        return new TaskInfo(C.i18n("install.optifine.get_list")) {
            HTTPGetTask task = new HTTPGetTask("https://bmclapi2.bangbang93.com/optifine/versionlist");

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
                    throw new IllegalStateException("Empty OptiFine version list");

                versionMap = new HashMap<>();
                versions = new ArrayList<>();
                root = new ArrayList<>();
                Set<String> seen = new HashSet<>();
                JsonArray array = new JsonParser().parse(s).getAsJsonArray();
                for (JsonElement el : array) {
                    if (!el.isJsonObject())
                        continue;
                    JsonObject o = el.getAsJsonObject();
                    String mc = o.has("mcversion") ? o.get("mcversion").getAsString() : "";
                    String filename = o.has("filename") ? o.get("filename").getAsString() : "";
                    if (StrUtils.isBlank(mc) || StrUtils.isBlank(filename))
                        continue;
                    String ver = filename.endsWith(".jar") ? filename.substring(0, filename.length() - 4) : filename;
                    ver = ver.replace("OptiFine_", "OptiFine ");
                    String formattedMc = StrUtils.formatVersion(mc);
                    mc = formattedMc == null ? mc : formattedMc;
                    if (!seen.add(mc + "|" + ver))
                        continue;
                    OptiFineVersion v = new OptiFineVersion();
                    v.setVersion(ver);
                    v.setMCVersion(mc);
                    v.setMirror("https://optifine.net/adloadx?f=" + filename);
                    root.add(v);

                    InstallerVersion iv = new InstallerVersion(ver, mc);
                    iv.installer = iv.universal = v.getMirror();
                    ArrayUtils.tryGetMapWithList(versionMap, mc).add(iv);
                    versions.add(iv);
                }
                if (versions.isEmpty())
                    throw new IllegalStateException("No OptiFine version found");
                for (List<InstallerVersion> al : versionMap.values())
                    Collections.sort(al, InstallerVersionComparator.INSTANCE);
                Collections.sort(versions, MINECRAFT_VERSION_ORDER);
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
        return "OptiFine - BMCLAPI(By: bangbang93)";
    }

}
