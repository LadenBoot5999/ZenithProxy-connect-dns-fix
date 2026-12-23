# ZenithProxy Connect DNS Fix

**English** | [中文](#中文)

## English

### What it is

A small Fabric client patch that removes the reverse DNS (PTR) lookup performed for **bare IPv4 / IPv6 literals** during the Minecraft connect flow, avoiding a stuck "Connecting…" screen and proxy login timeouts.

When Minecraft opens a server connection, its connector thread (`ConnectScreen$1.run`, thread name `Server Connector #N`) holds an `InetSocketAddress` and calls `getHostName()` in some paths to build status/error text. If the address came from a bare IP literal (`123.45.67.89`, `2001:db8::1`, …) and has no cached host name, `getHostName()` falls back to a **PTR (reverse DNS) query**:

- on networks with slow, filtered or unreachable DNS, that call blocks for seconds or longer;
- meanwhile the TCP connection is already open, and the server (especially a proxy such as ZenithProxy) has already started its login timeout;
- the client is still stuck in the lookup and never gets to finish the login flow → the server drops the connection, which shows up as a permanent "Connecting…" or an immediate kick.

This patch **pins the address' host name to the IP literal** (`InetAddress.getByAddress(host, bytes)`), so `getHostName()` never triggers a PTR lookup and the connect flow proceeds immediately.

### What it does (per version)

| Minecraft | Mapping | Mixin target | Hook |
|---|---|---|---|
| **1.21.1 – 1.21.11** | intermediary | `net.minecraft.class_412$1` (`ConnectScreen$1`) | `@WrapOperation` on `InetSocketAddress.getHostName()` in `ConnectScreen$1#run`: if `getHostString()` is a dotted-quad IPv4 literal or a colon-containing IPv6 literal, return it directly; otherwise call the original method |
| **26.4 – 26.4.1** | official | `net.minecraft.client.gui.screens.ConnectScreen$1` | `@WrapOperation` on `Optional.get()` in `run` (the result of `ServerNameResolver.resolveAddress`): if it is an `InetSocketAddress`, rebuild it with `InetAddress.getByAddress(host, bytes)` so the host name is the literal and later `getHostName()` calls skip DNS (covers both IPv4 and IPv6) |

The same jar ships `VersionMixinPlugin`, which enables only the mixin matching the running Minecraft version — the other target simply doesn't exist in that version, so it must not be applied.

### Compatibility

- **Fabric Loader `>= 0.16.0`** (MixinExtras is bundled with the loader — no extra dependency)
- **Java `>= 21`** (1.21.x uses Java 21, 26.4 uses Java 25 — both load the Java 21 bytecode)
- Client-only (`environment: client`), doesn't modify game files, no configuration
- Both hooks use `@WrapOperation` (not `@Redirect`), so they chain cleanly with mods such as ViaFabricPlus that wrap the same calls
- If a 26.4 client already bundles an equivalent reverse-DNS fix, both wrappers are idempotent and just stack
- "ZenithProxy" is only a name: the patch does **not** depend on ZenithProxy and works on any Fabric client for 1.21.1–1.21.11 / 26.4–26.4.1

### Installation

Drop **`ZenithProxy-connect-dns-fix-1.2.0.jar`** into the instance's `mods/` folder and restart. No extra dependencies, no settings.

### Version & artifacts

- Current version: **1.2.0**
- Output: `build/libs/ZenithProxy-connect-dns-fix-1.2.0.jar` (~6 KB) and the `-sources.jar`
- 1.2.0 vs 1.1.0: Fabric Loader requirement lowered from `>=0.19.5` to `>=0.16.0`; `minecraft` range widened to `>=1.21.1 <1.21.12` and `>=26.4 <26.5` (adds 26.4 / 26.4.1); added the 26.4 official-mapping mixin and the version-selecting `VersionMixinPlugin`; the 1.21.x branch now accepts both IPv4 and IPv6 literals.

### Source layout

```
ZenithProxy-connect-dns-fix/
├─ build.gradle / settings.gradle / gradle.properties / gradlew(.bat)
├─ README.md              this file (English + Chinese)
└─ src/main/
   ├─ java/dev/zenithproxy/connectdnsfix/mixin/
   │  ├─ ConnectScreenThreadMixin.java      1.21.x (intermediary, wraps getHostName)
   │  ├─ ConnectScreenThreadMixin264.java   26.4+ (official, wraps Optional.get)
   │  └─ VersionMixinPlugin.java            selects the mixin by MC version
   └─ resources/
      ├─ fabric.mod.json
      └─ zenithproxy-connect-dns-fix.mixins.json
```

Build (offline):

```
set JAVA_HOME=C:\Program Files\Java\jdk-25.0.5.0.2
gradlew.bat build --offline --console=plain
```

### Notes / limitations

- It only fixes the **reverse-DNS-blocking-connect** issue: no packet changes, no game file changes, no extra features.
- If the slow part is **forward resolution** (domain `getByName` / SRV `_minecraft._tcp.*` lookups inside `ServerNameResolver.resolveAddress`), that is a different path and not covered by this patch.
- Only compilation and installation were verified; in-game behaviour (no mixin errors in the log, servers connect normally) is up to a live test.

---

## 中文

### 这是什么

一个面向 Fabric 客户端的轻量补丁：消除 Minecraft 连接流程里对**裸 IPv4 / IPv6 地址**（bare IPv4 or IPv6 literals）做的反向 DNS（PTR）查询，避免「卡在连接中」和代理登录超时。

Minecraft 建立服务器连接时，连接线程（`ConnectScreen$1.run`，线程名 `Server Connector #N`）会拿到一个 `InetSocketAddress`，并在某些路径上调用 `getHostName()` 来拼状态/错误文本。当这个地址是用裸 IP 字面量（例如 `123.45.67.89` 或 `2001:db8::1`）直连解析出来、且没有缓存主机名时，`getHostName()` 会退化成一次 **PTR 反向 DNS 查询**：

- 在 DNS 慢、被污染或不可达的网络环境下，这次查询会阻塞几秒甚至更久；
- 但 TCP 连接其实已经建好，服务器（尤其是 ZenithProxy 这类代理）的登录超时计时已经开始；
- 客户端还卡在反查里没把后面的登录流程走完 → 服务器超时断开，表现为一直「Connecting…」、或者刚连上就被踢。

本补丁把地址的主机名**钉成 IP 字面量**（`InetAddress.getByAddress(host, bytes)`），`getHostName()` 不再触发 PTR 查询，连接流程恢复即时。

### 它做了什么（按版本）

| Minecraft 版本 | 映射命名 | Mixin 目标类 | 钩子 |
|---|---|---|---|
| **1.21.1 – 1.21.11** | intermediary | `net.minecraft.class_412$1`（`ConnectScreen$1`） | `@WrapOperation` 包 `ConnectScreen$1#run` 里的 `InetSocketAddress.getHostName()`：如果 `getHostString()` 是 IPv4 点分四段或含冒号的 IPv6 字面量，就直接返回它；否则走原方法 |
| **26.4 – 26.4.1** | official | `net.minecraft.client.gui.screens.ConnectScreen$1` | `@WrapOperation` 包 `run` 里的 `Optional.get()`（`ServerNameResolver.resolveAddress` 的返回）：结果若是 `InetSocketAddress`，用 `InetAddress.getByAddress(host, bytes)` 重建一个带字面量宿主名的地址，后续 `getHostName()` 不再走 DNS（IPv4 / IPv6 都覆盖） |

同一份 jar 内带 `VersionMixinPlugin`，按运行中的 Minecraft 版本只启用对应的那一个 Mixin——另一套目标类不存在也不会让 mixin 配置失败。

### 兼容性

- **Fabric Loader `>= 0.16.0`**（MixinExtras 为 Loader 内置；不需要额外安装任何前置）
- **Java `>= 21`**（1.21.x 用 Java 21，26.4 用 Java 25，都能加载）
- 纯客户端（`environment: client`），不改游戏本体文件，无配置项
- 两个钩子都用 `@WrapOperation`（而不是 `@Redirect`），所以和 ViaFabricPlus 等同样包装这两个调用的模组可以**链式共存**（不会抢同一个注入点）
- 26.4 的客户端若已自带同样逻辑的反查修复，与本补丁是幂等的 wrap 叠加，不冲突
- 名字里的 ZenithProxy 只是命名，**本补丁不依赖 ZenithProxy**，任何 1.21.1–1.21.11 / 26.4–26.4.1 的 Fabric 客户端都可以装

### 安装

把 **`ZenithProxy-connect-dns-fix-1.2.0.jar`** 丢进对应 Minecraft 实例的 `mods/` 目录，重启游戏即可；不需要其它依赖、不需要设置。

### 版本与产物

- 当前版本：**1.2.0**
- 产物：`build/libs/ZenithProxy-connect-dns-fix-1.2.0.jar`（≈6 KB）与 `-sources.jar`
- 1.2.0 相对 1.1.0：Fabric 要求从 `>=0.19.5` 降到 `>=0.16.0`；`minecraft` 支持范围扩到 `>=1.21.1 <1.21.12` 和 `>=26.4 <26.5`（新增 26.4 / 26.4.1）；新增 26.4 官方映射 Mixin 与按版本选择的 `VersionMixinPlugin`；1.21.x 分支同时支持 IPv4 和 IPv6 字面量。

### 源码结构

```
ZenithProxy-connect-dns-fix/
├─ build.gradle / settings.gradle / gradle.properties / gradlew(.bat)
├─ README.md              本文件（English + 中文）
└─ src/main/
   ├─ java/dev/zenithproxy/connectdnsfix/mixin/
   │  ├─ ConnectScreenThreadMixin.java      1.21.x（intermediary，wrap getHostName）
   │  ├─ ConnectScreenThreadMixin264.java   26.4+（official，wrap Optional.get）
   │  └─ VersionMixinPlugin.java            按 MC 版本选 Mixin
   └─ resources/
      ├─ fabric.mod.json
      └─ zenithproxy-connect-dns-fix.mixins.json
```

构建（离线）：

```
set JAVA_HOME=C:\Program Files\Java\jdk-25.0.5.0.2
gradlew.bat build --offline --console=plain
```

### 说明 / 限制

- 只解决「**反向 DNS 阻塞连接**」这一个问题：不改网络包、不改游戏本体、不附带其它功能。
- 如果慢的是**正向解析**（域名 `getByName` / SRV `_minecraft._tcp.*` 查询，发生在 `ServerNameResolver.resolveAddress`），那是另一条路径，本补丁不处理。
- 只验证了编译与安装；游戏里的实际表现（启动日志无 mixin 报错、连服务器正常）以实机为准。
