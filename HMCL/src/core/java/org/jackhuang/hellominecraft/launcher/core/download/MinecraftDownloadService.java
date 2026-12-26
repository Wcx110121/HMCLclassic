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
package org.jackhuang.hellominecraft.launcher.core.download;

import com.google.gson.JsonSyntaxException;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import org.jackhuang.hellominecraft.launcher.core.GameException;
import org.jackhuang.hellominecraft.launcher.core.service.IMinecraftDownloadService;
import org.jackhuang.hellominecraft.launcher.core.service.IMinecraftService;
import org.jackhuang.hellominecraft.launcher.core.version.GameDownloadInfo;
import org.jackhuang.hellominecraft.launcher.core.version.IMinecraftLibrary;
import org.jackhuang.hellominecraft.launcher.core.version.LibraryDownloadInfo;
import org.jackhuang.hellominecraft.launcher.core.version.MinecraftVersion;
import org.jackhuang.hellominecraft.util.C;
import org.jackhuang.hellominecraft.util.system.FileUtils;
import org.jackhuang.hellominecraft.util.tasks.Task;
import org.jackhuang.hellominecraft.util.tasks.TaskInfo;
import org.jackhuang.hellominecraft.util.tasks.download.FileDownloadTask;

/**
 *
 * @author huangyuhui
 */
public class MinecraftDownloadService extends IMinecraftDownloadService {

    public MinecraftDownloadService(IMinecraftService service) {
        super(service);
    }

    @Override
    public List<DownloadLibraryJob> getDownloadLibraries(MinecraftVersion mv) throws GameException {
        ArrayList<DownloadLibraryJob> downloadLibraries = new ArrayList<>();
        if (mv == null)
            return downloadLibraries;
        MinecraftVersion v = mv.resolve(service.version());
        for (IMinecraftLibrary library : v.getLibraries()) {
            if (library == null || !library.allow())
                continue;
            LibraryDownloadInfo info = library.getDownloadInfo();
            if (info == null)
                continue;
            File target = library.getFilePath(service.baseDirectory());
            if (info.matches(target))
                continue;
            String url = info.getUrl(service.getDownloadType());
            if (url == null)
                throw new GameException("Missing download URL for " + library.name);
            downloadLibraries.add(new DownloadLibraryJob(library, url, target));
        }
        return downloadLibraries;
    }

    @Override
    public Task downloadMinecraft(String id) {
        return downloadVersion(id, true);
    }

    @Override
    public Task downloadMinecraftVersionJson(String id) {
        return downloadVersion(id, false);
    }

    private Task downloadVersion(final String id, final boolean withClient) {
        return new TaskInfo(withClient ? "Download Minecraft " + id : "Download Minecraft JSON " + id) {
            private volatile Task activeDownload;

            @Override
            public boolean abort() {
                super.abort();
                Task task = activeDownload;
                if (task != null)
                    task.abort();
                return true;
            }

            private void download(Task task) throws Throwable {
                activeDownload = task;
                try {
                    checkCancelled();
                    task.setProgressProviderListener(ppl).executeTask();
                    checkCancelled();
                } finally {
                    activeDownload = null;
                }
            }

            private void checkCancelled() throws InterruptedException {
                if (isAborted() || Thread.currentThread().isInterrupted())
                    throw new InterruptedException("Download cancelled");
            }

            @Override
            public void executeTask() throws Throwable {
                if (!MinecraftVersion.isValidFolderName(id))
                    throw new IOException("Invalid version name: " + id);
                DownloadType source = service.getDownloadType();
                MinecraftRemoteVersion remote = findVersion(id, source);
                Path base = service.baseDirectory().toPath();
                Files.createDirectories(base);
                Path stage = Files.createTempDirectory(base, ".hmcl-version-");
                Path metadata = stage.resolve(id + ".json");
                Path client = stage.resolve(id + ".jar");
                Path oldMetadata = stage.resolve("previous.json");
                try {
                    download(new FileDownloadTask(remote.getUrl(source), metadata.toFile(), remote.sha1)
                        .setFailedCallbackReturnsNewURL(attempt -> remote.getUrl(alternateSource(source, attempt))));
                    MinecraftVersion version = readVersion(metadata, id);
                    if (withClient)
                        download(downloadMinecraftJar(version, client.toFile()));
                    checkCancelled();
                    synchronized (MinecraftDownloadService.this) {
                        Path folder = base.resolve("versions").resolve(id);
                        Files.createDirectories(folder);
                        Path targetMetadata = folder.resolve(id + ".json");
                        if (withClient && Files.isRegularFile(targetMetadata))
                            Files.copy(targetMetadata, oldMetadata);
                        move(metadata, targetMetadata);
                        if (withClient) {
                            try {
                                move(client, folder.resolve(id + ".jar"));
                            } catch (IOException error) {
                                if (Files.exists(oldMetadata))
                                    move(oldMetadata, targetMetadata);
                                else
                                    Files.deleteIfExists(targetMetadata);
                                throw error;
                            }
                        }
                    }
                } finally {
                    FileUtils.deleteDirectoryQuietly(stage.toFile());
                }
            }
        };
    }

    private static void move(Path source, Path target) throws IOException {
        Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    private static MinecraftVersion readVersion(Path metadata, String id) throws IOException {
        try {
            MinecraftVersion version = C.GSON.fromJson(FileUtils.read(metadata.toFile(), "UTF-8"), MinecraftVersion.class);
            if (version == null || !id.equals(version.id) || version.mainClass == null)
                throw new IOException("Missing or invalid Minecraft metadata for " + id);
            return version;
        } catch (JsonSyntaxException e) {
            throw new IOException("Invalid Minecraft metadata for " + id, e);
        }
    }

    private MinecraftRemoteVersion findVersion(String id, DownloadType source) throws Exception {
        Exception sourceFailure = null;
        for (DownloadType candidate : new DownloadType[] {source, alternateSource(source, 2)}) {
            try {
                for (MinecraftRemoteVersion version : MinecraftRemoteVersions.getRemoteVersions(candidate).justDo())
                    if (id.equals(version.id))
                        return version;
            } catch (Exception e) {
                sourceFailure = e;
            }
        }
        throw new IOException("Cannot find " + id + " in the Minecraft version manifest", sourceFailure);
    }

    private static DownloadType alternateSource(DownloadType source, int attempt) {
        if (attempt / 2 % 2 == 0)
            return source;
        return source == DownloadType.Mojang ? DownloadType.BMCL : DownloadType.Mojang;
    }

    @Override
    public Task downloadMinecraftJar(MinecraftVersion version, File file) {
        GameDownloadInfo info = version.getClientDownloadInfo();
        DownloadType source = service.getDownloadType();
        return new FileDownloadTask(info.getUrl(source), file, info.sha1)
            .setFailedCallbackReturnsNewURL(attempt -> info.getUrl(alternateSource(source, attempt)))
            .setTag(version.id + ".jar");
    }
}
