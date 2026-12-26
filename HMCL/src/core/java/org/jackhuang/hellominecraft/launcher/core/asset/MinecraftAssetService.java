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
package org.jackhuang.hellominecraft.launcher.core.asset;

import com.google.gson.JsonSyntaxException;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collection;
import java.util.Map;
import org.jackhuang.hellominecraft.util.C;
import org.jackhuang.hellominecraft.launcher.core.service.IMinecraftAssetService;
import org.jackhuang.hellominecraft.launcher.core.service.IMinecraftService;
import org.jackhuang.hellominecraft.launcher.core.version.AssetIndexDownloadInfo;
import org.jackhuang.hellominecraft.launcher.core.version.MinecraftVersion;
import org.jackhuang.hellominecraft.launcher.core.GameException;
import org.jackhuang.hellominecraft.util.func.BiFunction;
import org.jackhuang.hellominecraft.util.logging.HMCLog;
import org.jackhuang.hellominecraft.util.tasks.Task;
import org.jackhuang.hellominecraft.util.tasks.TaskWindow;
import org.jackhuang.hellominecraft.util.tasks.download.FileDownloadTask;
import org.jackhuang.hellominecraft.util.system.FileUtils;
import org.jackhuang.hellominecraft.util.system.IOUtils;
import org.jackhuang.hellominecraft.util.tasks.TaskInfo;

/**
 *
 * @author huangyuhui
 */
public class MinecraftAssetService extends IMinecraftAssetService {

    public MinecraftAssetService(IMinecraftService service) {
        super(service);
    }

    @Override
    public Task downloadAssets(final String mcVersion) {
        return downloadAssets(service.version().getVersionById(mcVersion));
    }

    public Task downloadAssets(final MinecraftVersion mv) {
        if (mv == null)
            return null;
        return IAssetsHandler.ASSETS_HANDLER.getList(mv, service.asset()).after(IAssetsHandler.ASSETS_HANDLER.getDownloadTask(service.getDownloadType().getProvider()));
    }

    @Override
    public boolean refreshAssetsIndex(String id) {
        MinecraftVersion mv = service.version().getVersionById(id);
        if (mv == null)
            return false;
        return downloadMinecraftAssetsIndexAsync(mv.getAssetsIndex());
    }

    @Override
    public Task downloadMinecraftAssetsIndex(AssetIndexDownloadInfo assets) {
        File index = new File(getAssets(), "indexes/" + assets.getId() + ".json");
        return new FileDownloadTask(assets.getUrl(service.getDownloadType()), index, assets.sha1)
            .setFailedCallbackReturnsNewURL(attempt -> assets.getUrl(attempt < 2 ? service.getDownloadType()
                : org.jackhuang.hellominecraft.launcher.core.download.DownloadType.Mojang))
            .setTag(index.getName());
    }

    @Override
    public boolean downloadMinecraftAssetsIndexAsync(AssetIndexDownloadInfo assets) {
        return TaskWindow.execute(downloadMinecraftAssetsIndex(assets));
    }

    @Override
    public File getAssets() {
        return new File(service.baseDirectory(), "assets");
    }

    @Override
    public File getAssetObject(String assetVersion, String name) throws IOException {
        File assetsDir = getAssets();
        File indexDir = new File(assetsDir, "indexes");
        File objectsDir = new File(assetsDir, "objects");
        File indexFile = new File(indexDir, assetVersion + ".json");
        try {
            AssetsIndex index = (AssetsIndex) C.GSON.fromJson(FileUtils.read(indexFile, "UTF-8"), AssetsIndex.class);

            if (index == null || !index.getFileMap().containsKey(name))
                return null;
            String hash = index.getFileMap().get(name).getHash();
            return new File(objectsDir, hash.substring(0, 2) + "/" + hash);
        } catch (JsonSyntaxException e) {
            throw new IOException("Assets file format malformed.", e);
        }
    }

