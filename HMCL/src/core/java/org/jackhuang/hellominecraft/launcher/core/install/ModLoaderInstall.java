package org.jackhuang.hellominecraft.launcher.core.install;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.jackhuang.hellominecraft.launcher.core.install.forge.ForgeInstaller;
import org.jackhuang.hellominecraft.launcher.core.service.IMinecraftService;
import org.jackhuang.hellominecraft.launcher.core.version.MinecraftVersion;
import org.jackhuang.hellominecraft.util.NetUtils;
import org.jackhuang.hellominecraft.util.tasks.Task;
import org.jackhuang.hellominecraft.util.tasks.TaskInfo;
import org.jackhuang.hellominecraft.util.tasks.download.FileDownloadTask;

public final class ModLoaderInstall extends TaskInfo {
    private final IMinecraftService service;
    private final String game;
    private final InstallerType type;
    private final String version;
    private volatile Task active;
    private String installedId;

    public ModLoaderInstall(IMinecraftService service, String game, InstallerType type, String version) {
        super(type.name() + " " + version);
        this.service = service;
        this.game = game;
        this.type = type;
        this.version = version;
    }

    public String getInstalledId() {
        return installedId;
    }

    @Override
    public boolean abort() {
        super.abort();
        Task task = active;
        if (task != null)
            task.abort();
        return true;
    }

    @Override
    public void executeTask() throws Throwable {
        if (!MinecraftVersion.isValidFolderName(game) || !version.matches("[a-zA-Z0-9._+-]+"))
            throw new IOException("Invalid loader version");
        MinecraftVersion base = service.version().getVersionById(game);
        if (base == null || base.inheritsFrom != null || !base.getJar(service.baseDirectory()).isFile())
            throw new IOException("Install the original Minecraft version first: " + game);
        Path directory = service.baseDirectory().toPath();
        Path download = Files.createTempFile(directory, ".hmcl-loader-", ".jar");
        try {
            if (type == InstallerType.Fabric) {
                String url = ModLoaderVersions.FABRIC + game + "/" + version + "/profile/json";
                JsonObject profile = new JsonParser().parse(NetUtils.get(url)).getAsJsonObject();
                String id = profile.get("id").getAsString();
                if (!id.equals("fabric-loader-" + version + "-" + game) || !MinecraftVersion.isValidFolderName(id)
                    || !game.equals(profile.get("inheritsFrom").getAsString())
                    || !profile.has("mainClass") || !profile.has("libraries"))
                    throw new IOException("Invalid Fabric profile");
                Path folder = service.version().versionRoot(id).toPath();
                Files.createDirectories(folder);
                Path json = folder.resolve(id + ".json");
                if (!Files.exists(json)) {
                    Files.write(download, profile.toString().getBytes("UTF-8"));
                    Files.move(download, json);
                } else {
                    JsonObject existing = new JsonParser().parse(new String(Files.readAllBytes(json), "UTF-8")).getAsJsonObject();
                    if (!existing.equals(profile))
                        throw new IOException("Existing Fabric profile differs: " + id);
                }
                installedId = id;
            } else {
                String url = type == InstallerType.NeoForge
                    ? ModLoaderVersions.NEO + version + "/neoforge-" + version + "-installer.jar"
                    : "https://maven.minecraftforge.net/net/minecraftforge/forge/" + game + "-" + version
                        + "/forge-" + game + "-" + version + "-installer.jar";
                String mirror = url.replace("https://maven.neoforged.net/releases/", "https://bmclapi2.bangbang93.com/maven/");
                String checksum;
                try {
                    checksum = NetUtils.get(url + ".sha1");
                } catch (IOException failure) {
                    if (url.equals(mirror))
                        throw failure;
                    checksum = NetUtils.get(mirror + ".sha1");
                }
                String hash = checksum.trim().split("\\s+")[0];
                if (!hash.matches("[a-fA-F0-9]{40}"))
                    throw new IOException("Invalid installer checksum");
                active = new FileDownloadTask(url, download.toFile(), hash)
                    .setFailedCallbackReturnsNewURL(attempt -> attempt % 2 == 0 ? url : mirror);
                active.setProgressProviderListener(ppl).executeTask();
                if (isAborted())
                    throw new InterruptedException();
                ForgeInstaller installer = new ForgeInstaller(service, download.toFile());
                installer.setExpectedGame(game);
                installer.setProgressProviderListener(ppl);
                active = installer;
                installer.executeTask();
                installedId = installer.getInstalledId();
            }
        } finally {
            active = null;
            Files.deleteIfExists(download);
        }
    }
}
