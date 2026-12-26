package org.jackhuang.hellominecraft.launcher.core.install;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jackhuang.hellominecraft.util.NetUtils;
import org.jackhuang.hellominecraft.util.StrUtils;
import org.jackhuang.hellominecraft.util.tasks.Task;
import org.jackhuang.hellominecraft.util.tasks.TaskInfo;

public final class ModLoaderVersions extends InstallerVersionList {
    static final String FABRIC = "https://meta.fabricmc.net/v2/versions/loader/";
    static final String NEO = "https://maven.neoforged.net/releases/net/neoforged/neoforge/";
    private final InstallerType type;
    private List<InstallerVersion> versions = Collections.emptyList();

    public ModLoaderVersions(InstallerType type) {
        this.type = type;
    }

    @Override
    public String getName() {
        return type.name();
    }

    @Override
    public Task refresh(String[] selected) {
        return new TaskInfo(getName()) {
            @Override
            public void executeTask() throws Exception {
                List<InstallerVersion> results = new ArrayList<>();
                if (type == InstallerType.Fabric) {
                    String game = selected[0];
                    JsonParser parser = new JsonParser();
                    if (StrUtils.isBlank(game)) {
                        String latest = parser.parse(NetUtils.get(FABRIC)).getAsJsonArray().get(0)
                            .getAsJsonObject().get("version").getAsString();
                        for (JsonElement item : parser.parse(NetUtils.get(FABRIC.replace("loader/", "game"))).getAsJsonArray())
                            results.add(new InstallerVersion(latest, item.getAsJsonObject().get("version").getAsString()));
                    } else {
                        String url = FABRIC + java.net.URLEncoder.encode(game, "UTF-8");
                        try {
                            for (JsonElement item : parser.parse(NetUtils.get(url)).getAsJsonArray()) {
                                String version = item.getAsJsonObject().getAsJsonObject("loader").get("version").getAsString();
                                results.add(new InstallerVersion(version, game));
                            }
                        } catch (java.io.IOException e) {
                            if (!e.getMessage().startsWith("HTTP 400 ") && !e.getMessage().startsWith("HTTP 404 "))
                                throw e;
                        }
                    }
                } else {
                    String metadata;
                    try {
                        metadata = NetUtils.get(NEO + "maven-metadata.xml");
                    } catch (java.io.IOException failure) {
                        metadata = NetUtils.get("https://bmclapi2.bangbang93.com/maven/net/neoforged/neoforge/maven-metadata.xml");
                    }
                    Matcher matcher = Pattern.compile("<version>([0-9.]+(?:-beta)?)</version>").matcher(metadata);
                    while (matcher.find()) {
                        String version = matcher.group(1);
                        String[] parts = version.split("\\.");
                        if (parts.length < 3)
                            continue;
                        String game = (Integer.parseInt(parts[0]) < 26 ? "1." : "") + parts[0] + "." + parts[1];
                        if (parts.length >= 4 && !"0".equals(parts[2]))
                            game += "." + parts[2];
                        results.add(new InstallerVersion(version, game));
                    }
                }
                Collections.sort(results, MINECRAFT_VERSION_ORDER);
                versions = results;
            }
        };
    }

    @Override
    protected List<InstallerVersion> getVersionsImpl(String game) {
        if (StrUtils.isBlank(game))
            return versions;
        List<InstallerVersion> matching = new ArrayList<>();
        for (InstallerVersion version : versions)
            if (game.equals(StrUtils.formatVersion(version.mcVersion)) || game.equals(version.mcVersion))
                matching.add(version);
        return matching;
    }
}
