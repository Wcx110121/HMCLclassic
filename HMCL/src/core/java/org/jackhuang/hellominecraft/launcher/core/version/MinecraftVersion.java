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

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.annotations.SerializedName;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jackhuang.hellominecraft.util.C;
import org.jackhuang.hellominecraft.launcher.core.GameException;
import org.jackhuang.hellominecraft.launcher.core.service.IMinecraftProvider;
import org.jackhuang.hellominecraft.launcher.core.asset.AssetsIndex;
import java.util.LinkedHashMap;
import org.jackhuang.hellominecraft.util.StrUtils;
import org.jackhuang.hellominecraft.util.Utils;

/**
 *
 * @author huangyuhui
 */
public class MinecraftVersion implements Cloneable, Comparable<MinecraftVersion> {

    @SerializedName("arguments")
    public JsonObject arguments;
    @SerializedName("logging")
    public JsonObject logging;
    @SerializedName("complianceLevel")
    public int complianceLevel;

    public static boolean isValidFolderName(String name) {
        return !StrUtils.isBlank(name) && name.equals(name.trim()) && !name.endsWith(".")
            && !name.matches(".*[<>:\\\"/\\\\|?*\\p{Cntrl}].*")
            && !name.matches("(?i)(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])(\\..*)?");
    }

    @SerializedName("minecraftArguments")
    public String minecraftArguments;
    @SerializedName("mainClass")
    public String mainClass;
    @SerializedName("time")
    public String time;
    @SerializedName("id")
    public String id;
    @SerializedName("type")
    public String type;
    @SerializedName("processArguments")
    public String processArguments;
    @SerializedName("releaseTime")
    public String releaseTime;
    @SerializedName("jar")
    public String jar;
    @SerializedName("inheritsFrom")
    public String inheritsFrom;
    @SerializedName("runDir")
    public String runDir;
    @SerializedName("assets")
    protected String assets;
    @SerializedName("minimumLauncherVersion")
    public int minimumLauncherVersion;
    @SerializedName("hidden")
    public boolean hidden;
    @SerializedName("assetIndex")
    public AssetIndexDownloadInfo assetIndex;
    @SerializedName("downloads")
    private Map<String, GameDownloadInfo> downloads;
    @SerializedName("libraries")
    public ArrayList<MinecraftLibrary> libraries;
    @SerializedName("javaVersion")
    private JavaVersion javaVersion;

    private static final class JavaVersion {
        @SerializedName("majorVersion")
        int majorVersion;
    }

    private static final Pattern RELEASE_NUMBER = Pattern.compile("^1\\.(\\d{1,3})(?:\\.(\\d{1,3}))?(?:$|[-_])");

    public int getRequiredJavaMajor(IMinecraftProvider provider) {
        Set<String> visited = new HashSet<>();
        MinecraftVersion base = this;
        while (base.javaVersion == null || base.javaVersion.majorVersion <= 0) {
            if (!visited.add(base.id))
                break;
            String parentId = base.inheritsFrom != null ? base.inheritsFrom : base.jar;
            MinecraftVersion parent = parentId == null ? null : provider.getVersionById(parentId);
            if (parent == null || visited.contains(parent.id))
                break;
            base = parent;
        }
        if (base.javaVersion != null && base.javaVersion.majorVersion > 0)
            return base.javaVersion.majorVersion;

        String versionId = base.inheritsFrom != null ? base.inheritsFrom : base.id;
        if (versionId != null && versionId.matches("2[6-9]\\.\\d+.*"))
            return 25;
        Matcher number = RELEASE_NUMBER.matcher(versionId == null ? "" : versionId);
        if (number.lookingAt()) {
            int minor = Integer.parseInt(number.group(1));
            int patch = number.group(2) == null ? 0 : Integer.parseInt(number.group(2));
            if (minor > 20 || (minor == 20 && patch >= 5))
                return 21;
            if (minor >= 18)
                return 17;
            if (minor == 17)
                return 16;
        }
        return 8;
    }

    public MinecraftVersion() {
    }

    public MinecraftVersion(String minecraftArguments, String mainClass, String time, String id, String type, String processArguments, String releaseTime, String assets, String jar, String inheritsFrom, String runDir, int minimumLauncherVersion, List<MinecraftLibrary> libraries, boolean hidden, Map<String, GameDownloadInfo> downloads, AssetIndexDownloadInfo assetIndexDownloadInfo) {
        this();
        this.minecraftArguments = minecraftArguments;
        this.mainClass = mainClass;
        this.time = time;
        this.id = id;
        this.type = type;
        this.processArguments = processArguments;
        this.releaseTime = releaseTime;
        this.assets = assets;
        this.jar = jar;
        this.inheritsFrom = inheritsFrom;
        this.minimumLauncherVersion = minimumLauncherVersion;
        this.hidden = hidden;
        this.runDir = runDir;
        if (assetIndexDownloadInfo == null)
            this.assetIndex = null;
        else
            this.assetIndex = (AssetIndexDownloadInfo) assetIndexDownloadInfo.clone();
        if (libraries == null)
            this.libraries = new ArrayList<>();
        else {
            this.libraries = new ArrayList<>(libraries.size());
            for (MinecraftLibrary library : libraries)
                if (library != null)
                    this.libraries.add((MinecraftLibrary) library.clone());
        }
        if (downloads == null)
            this.downloads = null;
        else {
            this.downloads = new HashMap<>(downloads.size());
            for (Map.Entry<String, GameDownloadInfo> entry : downloads.entrySet())
                this.downloads.put(entry.getKey(), (GameDownloadInfo) entry.getValue().clone());
        }
    }

