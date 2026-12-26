package org.jackhuang.hellominecraft.launcher.core.mod;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.jackhuang.hellominecraft.launcher.core.install.InstallerType;
import org.jackhuang.hellominecraft.launcher.core.install.ModLoaderInstall;
import org.jackhuang.hellominecraft.launcher.core.service.IMinecraftService;
import org.jackhuang.hellominecraft.launcher.core.version.MinecraftVersion;
import org.jackhuang.hellominecraft.util.NetUtils;
import org.jackhuang.hellominecraft.util.system.FileUtils;
import org.jackhuang.hellominecraft.util.tasks.Task;
import org.jackhuang.hellominecraft.util.tasks.TaskInfo;
import org.jackhuang.hellominecraft.util.tasks.TaskList;
import org.jackhuang.hellominecraft.util.tasks.download.FileDownloadTask;

public final class ModernModpack extends TaskInfo {
    private final IMinecraftService service;
    private final File archive;
    private final String requestedName;
    private volatile Task active;
    private volatile TaskList downloads;
    private String game;
    private InstallerType loader;
    private String loaderVersion;

    public ModernModpack(IMinecraftService service, File archive, String name) {
        super(archive.getName());
        this.archive = archive;
        this.service = service;
        this.requestedName = name;
    }

    @Override
    public boolean abort() {
        super.abort();
        Task current = active;
        if (current != null)
            current.abort();
        TaskList batch = downloads;
        if (batch != null)
            batch.abort();
        return true;
    }

    @Override
    public void executeTask() throws Throwable {
        Path versions = service.baseDirectory().toPath().resolve("versions");
        Files.createDirectories(versions);
        Path stage = Files.createTempDirectory(versions.getParent(), ".hmcl-pack-");
        try (ZipFile zip = new ZipFile(archive)) {
            boolean modrinth = zip.getEntry("modrinth.index.json") != null;
            ZipEntry entry = zip.getEntry(modrinth ? "modrinth.index.json" : "manifest.json");
            JsonObject manifest;
            try (InputStreamReader reader = new InputStreamReader(zip.getInputStream(entry), "UTF-8")) {
                manifest = new JsonParser().parse(reader).getAsJsonObject();
            }
            String name = requestedName == null ? manifest.get("name").getAsString() : requestedName;
            if (!MinecraftVersion.isValidFolderName(name) || Files.exists(versions.resolve(name)))
                throw new IOException("Invalid or existing modpack name: " + name);
            List<Task> files = new ArrayList<>();
            if (modrinth)
                readModrinth(manifest, stage, files);
            else
                readCurseForge(manifest, stage, files);
            if (!MinecraftVersion.isValidFolderName(game) || game.equalsIgnoreCase(name))
                throw new IOException("Invalid Minecraft version: " + game);
            downloadFiles(files);
            if (modrinth) {
                extract(zip, stage, "overrides");
                extract(zip, stage, "client-overrides");
            } else if (manifest.has("overrides")) {
                extract(zip, stage, manifest.get("overrides").getAsString());
            }
            String parent = installBase();
            if (name.equalsIgnoreCase(parent))
                throw new IOException("Modpack name conflicts with loader: " + name);
            JsonObject profile = new JsonObject();
            profile.addProperty("id", name);
            profile.addProperty("inheritsFrom", parent);
            profile.addProperty("runDir", "version");
            profile.addProperty("type", "release");
            Files.write(stage.resolve(name + ".json"), profile.toString().getBytes("UTF-8"),
                java.nio.file.StandardOpenOption.CREATE_NEW);
            checkCancelled();
            Files.move(stage, versions.resolve(name));
        } finally {
            if (Files.exists(stage))
                FileUtils.deleteDirectoryQuietly(stage.toFile());
        }
    }

    private void checkCancelled() throws InterruptedException {
        if (isAborted() || Thread.currentThread().isInterrupted())
            throw new InterruptedException("Modpack import cancelled");
    }

    private String installBase() throws Throwable {
        MinecraftVersion base = service.version().getVersionById(game);
        if (base == null || !base.getJar(service.baseDirectory()).isFile()) {
            active = service.download().downloadMinecraft(game);
            active.setProgressProviderListener(ppl).runWithException();
            service.version().refreshVersions();
        }
        if (loader == null)
            return game;
        if (!loaderVersion.matches("[a-zA-Z0-9._+-]+"))
            throw new IOException("Invalid mod loader version");
        String installed = loader == InstallerType.Fabric ? "fabric-loader-" + loaderVersion + "-" + game
            : loader == InstallerType.NeoForge ? "neoforge-" + loaderVersion : game + "-forge-" + loaderVersion;
        MinecraftVersion existing = service.version().getVersionById(installed);
        if (existing != null && game.equals(existing.inheritsFrom))
            return installed;
        ModLoaderInstall installer = new ModLoaderInstall(service, game, loader, loaderVersion);
        active = installer;
        installer.setProgressProviderListener(ppl).executeTask();
        return installer.getInstalledId();
    }

