# HMCLClassic

HMCLClassic is an independently maintained community fork based on a classic version of [Hello Minecraft! Launcher (HMCL)](https://github.com/HMCL-dev/HMCL). It is not an official release of HMCL and is not affiliated with the official HMCL team, Mojang, or Microsoft.

HMCLClassic 是基于旧版 [Hello Minecraft! Launcher（HMCL）](https://github.com/HMCL-dev/HMCL) 的独立社区分支。项目由社区维护，和 HMCL 官方团队、Mojang 及 Microsoft 无隶属关系。

## Features / 功能

- Classic desktop UI with automatic language selection and per-version game settings.
- Minecraft version downloads, Java runtime selection and automatic download, and Forge, OptiFine, LiteLoader, Fabric, and NeoForge installation.
- Modrinth and CurseForge modpack import, with separate game directories for imported packs.
- Microsoft account sign-in and offline profiles. Microsoft sign-in for this app requires Minecraft Services approval. On Windows, remembered sign-in credentials are protected with Windows DPAPI.

- 保留经典桌面界面，支持跟随系统语言和按版本保存游戏设置。
- 支持游戏下载、Java 自动选择和下载，以及 Forge、OptiFine、LiteLoader、Fabric 和 NeoForge 安装。
- 支持导入 Modrinth 和 CurseForge 整合包，导入后使用独立游戏目录。
- 支持 Microsoft 账户登录和离线账户。本应用的 Microsoft 登录需要 Minecraft Services 批准。Windows 上用于恢复登录的凭据由系统 DPAPI 保护。

## Build / 构建

Use JDK 8 and Gradle 2.14.1. Run the following from the repository root. The JAR is written to `HMCL/build/libs/`. Game Java requirements vary by Minecraft version.

使用 JDK 8 和 Gradle 2.14.1，在仓库根目录执行以下命令。输出位于 `HMCL/build/libs/`。游戏所需的 Java 版本取决于 Minecraft 版本。

```sh
gradle :HMCL:jar
```

## License and credits / 许可证与致谢

This project inherits the [GNU General Public License v3](LICENSE) from classic HMCL. Original source and copyright notices are retained. The inherited code includes components originating in Apache Log4j, Google Gson, and Sun Microsystems’ Nimbus look and feel. See the corresponding source notices for details.

本项目沿用经典 HMCL 的 [GNU GPL v3](LICENSE)，保留原作者和上游版权声明。继承的代码包含源自 Apache Log4j、Google Gson 和 Sun Microsystems Nimbus 外观的组件，详见相应的源码声明。
