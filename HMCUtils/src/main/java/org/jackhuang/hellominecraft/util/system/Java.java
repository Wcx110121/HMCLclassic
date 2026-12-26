/*
 * Hello Minecraft!.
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
package org.jackhuang.hellominecraft.util.system;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.jackhuang.hellominecraft.util.C;
import org.jackhuang.hellominecraft.util.logging.HMCLog;

/**
 *
 * @author huangyuhui
 */
public class Java {

    public static final List<Java> JAVA;

    static {
        List<Java> temp = new ArrayList<>();
        temp.add(new Java("Default", System.getProperty("java.home")));
        temp.add(new Java("Custom", null));
        if (OS.os() == OS.WINDOWS)
            temp.addAll(Java.queryAllJavaHomeInWindowsByReg());
        if (OS.os() == OS.OSX)
            temp.addAll(Java.queryAllJDKInMac());
        addRuntime(temp, System.getenv("JAVA_HOME"));
        String path = System.getenv("PATH");
        if (path != null)
            for (String entry : path.split(java.util.regex.Pattern.quote(File.pathSeparator))) {
                File bin = new File(entry.replace("\"", ""));
                if ("bin".equalsIgnoreCase(bin.getName()))
                    addRuntime(temp, bin.getAbsoluteFile().getParent());
            }
        File user = new File(System.getProperty("user.home"));
        scanRuntimes(temp, new File(user, ".jdks"));
        scanRuntimes(temp, new File(user, "Tools"));
        scanRuntimes(temp, new File(user, ".sdkman/candidates/java"));
        if (OS.os() == OS.WINDOWS) {
            for (String root : new String[] { System.getenv("ProgramFiles"), System.getenv("ProgramFiles(x86)") })
                if (root != null)
                    for (String vendor : new String[] { "Java", "Microsoft", "Eclipse Adoptium", "AdoptOpenJDK", "Amazon Corretto", "BellSoft", "Zulu", "Semeru" })
                        scanRuntimes(temp, new File(root, vendor));
        } else if (OS.os() == OS.LINUX)
            scanRuntimes(temp, new File("/usr/lib/jvm"));
        JAVA = Collections.unmodifiableList(temp);
    }

    public static Java suggestedJava() {
        for (Java j : JAVA)
            if (j.name.startsWith("1.8") || j.name.startsWith("9"))
                return j;
        return JAVA.get(0);
    }

    String name, home;
    private JdkVersion runtime;

    private static void scanRuntimes(List<Java> runtimes, File directory) {
        File[] folders = directory.listFiles();
        if (folders != null)
            for (File folder : folders)
                if (folder.isDirectory())
                    addRuntime(runtimes, folder.getPath());
    }

    private static void addRuntime(List<Java> runtimes, String home) {
        if (home == null || !new File(IOUtils.getJavaDir(home)).isFile())
            return;
        try {
            File canonical = new File(home).getCanonicalFile();
            for (Java runtime : runtimes)
                if (runtime.home != null && canonical.equals(new File(runtime.home).getCanonicalFile()))
                    return;
            runtimes.add(new Java("runtime:" + canonical.getPath(), canonical.getPath()));
        } catch (IOException e) {
            HMCLog.warn("Could not locate Java at " + home, e);
        }
    }

    public static File managedHome(int major) {
        return new File(new File(System.getProperty("user.home"), ".hmclclassic/runtimes"), "java-" + major);
    }

    public static Java forMajorVersion(int major) {
        Java best = null;
        int bestRank = -1;
        for (Java candidate : JAVA) {
            JdkVersion version = candidate.getRuntime();
            if (version == null || version.getMajorVersion() != major)
                continue;
            int rank = (version.isEarlyAccess() ? 0 : 2) + (version.getPlatform() == Platform.BIT_64 ? 1 : 0);
            if (rank > bestRank) {
                best = candidate;
                bestRank = rank;
            }
        }
        if (best != null)
            return best;
        File home = managedHome(major);
        Java managed = new Java("runtime:" + home.getPath(), home.getPath());
        JdkVersion version = managed.getRuntime();
        return version != null && version.getMajorVersion() == major ? managed : null;
    }

