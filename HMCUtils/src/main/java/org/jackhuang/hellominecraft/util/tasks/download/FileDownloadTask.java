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
package org.jackhuang.hellominecraft.util.tasks.download;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.jackhuang.hellominecraft.util.NetUtils;
import java.math.BigInteger;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import org.jackhuang.hellominecraft.util.C;
import org.jackhuang.hellominecraft.util.code.DigestUtils;
import org.jackhuang.hellominecraft.util.func.Function;
import org.jackhuang.hellominecraft.util.logging.HMCLog;
import org.jackhuang.hellominecraft.util.tasks.Task;
import org.jackhuang.hellominecraft.util.tasks.communication.PreviousResult;
import org.jackhuang.hellominecraft.util.tasks.communication.PreviousResultRegistrar;
import org.jackhuang.hellominecraft.util.system.IOUtils;

/**
 *
 * @author huangyuhui
 */
// This class downloads a file from a URL.
public class FileDownloadTask extends Task implements PreviousResult<File>, PreviousResultRegistrar<String> {

    // Max size of download buffer.
    protected static final int MAX_BUFFER_SIZE = 32768;

    protected URL url; // download URL
    private boolean retried;
    private String hashAlgorithm = "SHA-1";

    public boolean wasRetried() {
        return retried;
    }

    public FileDownloadTask withHash(String algorithm, String hash) {
        hashAlgorithm = algorithm;
        expectedHash = hash;
        return this;
    }

    private static final java.util.Set<String> activeHashes = java.util.Collections.newSetFromMap(
        new java.util.concurrent.ConcurrentHashMap<String, Boolean>());

    protected long downloaded = 0; // number of bytes downloaded
    protected File filePath;
    protected String expectedHash;

    protected Function<Integer, String> failedCallbackReturnsNewURL;

    public FileDownloadTask setFailedCallbackReturnsNewURL(Function<Integer, String> failedCallbackReturnsNewURL) {
        this.failedCallbackReturnsNewURL = failedCallbackReturnsNewURL;
        return this;
    }

    public FileDownloadTask() {
    }

    public FileDownloadTask(File filePath) {
        this((URL) null, filePath);
    }

    public FileDownloadTask(String url, File filePath) {
        this(IOUtils.parseURL(url), filePath);
    }

    public FileDownloadTask(URL url, File filePath) {
        this(url, filePath, null);
    }

    public FileDownloadTask(String url, File filePath, String hash) {
        this(IOUtils.parseURL(url), filePath, hash);
    }

    public FileDownloadTask(URL url, File file, String hash) {
        this.url = url;
        this.filePath = file;
        this.expectedHash = hash;
    }

    // Get this download's URL.
    public String getUrl() {
        return url.toString();
    }

    @Override
    public void executeTask() throws Throwable {
        for (PreviousResult<String> previous : al)
            url = IOUtils.parseURL(previous.getResult());
        if (url == null)
            throw new IOException("Missing download URL for " + filePath);

        Path target = filePath.toPath().toAbsolutePath();
        Files.createDirectories(target.getParent());
        String hashKey = expectedHash != null && expectedHash.matches("[0-9a-fA-F]{40,128}")
            ? expectedHash.toLowerCase(java.util.Locale.ROOT) : null;
        boolean persistent = hashKey != null && activeHashes.add(hashKey);
        Path temp = null;
        try {
            if (persistent) {
                Path cache = new File(System.getProperty("user.home"), ".hmclclassic/downloads").toPath();
                Files.createDirectories(cache);
                temp = cache.resolve(hashKey + ".part");
                if (!Files.exists(temp))
                    Files.createFile(temp);
            } else {
                temp = Files.createTempFile(target.getParent(), ".hmcl-", ".download");
            }
            transfer(temp, target);
        } finally {
            if (persistent)
                activeHashes.remove(hashKey);
            else if (temp != null)
                Files.deleteIfExists(temp);
        }
    }

