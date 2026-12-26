/*
 * Hello Minecraft! Launcher.
 * Copyright (C) 2013  huangyuhui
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
package org.jackhuang.hellominecraft.launcher.core.launch;

import java.io.File;
import java.io.IOException;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonArray;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.Matcher;
import java.util.LinkedHashSet;
import org.jackhuang.hellominecraft.util.C;
import org.jackhuang.hellominecraft.launcher.core.version.Rules;
import org.jackhuang.hellominecraft.launcher.core.version.GameDownloadInfo;
import java.util.List;
import org.jackhuang.hellominecraft.util.StrUtils;
import org.jackhuang.hellominecraft.util.logging.HMCLog;
import org.jackhuang.hellominecraft.util.system.IOUtils;
import org.jackhuang.hellominecraft.util.system.OS;
import org.jackhuang.hellominecraft.launcher.core.GameException;
import org.jackhuang.hellominecraft.launcher.core.auth.UserProfileProvider;
import org.jackhuang.hellominecraft.launcher.core.version.MinecraftLibrary;
import org.jackhuang.hellominecraft.launcher.core.version.MinecraftVersion;
import org.jackhuang.hellominecraft.launcher.core.service.IMinecraftService;
import org.jackhuang.hellominecraft.util.func.BiFunction;

/**
 *
 * @author huangyuhui
 */
public class MinecraftLoader extends AbstractMinecraftLoader {

