# ZenithServer

在 Android 手机上运行 `Minecraft Bedrock Edition` 或 `Minecraft Pocket Edition` 服务端（PocketMine-MP / Nukkit）的管理工具。

基于 [xiaoao5297/ZenithServer](https://github.com/xiaoao5297/ZenithServer) 改进，修复了大量 Bug 和安全漏洞，新增多项功能。

## 与原版的差异

### 新增功能

- **服务器助手** — 整合内网穿透、自动备份、文件管理入口，替代原来的文件 tab
- **崩溃/关闭自动重启** — 服务器意外退出后自动等待 10 秒重启，可在设置中开关
- **快速重启按钮** — 主页新增重启按钮，一键停止并重新启动服务器
- **文件管理器增强** — 支持删除、重命名、复制、剪切、粘贴文件和目录，`.yml`/`.yaml`/`.properties` 文件以图形化配置编辑器打开
- **YAML/Properties 图形编辑器** — 解析配置文件中的注释作为描述，布尔值显示为开关，长按可输入任意值
- **FRP 内网穿透** — 把你的服务器暴露到公网

### 安全修复

- SSL/TLS 证书校验恢复为系统默认（原版信任任意证书，存在 MITM 风险）
- 所有 `Runtime.exec()` 改为数组参数形式，消除命令注入风险
- 服务器进程停止改为 `Process.destroy()`，不再使用 `killall -9` 无差别杀进程
- 移除全局 SSL 设置污染，不会影响第三方库的网络请求

## 编译方式

```bash
# 克隆仓库
git clone https://github.com/Xiaoao5297/ZenithServer.git
cd ZenithServer

# 使用 Gradle wrapper 编译 debug APK
./gradlew assembleDebug

# 编译 release APK（需要签名配置）
./gradlew assembleRelease
```

编译产物在 `app/build/outputs/apk/` 目录下。

## 使用方式

### 首次启动

1. 安装 APK 后打开，授予文件存储权限
2. 进入 **设置** → **安装 PHP**，选择一个 PHP 版本安装
3. 返回主页，点击 **启动** 即可运行 PocketMine-MP 服务器

### 切换 Nukkit

1. 准备 Java 运行环境（JRE tar.gz 包）
2. 进入 **设置** → **安装 Java**，选择 tar.gz 文件
3. 在主页勾选 **Nukkit** 模式，点击 **挂载 Java 库**
4. 将 Nukkit.jar 放入 `/sdcard/Nukkit/` 目录
5. 点击 **启动**

### 功能入口

| 功能 | 位置 |
|---|---|
| 服务器启动/停止/重启 | 主页 |
| 控制台日志 | 底部导航 → 控制台 |
| 内网穿透 (FRP) | 底部导航 → 服务器助手 |
| 自动备份 | 底部导航 → 服务器助手 |
| 文件管理 | 底部导航 → 服务器助手 |
| PHP/Java 安装 | 设置 |
| 崩溃自动重启 | 设置 |

## 许可证

`GNU General Public License v3.0`
```text
PocketMine - A mobile server software for Minecraft Bedrock/Pocket Edition
    Copyright (C) 2026  Xiaoao5297 <ciallo5297@qq.com>

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
```