    public synchronized JdkVersion getRuntime() {
        if (home == null || !new File(getJava()).isFile())
            return null;
        if (runtime == null) {
            try {
                if ("Default".equals(name))
                    runtime = new JdkVersion(getJava(), System.getProperty("java.version"), Platform.getPlatform());
                else
                    runtime = JdkVersion.getJavaVersionFromExecutable(getJava());
            } catch (IOException e) {
                HMCLog.warn("Could not identify Java at " + home, e);
            }
        }
        return runtime;
    }

    public Java(String name, String home) {
        this.name = name;
        this.home = home;
    }

    public String getName() {
        return name;
    }

    public String getLocalizedName() {
        if (name.equals("Default"))
            return C.i18n("settings.java_auto");
        if (name.equals("Custom"))
            return C.i18n("settings.custom");
        if (name.startsWith("runtime:"))
            return new File(home).getName();
        return name;
    }

    public String getHome() {
        return home;
    }

    public String getJava() {
        return IOUtils.getJavaDir(getHome());
    }

    @Override
    public boolean equals(Object obj) {
        if (obj instanceof Java) {
            Java j = (Java) obj;
            return (j.getName() == null && this.getName() == null) || ((Java) obj).getName().equals(this.getName());
        } else
            return false;
    }

    @Override
    public int hashCode() {
        return name.hashCode();
    }

    /*
     * -----------------------------------
     * MAC OS X
     * -----------------------------------
     */
    public static List<Java> queryAllJDKInMac() {
        List<Java> ans = new ArrayList<>();
        File jre = new File("/Library/Internet Plug-Ins/JavaAppletPlugin.plugin/Contents/Home");
        if (jre.exists())
            ans.add(new Java("JRE", jre.getPath()));
        File f = new File("/Library/Java/JavaVirtualMachines/");
        if (f.exists())
            for (File a : f.listFiles())
                ans.add(new Java(a.getName(), new File(a, "Contents/Home").getAbsolutePath()));
        return ans;
    }

    /*
     * -----------------------------------
     * WINDOWS
     * -----------------------------------
     */
    public static List<Java> queryAllJavaHomeInWindowsByReg() {
        List<Java> ans = new ArrayList<>();
        try {
            queryJava(ans, "HKEY_LOCAL_MACHINE\\SOFTWARE\\JavaSoft\\Java Runtime Environment");
            queryJava(ans, "HKEY_LOCAL_MACHINE\\SOFTWARE\\JavaSoft\\Java Development Kit");
        } catch (IOException | InterruptedException ex) {
            HMCLog.err("Faield to query java", ex);
        }
        return ans;
    }

    private static void queryJava(List<Java> ans, String location) throws IOException, InterruptedException {
        for (String java : queryRegSubFolders(location)) {
            int s = 0;
            for (char c : java.toCharArray())
                if (c == '.')
                    ++s;
            if (s <= 1)
                continue;
            String javahome = queryRegValue(java, "JavaHome");
            if (javahome != null)
                ans.add(new Java(java.substring(location.length()), javahome));
        }
    }

    private static List<String> queryRegSubFolders(String location) throws IOException, InterruptedException {
        String[] cmd = new String[] { "cmd", "/c", "reg", "query", location };
        List<String> l = IOUtils.readProcessByInputStream(cmd);
        List<String> ans = new ArrayList<>();
        for (String line : l)
            if (line.startsWith(location) && !line.equals(location))
                ans.add(line);
        return ans;
    }

    private static String queryRegValue(String location, String name) throws IOException, InterruptedException {
        String[] cmd = new String[] { "cmd", "/c", "reg", "query", location, "/v", name };
        List<String> l = IOUtils.readProcessByInputStream(cmd);
        boolean last = false;
        for (String s : l) {
            if (s.trim().isEmpty())
                continue;
            if (last == true && s.trim().startsWith(name)) {
                int begins = s.indexOf(name);
                if (begins > 0) {
                    s = s.substring(begins + name.length());
                    begins = s.indexOf("REG_SZ");
                    if (begins > 0) {
                        s = s.substring(begins + "REG_SZ".length());
                        return s.trim();
                    }
                }
            }
            if (s.trim().equals(location))
                last = true;
        }
        return null;
    }

}