    private void transfer(Path temp, Path target) throws Throwable {
        String validator = null;
        String previousUrl = null;
        long total = -1;
        byte[] buffer = new byte[MAX_BUFFER_SIZE];
        Exception failure = null;
        for (int attempt = 0; attempt < 6 && !isAborted(); attempt++) {
            retried = attempt > 0;
            if (attempt > 0 && failedCallbackReturnsNewURL != null) {
                URL fallback = IOUtils.parseURL(failedCallbackReturnsNewURL.apply(attempt));
                if (fallback != null)
                    url = fallback;
            }
            if (ppl != null)
                ppl.setProgress(this, -1, 100);
            HttpURLConnection connection = null;
            try {
                long offset = Files.size(temp);
                if (expectedHash == null && (validator == null || !url.toString().equals(previousUrl)))
                    offset = 0;
                connection = NetUtils.openDownload(url, null, 5000, 15000, offset, validator);
                long length = connection.getContentLengthLong();
                if (connection.getResponseCode() == 206) {
                    String range = connection.getHeaderField("Content-Range");
                    java.util.regex.Matcher match = java.util.regex.Pattern.compile("bytes (\\d+)-(\\d+)/(\\d+)").matcher(range == null ? "" : range);
                    if (!match.matches() || Long.parseLong(match.group(1)) != offset
                        || Long.parseLong(match.group(2)) + 1 != Long.parseLong(match.group(3))
                        || (total >= 0 && total != Long.parseLong(match.group(3)))) {
                        Files.deleteIfExists(temp);
                        Files.createFile(temp);
                        total = -1;
                        throw new IOException("Invalid Content-Range: " + range);
                    }
                    length = Long.parseLong(match.group(3));
                } else {
                    offset = 0;
                }
                total = length;
                previousUrl = url.toString();
                validator = connection.getHeaderField("ETag");
                if (validator == null || validator.startsWith("W/"))
                    validator = connection.getHeaderField("Last-Modified");
                MessageDigest digest = expectedHash == null ? null : MessageDigest.getInstance(hashAlgorithm);
                if (offset > 0 && digest != null) {
                    try (InputStream existing = Files.newInputStream(temp)) {
                        int count;
                        while ((count = existing.read(buffer)) != -1)
                            digest.update(buffer, 0, count);
                    }
                }
                downloaded = offset;
                long lastDownloaded = offset;
                long lastTime = System.nanoTime();
                try (InputStream input = connection.getInputStream();
                     FileOutputStream output = new FileOutputStream(temp.toFile(), offset > 0)) {
                    int count;
                    while (!isAborted() && (count = input.read(buffer)) != -1) {
                        if (digest != null)
                            digest.update(buffer, 0, count);
                        output.write(buffer, 0, count);
                        downloaded += count;
                        long now = System.nanoTime();
                        long elapsed = now - lastTime;
                        if (ppl != null && elapsed >= 250000000L) {
                            ppl.setProgress(this, length > 0 ? (int) Math.min(100, downloaded * 100.0 / length) : -1, 100);
                            long speed = (long) ((downloaded - lastDownloaded) * (1000000000.0 / 1024 / elapsed));
                            ppl.setStatus(this, speed + " KiB/s");
                            lastTime = now;
                            lastDownloaded = downloaded;
                        }
                    }
                }
                if (isAborted())
                    break;
                if (downloaded == 0 || (length >= 0 && downloaded != length))
                    throw new IOException("Unexpected file size: " + downloaded + ", expected " + length);
                if (digest != null) {
                    byte[] bytes = digest.digest();
                    String hash = String.format("%0" + bytes.length * 2 + "x", new BigInteger(1, bytes));
                    if (!expectedHash.equalsIgnoreCase(hash)) {
                        Files.deleteIfExists(temp);
                        Files.createFile(temp);
                        total = -1;
                        throw new IOException("Checksum mismatch for " + filePath.getName());
                    }
                }
                if (isAborted())
                    break;
                try {
                    Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (java.nio.file.AtomicMoveNotSupportedException crossVolume) {
                    Path local = Files.createTempFile(target.getParent(), ".hmcl-", ".download");
                    try {
                        Files.copy(temp, local, StandardCopyOption.REPLACE_EXISTING);
                        Files.move(local, target, StandardCopyOption.REPLACE_EXISTING);
                        Files.deleteIfExists(temp);
                    } finally {
                        Files.deleteIfExists(local);
                    }
                }
                if (ppl != null) {
                    ppl.setProgress(this, 100, 100);
                    ppl.onProgressProviderDone(this);
                }
                return;
            } catch (Exception e) {
                if (e.getMessage() != null && e.getMessage().startsWith("HTTP 416 ")) {
                    Files.deleteIfExists(temp);
                    Files.createFile(temp);
                    total = -1;
                }
                failure = new NetException(C.i18n("download.failed") + " " + url + ": " + e.getMessage(), e);
            } finally {
                if (connection != null)
                    connection.disconnect();
            }
        }
        if (isAborted())
            throw new InterruptedException("Download cancelled");
        throw failure;
    }

    public static void download(String url, String file, DownloadListener dl) throws Throwable {
        download(url, new File(file), dl);
    }

    public static void download(String url, File file, DownloadListener dl) throws Throwable {
        ((Task) new FileDownloadTask(url, file).setProgressProviderListener(dl)).executeTask();
    }

    @Override
    public String getInfo() {
        return C.i18n("download") + ": " + url;
    }

    @Override
    public File getResult() {
        return filePath;
    }

    ArrayList<PreviousResult<String>> al = new ArrayList();

    @Override
    public Task registerPreviousResult(PreviousResult<String> pr) {
        al.add(pr);
        return this;
    }
}
