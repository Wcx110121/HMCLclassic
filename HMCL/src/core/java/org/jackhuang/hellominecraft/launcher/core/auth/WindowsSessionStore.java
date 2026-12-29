package org.jackhuang.hellominecraft.launcher.core.auth;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import org.jackhuang.hellominecraft.util.NetUtils;
import org.jackhuang.hellominecraft.util.system.OS;

final class WindowsSessionStore {
    private final Path file;

    WindowsSessionStore(String appId) {
        Path home = Paths.get(System.getProperty("user.home"), ".hmclclassic", "accounts");
        file = home.resolve(UUID.fromString(appId).toString() + ".dpapi");
    }

    Path previewFile() {
        return file.resolveSibling(file.getFileName() + ".profile");
    }

    boolean exists() {
        return OS.os() == OS.WINDOWS && Files.isRegularFile(file);
    }

    String load() throws IOException {
        if (!exists())
            return null;
        if (Files.size(file) > 32768)
            throw new IOException("Invalid Microsoft sign-in cache");
        return protect(new String(Files.readAllBytes(file), StandardCharsets.US_ASCII), false);
    }

    String prepare(String token) throws IOException {
        if (OS.os() != OS.WINDOWS || token == null)
            return null;
        String protectedToken = protect(token, true);
        if (!protectedToken.matches("[A-Za-z0-9+/]+={0,2}"))
            throw new IOException("Invalid protected credential");
        return protectedToken;
    }

    void savePrepared(String protectedToken) throws IOException {
        if (protectedToken == null)
            return;
        Files.createDirectories(file.getParent());
        Path pending = Files.createTempFile(file.getParent(), "account-", ".tmp");
        try {
            Files.write(pending, protectedToken.getBytes(StandardCharsets.US_ASCII));
            Files.move(pending, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(pending);
        }
    }

    void clear() throws IOException {
        if (OS.os() == OS.WINDOWS)
            Files.deleteIfExists(file);
        Files.deleteIfExists(previewFile());
    }

    private static String protect(String input, boolean encrypt) throws IOException {
        String script = "$ErrorActionPreference='Stop'; Add-Type -AssemblyName System.Security; "
            + "$value=[Console]::In.ReadToEnd(); $scope=[Security.Cryptography.DataProtectionScope]::CurrentUser; ";
        if (encrypt)
            script += "$data=[Text.Encoding]::ASCII.GetBytes($value); "
                + "[Console]::Write([Convert]::ToBase64String([Security.Cryptography.ProtectedData]::Protect($data,$null,$scope)))";
        else
            script += "$data=[Convert]::FromBase64String($value); "
                + "[Console]::Write([Text.Encoding]::ASCII.GetString([Security.Cryptography.ProtectedData]::Unprotect($data,$null,$scope)))";
        File powershell = new File(System.getenv("SystemRoot"), "System32/WindowsPowerShell/v1.0/powershell.exe");
        Process process = new ProcessBuilder(powershell.getPath(), "-NoProfile", "-NonInteractive", "-Command", script)
            .redirectErrorStream(true).start();
        FutureTask<String> output = new FutureTask<>(() -> NetUtils.getStreamContent(process.getInputStream(), "US-ASCII"));
        Thread reader = new Thread(output, "Microsoft credential storage");
        reader.setDaemon(true);
        reader.start();
        try {
            try (OutputStream stream = process.getOutputStream()) {
                stream.write(input.getBytes(StandardCharsets.US_ASCII));
            }
            if (!process.waitFor(8, TimeUnit.SECONDS) || process.exitValue() != 0)
                throw new IOException("Windows credential storage failed");
            String value = output.get(2, TimeUnit.SECONDS).trim();
            if (value.isEmpty() || value.contains("\n"))
                throw new IOException("Invalid stored credential");
            return value;
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted credential storage");
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException error) {
            throw new IOException("Could not read Windows credential storage");
        } finally {
            process.destroyForcibly();
        }
    }
}