    @Override
    public Object clone() {
        try {
            MinecraftVersion mv = (MinecraftVersion) super.clone();
            mv.libraries = mv.libraries == null ? new ArrayList<>() : new ArrayList<>(mv.libraries);
            return mv;
        } catch (CloneNotSupportedException ex) {
            throw new InternalError();
        }
    }

    public MinecraftVersion resolve(IMinecraftProvider provider) throws GameException {
        return resolve(provider, new HashSet<>());
    }

    protected MinecraftVersion resolve(IMinecraftProvider provider, Set<String> resolvedSoFar) throws GameException {
        if (inheritsFrom == null)
            return this;
        if (!resolvedSoFar.add(id))
            throw new GameException(C.i18n("launch.circular_dependency_versions"));

        MinecraftVersion parent = provider.getVersionById(inheritsFrom);
        if (parent == null) {
            if (provider.install(inheritsFrom, t -> t.hidden = true))
                parent = provider.getVersionById(inheritsFrom);
            if (parent == null)
                throw new GameException("Missing parent Minecraft version: " + inheritsFrom);
        }
        parent = parent.resolve(provider, resolvedSoFar);
        MinecraftVersion result = new MinecraftVersion(
            this.minecraftArguments != null ? this.minecraftArguments : parent.minecraftArguments,
            this.mainClass != null ? this.mainClass : parent.mainClass,
            this.time, this.id, this.type == null ? parent.type : this.type, parent.processArguments, this.releaseTime,
            this.assets != null ? this.assets : parent.assets,
            this.jar != null ? this.jar : (parent.jar == null ? parent.id : parent.jar),
            null, this.runDir, parent.minimumLauncherVersion,
            mergeLibraries(this.libraries, parent.libraries), this.hidden,
            this.downloads != null ? this.downloads : parent.downloads,
            this.assetIndex != null ? this.assetIndex : parent.assetIndex);
        result.javaVersion = this.javaVersion != null ? this.javaVersion : parent.javaVersion;
        result.arguments = mergeArguments(parent.arguments, arguments);
        result.logging = logging != null ? logging : parent.logging;
        result.complianceLevel = Math.max(complianceLevel, parent.complianceLevel);

        return result;
    }

    private static List<MinecraftLibrary> mergeLibraries(List<MinecraftLibrary> child, List<MinecraftLibrary> parent) {
        Map<String, MinecraftLibrary> result = new LinkedHashMap<>();
        for (List<MinecraftLibrary> libraries : java.util.Arrays.asList(child, parent))
            if (libraries != null)
                for (MinecraftLibrary library : libraries)
                    if (library != null && library.allow()) {
                        String[] parts = library.name.split(":", 4);
                        String key = parts.length >= 3 ? parts[0] + ":" + parts[1] + ":" + (parts.length == 4 ? parts[3] : "") : library.name;
                        if (!result.containsKey(key))
                            result.put(key, library);
                    }
        return new ArrayList<>(result.values());
    }

    private static JsonObject mergeArguments(JsonObject parent, JsonObject child) {
        if (parent == null || child == null)
            return child == null ? parent : child;
        JsonObject result = new JsonObject();
        for (Map.Entry<String, JsonElement> entry : parent.entrySet())
            result.add(entry.getKey(), entry.getValue());
        for (Map.Entry<String, JsonElement> entry : child.entrySet()) {
            String key = entry.getKey();
            JsonArray combined = new JsonArray();
            if (parent.has(key))
                combined.addAll(parent.getAsJsonArray(key));
            combined.addAll(entry.getValue().getAsJsonArray());
            result.add(key, combined);
        }
        return result;
    }

    public File getJar(File gameDir) {
        String jarId = this.jar == null ? this.id : this.jar;
        return new File(gameDir, "versions/" + jarId + "/" + jarId + ".jar");
    }

    public File getJar(File gameDir, String suffix) {
        String jarId = this.jar == null ? this.id : this.jar;
        return new File(gameDir, "versions/" + jarId + "/" + jarId + suffix + ".jar");
    }

    public File getNatives(File gameDir) {
        return new File(gameDir, "versions/" + id + "/" + id
                                 + "-natives");
    }

    public boolean isAllowedToUnpackNatives() {
        return true;
    }

    @Override
    public int compareTo(MinecraftVersion o) {
        return StrUtils.compareVersion(id, o.id);
    }

    public AssetIndexDownloadInfo getAssetsIndex() {
        if (assetIndex == null)
            assetIndex = new AssetIndexDownloadInfo((String) Utils.firstNonNull(assets, AssetsIndex.DEFAULT_ASSET_NAME));
        return assetIndex;
    }

    public GameDownloadInfo getClientDownloadInfo() {
        if (downloads == null)
            downloads = new HashMap<>();
        if (!downloads.containsKey("client"))
            downloads.put("client", new GameDownloadInfo());
        GameDownloadInfo i = downloads.get("client");
        if (i.id == null)
            i.id = id;
        return i;
    }

    public Set<IMinecraftLibrary> getLibraries() {
        return libraries == null ? new HashSet() : new HashSet(libraries);
    }
}