    @Override
    public void ensureAssets(MinecraftVersion version) throws GameException {
        AssetIndexDownloadInfo assetIndex = version.getAssetsIndex();
        File indexFile = new File(getAssets(), "indexes/" + assetIndex.getId() + ".json");
        AssetsIndex index = readAssetIndex(indexFile);
        if (indexFile.exists() && (index == null || !assetIndex.matches(indexFile))) {
            if (!downloadMinecraftAssetsIndexAsync(assetIndex))
                throw new GameException(C.i18n("launch.assets_repair_failed"));
            index = readAssetIndex(indexFile);
        }
        if (!hasAssetFiles(index)) {
            if (!TaskWindow.execute(downloadAssets(version)) || !hasAssetFiles(readAssetIndex(indexFile)))
                throw new GameException(C.i18n("launch.assets_repair_failed"));
        }
    }

    private AssetsIndex readAssetIndex(File indexFile) {
        if (!indexFile.isFile())
            return null;
        try {
            AssetsIndex index = C.GSON.fromJson(FileUtils.read(indexFile, "UTF-8"), AssetsIndex.class);
            if (index == null || index.getFileMap() == null)
                return null;
            for (AssetsObject object : index.getFileMap().values())
                if (object == null || object.getHash() == null || object.getHash().length() != 40)
                    return null;
            return index;
        } catch (IOException | JsonSyntaxException e) {
            return null;
        }
    }

    private final Map<String, Long> verifiedAssets = new java.util.HashMap<>();

    private synchronized boolean hasAssetFiles(AssetsIndex index) throws GameException {
        if (index == null)
            return false;
        File assetsDir = getAssets();
        File objectDir = new File(assetsDir, "objects");
        for (AssetsObject object : index.getFileMap().values()) {
            String hash = object.getHash();
            File file = new File(new File(objectDir, hash.substring(0, 2)), hash);
            if (!file.isFile() || (object.getSize() > 0 && file.length() != object.getSize()))
                return false;
            long modified = file.lastModified();
            if (modified != 0 && Long.valueOf(modified).equals(verifiedAssets.get(hash)))
                continue;
            try (java.io.FileInputStream input = new java.io.FileInputStream(file)) {
                if (!hash.equalsIgnoreCase(org.jackhuang.hellominecraft.util.code.DigestUtils.sha1Hex(input)))
                    return false;
                verifiedAssets.put(hash, modified);
            } catch (IOException e) {
                throw new GameException("Unable to verify " + file, e);
            }
        }
        return true;
    }

    private File reconstructAssets(AssetIndexDownloadInfo assetIndex) {
        File assetsDir = getAssets();
        File indexDir = new File(assetsDir, "indexes");
        File objectDir = new File(assetsDir, "objects");
        String assetVersion = assetIndex.getId();
        File indexFile = new File(indexDir, assetVersion + ".json");
        File virtualRoot = new File(new File(assetsDir, "virtual"), assetVersion);

        if (!indexFile.isFile()) {
            HMCLog.warn("No assets index file " + virtualRoot + "; can't reconstruct assets");
            return assetsDir;
        }

        try {
            String assetIndexContent = FileUtils.read(indexFile, "UTF-8");
            AssetsIndex index = (AssetsIndex) C.GSON.fromJson(assetIndexContent, AssetsIndex.class);

            if (index == null)
                return assetsDir;
            if (!index.isVirtual())
                return assetsDir;
            if (index.isVirtual()) {
                int cnt = 0;
                HMCLog.log("Reconstructing virtual assets folder at " + virtualRoot);
                int tot = index.getFileMap().entrySet().size();
                for (Map.Entry entry : index.getFileMap().entrySet()) {
                    File target = new File(virtualRoot, (String) entry.getKey());
                    File original = new File(new File(objectDir, ((AssetsObject) entry.getValue()).getHash().substring(0, 2)), ((AssetsObject) entry.getValue()).getHash());
                    if (original.exists()) {
                        cnt++;
                        if (!target.isFile() || target.length() != original.length())
                            FileUtils.copyFile(original, target);
                    }
                }
                // If the scale new format existent file is lower then 0.1, use the old format.
                if (cnt * 10 < tot)
                    return assetsDir;
            }
        } catch (IOException | JsonSyntaxException e) {
            HMCLog.warn("Failed to create virutal assets.", e);
        }

        return virtualRoot;
    }

    public final BiFunction<MinecraftVersion, Boolean, String> ASSET_PROVIDER_IMPL =
            (version, allow) -> reconstructAssets(version.getAssetsIndex()).getAbsolutePath();
}
