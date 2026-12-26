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
import java.util.Map;
import java.util.Collections;

/**
 *
 * @author huangyuhui
 */
public class Rules {

    @SerializedName("action")
    private String action;
    @SerializedName("os")
    private OSRestriction os;
    @SerializedName("features")
    private Map<String, Boolean> features;

    public Rules() {
    }

    public Rules(String action, OSRestriction os) {
        this();
        this.action = action;
        this.os = os;
    }

    public String action() {
        return action(Collections.<String, Boolean>emptyMap());
    }

    public String action(Map<String, Boolean> enabledFeatures) {
        if (os != null && !os.isCurrentOS())
            return null;
        if (features != null)
            for (Map.Entry<String, Boolean> feature : features.entrySet())
                if (Boolean.TRUE.equals(feature.getValue()) != Boolean.TRUE.equals(enabledFeatures.get(feature.getKey())))
                    return null;
        return action;
    }

}
