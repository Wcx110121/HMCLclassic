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

import com.google.gson.annotations.SerializedName;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import org.jackhuang.hellominecraft.launcher.core.GameException;
import org.jackhuang.hellominecraft.util.StrUtils;
import org.jackhuang.hellominecraft.util.code.DigestUtils;
import org.jackhuang.hellominecraft.launcher.core.download.DownloadType;

/**
 *
 * @author huangyuhui
 */
public class GameDownloadInfo implements Cloneable {

    @SerializedName("sha1")
    public String sha1;
    @SerializedName("size")
    public int size;
    @SerializedName("url")
    protected String url;

    /**
     * Ready for AssetIndexDownloadInfo, and GameDownloadInfo also need this.
     */
    public String id = null;

    /**
     * Get the game download url.
     *
     * @param dt where to download?
     *
     * @return the download url
     */
    public String getUrl(DownloadType dt) {
        return getUrl(dt, dt.getProvider().isAllowedToUseSelfURL());
    }

    /**
     * Get the game download url.
     *
     * @param dt        where to download?
     * @param allowSelf allow this game to be downloaded from its modified url?
     *
     * @return the download url
     */
    public String getUrl(DownloadType dt, boolean allowSelf) {
        if (url != null && allowSelf)
            return dt.getProvider().getParsedDownloadURL(url);
        else
            return getCustomizedURL(dt);
    }

    protected String getCustomizedURL(DownloadType dt) {
        return dt.getProvider().getVersionsDownloadURL() + id + "/" + id + ".jar";
    }

    public boolean matches(File file) throws GameException {
        if (file == null || !file.isFile() || file.length() == 0 || (size > 0 && file.length() != size))
            return false;
        if (StrUtils.isBlank(sha1))
            return true;
        try (FileInputStream input = new FileInputStream(file)) {
            return sha1.equalsIgnoreCase(DigestUtils.sha1Hex(input));
        } catch (IOException error) {
            throw new GameException("Cannot check " + file, error);
        }
    }

    @Override
    public Object clone() {
        try {
            return super.clone();
        } catch (CloneNotSupportedException ex) {
            throw new Error(ex);
        }
    }
}