    private void setLoader(String name, String version) throws IOException {
        if (loader != null)
            throw new IOException("Multiple mod loaders");
        switch (name) {
        case "fabric":
        case "fabric-loader":
            loader = InstallerType.Fabric;
            break;
        case "neoforge":
            loader = InstallerType.NeoForge;
            break;
        case "forge":
            loader = InstallerType.Forge;
            break;
        default:
            throw new IOException("Unsupported mod loader: " + name);
        }
        loaderVersion = version;
    }

    private void readModrinth(JsonObject manifest, Path stage, List<Task> files) throws IOException {
        if (!"minecraft".equals(manifest.get("game").getAsString()) || manifest.get("formatVersion").getAsInt() != 1)
            throw new IOException("Unsupported Modrinth format");
        JsonObject dependencies = manifest.getAsJsonObject("dependencies");
        game = dependencies.get("minecraft").getAsString();
        for (java.util.Map.Entry<String, JsonElement> entry : dependencies.entrySet())
            if (!"minecraft".equals(entry.getKey()))
                setLoader(entry.getKey(), entry.getValue().getAsString());
        for (JsonElement element : manifest.getAsJsonArray("files")) {
            JsonObject file = element.getAsJsonObject();
            if (file.has("env")) {
                JsonObject env = file.getAsJsonObject("env");
                if (env.has("client") && !"required".equals(env.get("client").getAsString()))
                    continue;
            }
            Path path = safePath(stage, file.get("path").getAsString());
            JsonObject hashes = file.getAsJsonObject("hashes");
            String algorithm = hashes.has("sha512") ? "SHA-512" : "SHA-1";
            String hash = hashes.get(hashes.has("sha512") ? "sha512" : "sha1").getAsString();
            List<String> urls = new ArrayList<>();
            for (JsonElement link : file.getAsJsonArray("downloads"))
                if (link.getAsString().startsWith("https://"))
                    urls.add(link.getAsString());
            if (urls.isEmpty() || !hash.matches("(?i)[a-f0-9]{" + ("SHA-512".equals(algorithm) ? 128 : 40) + "}"))
                throw new IOException("Missing or invalid file metadata for " + path.getFileName());
            files.add(new FileDownloadTask(urls.get(0), path.toFile()).withHash(algorithm, hash)
                .setFailedCallbackReturnsNewURL(attempt -> urls.get(attempt % urls.size())));
        }
    }

    private void readCurseForge(JsonObject manifest, Path stage, List<Task> files) throws Exception {
        if (!"minecraftModpack".equals(manifest.get("manifestType").getAsString())
            || manifest.get("manifestVersion").getAsInt() != 1)
            throw new IOException("Unsupported CurseForge format");
        JsonObject minecraft = manifest.getAsJsonObject("minecraft");
        game = minecraft.get("version").getAsString();
        for (JsonElement element : minecraft.getAsJsonArray("modLoaders")) {
            JsonObject item = element.getAsJsonObject();
            if (item.has("primary") && !item.get("primary").getAsBoolean())
                continue;
            String id = item.get("id").getAsString();
            int split = id.indexOf('-');
            if (split < 1)
                throw new IOException("Invalid mod loader: " + id);
            setLoader(id.substring(0, split), id.substring(split + 1));
        }
        for (JsonElement element : manifest.getAsJsonArray("files")) {
            JsonObject item = element.getAsJsonObject();
            if (item.has("required") && !item.get("required").getAsBoolean())
                continue;
            int project = item.get("projectID").getAsInt();
            int file = item.get("fileID").getAsInt();
            files.add(new TaskInfo("CurseForge " + project + "/" + file) {
                private volatile Task transfer;

                @Override
                public boolean abort() {
                    super.abort();
                    Task current = transfer;
                    if (current != null)
                        current.abort();
                    return true;
                }

                @Override
                public void executeTask() throws Throwable {
                    JsonObject data = curseFile(project, file);
                    if (data.get("id").getAsInt() != file || data.get("modId").getAsInt() != project
                        || !data.has("downloadUrl") || data.get("downloadUrl").isJsonNull())
                        throw new IOException("CurseForge download unavailable: " + project + "/" + file);
                    String link = data.get("downloadUrl").getAsString();
                    String filename = data.get("fileName").getAsString();
                    if (!link.startsWith("https://") || !MinecraftVersion.isValidFolderName(filename))
                        throw new IOException("Invalid CurseForge download: " + filename);
                    String sha1 = null;
                    for (JsonElement hash : data.getAsJsonArray("hashes"))
                        if (hash.getAsJsonObject().get("algo").getAsInt() == 1)
                            sha1 = hash.getAsJsonObject().get("value").getAsString();
                    if (sha1 == null)
                        throw new IOException("Missing SHA-1: " + filename);
                    String folder = filename.endsWith(".zip") ? "resourcepacks" : "mods";
                    transfer = new FileDownloadTask(link, safePath(stage, folder + "/" + filename).toFile(), sha1);
                    if (isAborted())
                        throw new InterruptedException();
                    transfer.executeTask();
                }
            });
        }
    }

