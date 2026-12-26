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
package org.jackhuang.hellominecraft.util;

import org.jackhuang.hellominecraft.util.logging.HMCLog;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.Proxy;
import java.net.URL;
import java.util.Map;
import org.jackhuang.hellominecraft.util.system.IOUtils;

/**
 *
 * @author huang
 */
public final class NetUtils {

    public static byte[] getBytesFromStream(InputStream is) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        IOUtils.copyStream(is, out);
        is.close();
        return out.toByteArray();
    }

    public static String getStreamContent(InputStream is) throws IOException {
        return getStreamContent(is, DEFAULT_CHARSET);
    }

    public static String getStreamContent(InputStream is, String encoding)
        throws IOException {
        if (is == null)
            return null;
        StringBuilder sb = new StringBuilder();
        InputStreamReader br = new InputStreamReader(is, encoding);
        try {
            int len;
            char[] buf = new char[16384];
            while ((len = br.read(buf)) != -1)
                sb.append(buf, 0, len);
        } finally {
            br.close();
        }
        return sb.toString();
    }

    public static HttpURLConnection openDownload(URL url, Proxy proxy, int connectTimeout, int readTimeout) throws IOException {
        return openDownload(url, proxy, connectTimeout, readTimeout, 0, null);
    }

    public static HttpURLConnection openDownload(URL url, Proxy proxy, int connectTimeout,
                                                  int readTimeout, long offset, String validator) throws IOException {
        for (int redirects = 0; redirects <= 8; redirects++) {
            String protocol = url.getProtocol();
            if (!"http".equalsIgnoreCase(protocol) && !"https".equalsIgnoreCase(protocol))
                throw new IOException("Unsupported download protocol: " + protocol);
            HttpURLConnection connection = (HttpURLConnection) (proxy == null ? url.openConnection() : url.openConnection(proxy));
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(connectTimeout);
            connection.setReadTimeout(readTimeout);
            connection.setRequestProperty("User-Agent", "Hello Minecraft!");
            connection.setRequestProperty("Accept-Encoding", "identity");
            if (offset > 0) {
                connection.setRequestProperty("Range", "bytes=" + offset + "-");
                if (validator != null)
                    connection.setRequestProperty("If-Range", validator);
            }
            try {
                int code = connection.getResponseCode();
                if (code >= 200 && code < 300)
                    return connection;
                String location = connection.getHeaderField("Location");
                if (code < 300 || code >= 400 || location == null)
                    throw new IOException("HTTP " + code + " from " + url);
                URL target = new URL(url, location);
                if ("https".equalsIgnoreCase(protocol) && !"https".equalsIgnoreCase(target.getProtocol()))
                    throw new IOException("Insecure redirect from " + url);
                url = target;
            } catch (IOException error) {
                connection.disconnect();
                throw error;
            }
            connection.disconnect();
        }
        throw new IOException("Too many redirects: " + url);
    }

    public static String get(String url, String encoding) throws IOException {
        return readDownload(new URL(url), null, encoding);
    }

    public static String get(String url) throws IOException {
        return get(url, DEFAULT_CHARSET);
    }

    public static String get(URL url) throws IOException {
        return get(url, Proxy.NO_PROXY);
    }

    public static String get(URL url, Proxy proxy) throws IOException {
        return readDownload(url, proxy, DEFAULT_CHARSET);
    }

    private static String readDownload(URL url, Proxy proxy, String encoding) throws IOException {
        HttpURLConnection connection = openDownload(url, proxy, 15000, 15000);
        try {
            return getStreamContent(connection.getInputStream(), encoding);
        } finally {
            connection.disconnect();
        }
    }

    public static String post(URL u, Map<String, String> params) throws IOException {
        StringBuilder sb = new StringBuilder();
        if (params != null) {
            for (Map.Entry<String, String> e : params.entrySet())
                sb.append(e.getKey()).append("=").append(e.getValue()).append("&");
            sb.deleteCharAt(sb.length() - 1);
        }
        return post(u, sb.toString());
    }

    public static String post(URL u, String post) throws IOException {
        return post(u, post, "application/x-www-form-urlencoded");
    }

    public static String post(URL u, String post, String contentType) throws IOException {
        return post(u, post, contentType, Proxy.NO_PROXY);
    }

    public static String post(URL u, String post, String contentType, Proxy proxy) throws IOException {
        HttpURLConnection con = (HttpURLConnection) u.openConnection(proxy);
        con.setRequestMethod("POST");
        con.setDoOutput(true);
        con.setDoInput(true);
        con.setUseCaches(false);
        con.setConnectTimeout(30000);
        con.setReadTimeout(30000);
        con.setRequestProperty("Content-Type", contentType + "; charset=utf-8");
        byte[] bytes = post.getBytes(DEFAULT_CHARSET);
        con.setRequestProperty("Content-Length", "" + bytes.length);
        con.connect();
        OutputStream os = null;
        try {
            os = con.getOutputStream();
            IOUtils.write(bytes, os);
        } finally {
            IOUtils.closeQuietly(os);
        }

        String result;
        InputStream is = null;
        try {
            is = con.getInputStream();
            result = getStreamContent(is);
        } catch (IOException ex) {
            IOUtils.closeQuietly(is);
            is = con.getErrorStream();
            result = getStreamContent(is);
        }

        con.disconnect();
        return result;
    }

    private static final String DEFAULT_CHARSET = "UTF-8";

    public static URL constantURL(String url) {
        try {
            return new URL(url);
        } catch (MalformedURLException ex) {
            HMCLog.err("Failed to get url instance: " + url, ex);
            return null;
        }
    }

    public static URL concatenateURL(URL url, String query) {
        try {
            if (url.getQuery() != null && url.getQuery().length() > 0)
                return new URL(url.getProtocol(), url.getHost(), url.getPort(), url.getFile() + "&" + query);
            return new URL(url.getProtocol(), url.getHost(), url.getPort(), url.getFile() + "?" + query);
        } catch (MalformedURLException ex) {
            throw new IllegalArgumentException("Could not concatenate given URL with GET arguments!", ex);
        }
    }
}
