package org.jackhuang.hellominecraft.util.system;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.jackhuang.hellominecraft.util.NetUtils;
import org.jackhuang.hellominecraft.util.tasks.TaskInfo;
import org.jackhuang.hellominecraft.util.tasks.download.FileDownloadTask;

public final class JavaDownload extends TaskInfo {
    private static final String API = "https://api.azul.com/metadata/v1/zulu/packages/";
    private final int major;
    private volatile FileDownloadTask download;

    public JavaDownload(int major) {
        super("Java " + major + " (Azul Zulu)");
        this.major = major;
    }

    @Override
    public boolean abort() {
        super.abort();
        FileDownloadTask task = download;
        if (task != null)
            task.abort();
        return true;
    }

    @Override
    public void executeTask() throws Throwable {
        synchronized (JavaDownload.class) {
            if (Java.forMajorVersion(major) != null)
                return;
            if (major < 8 || major > 99)
                throw new IOException("Unsupported Java version: " + major);
            JsonObject runtime = findRuntime();
            String url = runtime.get("download_url").getAsString();
            String checksum = runtime.get("sha256_hash").getAsString();
            if (!url.startsWith("https://cdn.azul.com/") || !checksum.matches("[a-fA-F0-9]{64}"))
                throw new IOException("Invalid Java download metadata");
            Path target = Java.managedHome(major).toPath();
            Files.createDirectories(target.getParent());
            Path stage = Files.createTempDirectory(target.getParent(), ".java-");
            try {
                Path archive = stage.resolve("runtime.zip");
                download = new FileDownloadTask(url, archive.toFile()).withHash("SHA-256", checksum);
                download.setProgressProviderListener(ppl).executeTask();
                Path home = stage.resolve("home");
                Files.createDirectory(home);
                if (OS.os() == OS.WINDOWS)
                    extractZip(archive, home);
                else
                    extractUnix(archive, home);
                Java candidate = new Java("runtime:" + home, home.toString());
                JdkVersion version = candidate.getRuntime();
                if (version == null || version.getMajorVersion() != major)
                    throw new IOException("Invalid Java runtime: " + major);
                if (isAborted())
                    throw new InterruptedException("Java installation cancelled");
                Files.move(home, target);
            } finally {
                download = null;
                FileUtils.deleteDirectoryQuietly(stage.toFile());
            }
        }
    }

    private JsonObject findRuntime() throws IOException {
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        boolean arm = arch.equals("aarch64") || arch.equals("arm64");
        boolean x86 = arch.equals("x86") || arch.equals("i386");
        boolean windows = OS.os() == OS.WINDOWS;
        String system = windows ? "windows" : OS.os() == OS.OSX ? "macos" : "linux";
        String query = API + "?java_version=" + major + "&os=" + system + "&arch=" + (arm ? "arm" : "x86")
            + "&hw_bitness=" + (x86 ? "32" : "64") + "&archive_type=" + (windows ? "zip" : "tar.gz")
            + "&latest=true&release_status=ga&java_package_type=";
        for (String kind : new String[] {"jre", "jdk"}) {
            for (JsonElement element : new JsonParser().parse(NetUtils.get(query + kind)).getAsJsonArray()) {
                JsonObject item = element.getAsJsonObject();
                String name = item.get("name").getAsString();
                if (name.contains("-fx-") || name.contains("-musl-") || name.contains("-crac-")
                    || !(arm ? name.contains("aarch64") : x86 ? name.contains("i686") : name.contains("x64")))
                    continue;
                return new JsonParser().parse(NetUtils.get(API + item.get("package_uuid").getAsString())).getAsJsonObject();
            }
        }
        throw new IOException("No Java " + major + " package for " + system + " " + arch);
    }

    private void extractZip(Path archive, Path home) throws IOException, InterruptedException {
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            java.util.Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                if (isAborted())
                    throw new InterruptedException();
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory())
                    continue;
                String name = entry.getName();
                Path file = home.resolve(name.substring(name.indexOf('/') + 1)).normalize();
                if (!file.startsWith(home))
                    throw new IOException("Invalid Java archive entry");
                Files.createDirectories(file.getParent());
                try (InputStream in = zip.getInputStream(entry)) {
                    Files.copy(in, file);
                }
            }
        }
    }

    private void extractUnix(Path archive, Path home) throws IOException, InterruptedException {
        Process process = new ProcessBuilder("tar", "-xzf", archive.toString(), "--strip-components",
            OS.os() == OS.OSX ? "3" : "1", "-C", home.toString()).inheritIO().start();
        try {
            if (process.waitFor() != 0)
                throw new IOException("Failed to extract Java");
        } finally {
            process.destroy();
        }
    }
}
