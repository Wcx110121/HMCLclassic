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
package org.jackhuang.hellominecraft.launcher.core.install.optifine.vanilla;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jackhuang.hellominecraft.launcher.core.install.InstallerVersionList;
import org.jackhuang.hellominecraft.launcher.core.install.optifine.OptiFineVersion;
import org.jackhuang.hellominecraft.util.ArrayUtils;
import org.jackhuang.hellominecraft.util.C;
import org.jackhuang.hellominecraft.util.StrUtils;
import org.jackhuang.hellominecraft.util.tasks.Task;
import org.jackhuang.hellominecraft.util.tasks.TaskInfo;
import org.jackhuang.hellominecraft.util.tasks.download.HTTPGetTask;

/**
 *
 * @author huangyuhui
 */
public class OptiFineVersionList extends InstallerVersionList {

    private static OptiFineVersionList instance;

    public static OptiFineVersionList getInstance() {
        if (null == instance)
            instance = new OptiFineVersionList();
        return instance;
    }

    public ArrayList<OptiFineVersion> root = new ArrayList();
    public Map<String, List<InstallerVersion>> versionMap;
    public List<InstallerVersion> versions;

    private static final Pattern ITEM_PATTERN = Pattern.compile(
            "(<h2[^>]*>\\s*Minecraft\\s*([^<]+)</h2>)|(<tr[^>]*class=['\"][^'\"]*downloadLine[^'\"]*['\"][^>]*>(.*?)</tr>)",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private static String getCellText(String row, String cls) {
        Matcher m = Pattern.compile("<td[^>]*class=['\"][^'\"]*\\b" + cls + "\\b[^'\"]*['\"][^>]*>(.*?)</td>",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(row);
        if (!m.find())
            return null;
        String text = m.group(1).replaceAll("<[^>]+>", " ").replace("&nbsp;", " ").trim();
        return text.replaceAll("\\s+", " ");
    }

    private static String getCellLink(String row, String cls) {
        Matcher m = Pattern.compile("<td[^>]*class=['\"][^'\"]*\\b" + cls + "\\b[^'\"]*['\"][^>]*>(.*?)</td>",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(row);
        if (!m.find())
            return null;
        Matcher a = Pattern.compile("href=['\"]([^'\"]+)['\"]", Pattern.CASE_INSENSITIVE).matcher(m.group(1));
        return a.find() ? a.group(1) : null;
    }

    @Override
    public Task refresh(String[] sss) {
        return new TaskInfo(C.i18n("install.optifine.get_list")) {
            HTTPGetTask task = new HTTPGetTask("https://optifine.net/downloads");

            @Override
            public Collection<Task> getDependTasks() {
                return Arrays.asList(task);
            }

            @Override
            public void executeTask() throws Throwable {
                if (!areDependTasksSucceeded)
                    return;
                String content = task.getResult();
                if (StrUtils.isBlank(content))
                    throw new IllegalStateException("Empty OptiFine version list");
                root.clear();
                versionMap = new HashMap<>();
                versions = new ArrayList<>();
                Set<String> seen = new HashSet<>();
                String currentMc = null;
                Matcher m = ITEM_PATTERN.matcher(content);
                while (m.find()) {
                    if (m.group(2) != null) {
                        String rawMc = m.group(2).trim();
                        String formatted = StrUtils.formatVersion(rawMc);
                        currentMc = formatted == null ? rawMc : formatted;
                        continue;
                    }
                    if (currentMc == null)
                        continue;
                    String row = m.group(4);
                    String ver = getCellText(row, "colFile");
                    String mirror = getCellLink(row, "colMirror");
                    if (StrUtils.isBlank(ver) || StrUtils.isBlank(mirror))
                        continue;
                    if (mirror.startsWith("http://optifine.net/"))
                        mirror = "https://" + mirror.substring(7);
                    if (mirror.startsWith("//"))
                        mirror = "https:" + mirror;
                    else if (!mirror.startsWith("http"))
                        mirror = "https://optifine.net/" + mirror;
                    if (!seen.add(currentMc + "|" + ver))
                        continue;
                    OptiFineVersion v = new OptiFineVersion();
                    v.setVersion(ver);
                    v.setMCVersion(currentMc);
                    v.setMirror(mirror);
                    v.setDownloadLink(mirror);
                    v.setDate(getCellText(row, "colDate"));
                    root.add(v);

                    InstallerVersion iv = new InstallerVersion(ver, currentMc);
                    iv.installer = iv.universal = mirror;
                    ArrayUtils.tryGetMapWithList(versionMap, currentMc).add(iv);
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
    public String getName() {
        return "OptiFine - OptiFine Official Site";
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

}