    private static JsonObject curseFile(int project, int file) throws IOException {
        String path = "/mods/" + project + "/files/" + file;
        String key = System.getenv("CURSEFORGE_API_KEY");
        String response;
        if (key == null || key.trim().isEmpty()) {
            try {
                response = NetUtils.get("https://api.curse.tools/v1/cf" + path);
            } catch (IOException error) {
                throw new IOException("CurseForge " + project + "/" + file + " (" + error.getMessage()
                    + "). Set CURSEFORGE_API_KEY to use the official API.", error);
            }
        } else {
            java.net.HttpURLConnection connection = (java.net.HttpURLConnection)
                new java.net.URL("https://api.curseforge.com/v1" + path).openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("x-api-key", key);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(15000);
            try {
                response = NetUtils.getStreamContent(connection.getInputStream(), "UTF-8");
            } finally {
                connection.disconnect();
            }
        }
        return new JsonParser().parse(response).getAsJsonObject().getAsJsonObject("data");
    }

    private void downloadFiles(List<Task> files) throws Exception {
        if (files.isEmpty())
            return;
        TaskList batch = new TaskList();
        org.jackhuang.hellominecraft.util.tasks.ParallelTask parallel = new org.jackhuang.hellominecraft.util.tasks.ParallelTask();
        for (Task file : files)
            parallel.addDependsTask(file);
        batch.addTaskListener(new org.jackhuang.hellominecraft.util.tasks.DoingDoneListener<Task>() {
            private final java.util.concurrent.atomic.AtomicInteger completed = new java.util.concurrent.atomic.AtomicInteger();

            @Override
            public void onDoing(Task task, java.util.Collection<Task> dependencies) {
            }

            @Override
            public void onDone(Task task, java.util.Collection<Task> after) {
                if (task != parallel && ppl != null)
                    ppl.setProgress(ModernModpack.this, completed.incrementAndGet(), files.size());
            }

            @Override
            public void onFailed(Task task) {
            }
        });
        batch.addTask(parallel);
        downloads = batch;
        checkCancelled();
        batch.start();
        try {
            batch.join();
        } catch (InterruptedException e) {
            batch.abort();
            throw e;
        } finally {
            downloads = null;
        }
        if (!batch.succeeded()) {
            for (Task file : files)
                if (file.getFailReason() != null)
                    throw new IOException(file.getInfo() + " " + file.getFailReason().getMessage(), file.getFailReason());
            throw new IOException("Modpack files could not be downloaded");
        }
    }

    private static Path safePath(Path root, String relative) throws IOException {
        Path file = root.resolve(relative.replace('\\', '/')).normalize();
        if (!file.startsWith(root) || file.equals(root) || relative.contains(":"))
            throw new IOException("Invalid modpack path: " + relative);
        return file;
    }

    private void extract(ZipFile zip, Path stage, String folder) throws IOException, InterruptedException {
        if (folder.isEmpty())
            return;
        String prefix = folder + "/";
        Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            checkCancelled();
            ZipEntry entry = entries.nextElement();
            if (entry.isDirectory() || !entry.getName().startsWith(prefix))
                continue;
            Path file = safePath(stage, entry.getName().substring(prefix.length()));
            Files.createDirectories(file.getParent());
            try (InputStream input = zip.getInputStream(entry)) {
                Files.copy(input, file, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }
}