    public MinecraftLoader(LaunchOptions p, IMinecraftService provider, UserProfileProvider lr) throws GameException {
        super(p, provider, p.getLaunchVersion(), lr);
    }

    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([^}]+)\\}");

    @Override
    protected void makeSelf(List<String> command) throws GameException {
        File jar = version.getJar(service.baseDirectory());
        if (!jar.isFile())
            throw new GameException("Missing Minecraft client JAR: " + jar.getName());
        if (StrUtils.isBlank(version.mainClass))
            throw new GameException("Missing Minecraft main class for " + version.id);

        Map<String, String> variables = new HashMap<>();
        variables.put("classpath", makeClasspath(jar));
        variables.put("classpath_separator", File.pathSeparator);
        variables.put("library_directory", new File(gameDir, "libraries").getAbsolutePath());
        variables.put("natives_directory", service.version().getDecompressNativesToLocation(version).getAbsolutePath());
        variables.put("launcher_name", options.getName());
        variables.put("launcher_version", options.getType());
        variables.put("auth_player_name", lr.getUserName());
        variables.put("auth_session", lr.getSession());
        variables.put("auth_uuid", lr.getUserId());
        variables.put("auth_access_token", lr.getAccessToken());
        variables.put("auth_xuid", "0");
        variables.put("clientid", StrUtils.isBlank(lr.getClientIdentifier()) ? "0" : lr.getClientIdentifier());
        variables.put("user_type", lr.getUserType());
        variables.put("user_properties", lr.getUserProperties());
        variables.put("profile_name", options.getName());
        variables.put("version_name", version.id);
        variables.put("version_type", version.type == null ? options.getType() : version.type);
        variables.put("game_directory", service.version().getRunDirectory(version.id).getAbsolutePath());
        variables.put("assets_root", service.asset().getAssets().getAbsolutePath());
        variables.put("assets_index_name", version.getAssetsIndex().getId());
        variables.put("resolution_width", options.getWidth());
        variables.put("resolution_height", options.getHeight());
        variables.put("quickPlayMultiplayer", options.getServerIp());
        if (version.minecraftArguments != null || (version.arguments != null && version.arguments.toString().contains("${game_assets}")))
            variables.put("game_assets", assetProvider.apply(version, !options.isNotCheckGame()));

        Map<String, Boolean> features = new HashMap<>();
        features.put("has_custom_resolution", StrUtils.isNotBlank(options.getWidth()) && StrUtils.isNotBlank(options.getHeight()));
        features.put("is_quick_play_multiplayer", StrUtils.isNotBlank(options.getServerIp()));

        if (version.arguments != null)
            appendArguments(command, version.arguments.getAsJsonArray("jvm"), variables, features);
        if (!command.contains("-cp") && !command.contains("-classpath") && !command.contains("--class-path")) {
            command.add("-cp");
            command.add(variables.get("classpath"));
        }
        File logConfig = getLoggingFile();
        if (logConfig != null && logConfig.isFile()) {
            JsonObject client = version.logging.getAsJsonObject("client");
            if (client.has("argument"))
                command.add(client.get("argument").getAsString().replace("${path}", logConfig.getAbsolutePath()));
        }
        command.add(version.mainClass);

        if (version.arguments != null && version.arguments.has("game")) {
            if (version.minecraftArguments != null)
                for (String argument : StrUtils.tokenize(version.minecraftArguments))
                    command.add(substitute(argument, variables));
            appendArguments(command, version.arguments.getAsJsonArray("game"), variables, features);
        } else if (version.minecraftArguments != null)
            for (String argument : StrUtils.tokenize(version.minecraftArguments))
                command.add(substitute(argument, variables));
        else
            throw new GameException("Missing game arguments for " + version.id);
    }

    private String makeClasspath(File jar) {
        LinkedHashSet<String> classpath = new LinkedHashSet<>();
        for (MinecraftLibrary library : version.libraries) {
            if (!library.allow() || library.isRequiredToUnzip())
                continue;
            File file = library.getFilePath(gameDir);
            if (file != null)
                classpath.add(file.getAbsolutePath());
        }
        classpath.add(jar.getAbsolutePath());
        return String.join(File.pathSeparator, classpath);
    }

    private static void appendArguments(List<String> command, JsonArray arguments,
                                        Map<String, String> variables, Map<String, Boolean> features) throws GameException {
        if (arguments == null)
            return;
        for (JsonElement element : arguments) {
            JsonElement value = element;
            if (element.isJsonObject()) {
                JsonObject entry = element.getAsJsonObject();
                if (entry.has("rules")) {
                    boolean allowed = false;
                    for (JsonElement rule : entry.getAsJsonArray("rules")) {
                        String action = C.GSON.fromJson(rule, Rules.class).action(features);
                        if (action != null)
                            allowed = "allow".equals(action);
                    }
                    if (!allowed)
                        continue;
                }
                value = entry.get("value");
            }
            if (value == null)
                throw new GameException("Missing launch argument value");
            if (value.isJsonArray())
                for (JsonElement argument : value.getAsJsonArray())
                    command.add(substitute(argument.getAsString(), variables));
            else
                command.add(substitute(value.getAsString(), variables));
        }
    }

    private static String substitute(String argument, Map<String, String> variables) throws GameException {
        Matcher matcher = PLACEHOLDER.matcher(argument);
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            String key = matcher.group(1);
            String value = variables.get(key);
            if (value == null)
                throw new GameException("Unsupported launch argument: " + key);
            matcher.appendReplacement(result, Matcher.quoteReplacement(value));
        }
        return matcher.appendTail(result).toString();
    }

    GameDownloadInfo getLoggingDownload() {
        if (version.logging == null || !version.logging.has("client"))
            return null;
        return C.GSON.fromJson(version.logging.getAsJsonObject("client").get("file"), GameDownloadInfo.class);
    }

    File getLoggingFile() {
        GameDownloadInfo download = getLoggingDownload();
        if (download == null || !MinecraftVersion.isValidFolderName(download.id))
            return null;
        return new File(service.asset().getAssets(), "log_configs/" + download.id);
    }

    @Override
    protected void appendJVMArgs(List<String> list) {
        super.appendJVMArgs(list);

        try {
            if (OS.os() == OS.OSX && version.arguments == null) {
                File icon = service.asset().getAssetObject(version.getAssetsIndex().getId(), "icons/minecraft.icns");
                if (icon != null && icon.isFile())
                    list.add("-Xdock:icon=" + icon.getAbsolutePath());
                list.add("-Xdock:name=Minecraft");
            }
        } catch (IOException e) {
            HMCLog.err("Failed to append jvm arguments when searching for asset objects.", e);
        }
    }

    private final BiFunction<MinecraftVersion, Boolean, String> DEFAULT_ASSET_PROVIDER = (t, allow) -> {
        return new File(service.baseDirectory(), "assets").getAbsolutePath();
    };

    private BiFunction<MinecraftVersion, Boolean, String> assetProvider = DEFAULT_ASSET_PROVIDER;

    public void setAssetProvider(BiFunction<MinecraftVersion, Boolean, String> assetProvider) {
        if (assetProvider == null)
            this.assetProvider = DEFAULT_ASSET_PROVIDER;
        else
            this.assetProvider = assetProvider;
    }
}
