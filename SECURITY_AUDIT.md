# PocketServer 安全审计 & 缺陷分析报告

> 基于 **PocketServer** `v1.1.1.0` 源码分析  
> 涵盖安全漏洞、空指针/逻辑缺陷、线程安全问题、资源泄漏、代码质量问题

---

## 目录

1. [严重安全漏洞（高危）](#1-严重安全漏洞高危)
2. [空指针 & 逻辑缺陷](#2-空指针--逻辑缺陷)
3. [线程安全问题](#3-线程安全问题)
4. [资源泄漏 & 性能问题](#4-资源泄漏--性能问题)
5. [代码质量问题](#5-代码质量问题)

---

## 1. 严重安全漏洞（高危）

### 1.1 SSL/TLS 证书校验完全禁用 — MITM 中间人攻击

| 条目 | 内容 |
|------|------|
| **是什么** | 所有加密网络连接不验证服务端证书，可被任意中间人劫持和篡改 |
| **在哪里** | `app/.../utils/ServerUtils.java:371-413` (`openNetConnection()` 方法) |
| **为什么** | `TrustManager` 的 `checkClientTrusted()` 和 `checkServerTrusted()` 为空实现（信任任何证书），`HostnameVerifier.verify()` 始终返回 `true`（接受任意主机名）。且这些设置通过 `HttpsURLConnection.setDefaultSSLSocketFactory/setDefaultHostnameVerifier` **全局生效**，影响应用内所有 HTTPS 连接。 |
| **导致什么** | 所有通过此方法发起的请求（服务端核心下载、urls.json 更新等）均可被中间人攻击者替换返回内容，从而在用户设备上推送恶意 PHP/Java 二进制文件，实现任意代码执行。 |
| **如何修复** | 移除自定义 TrustManager，使用系统默认 SSL 校验；如需自签名证书，应将证书固定（Certificate Pinning）而非全盘信任。 |

```java
// ❌ 错误写法
SSLContext sc = SSLContext.getInstance("SSL");
sc.init(null, new TrustManager[] { new X509TrustManager() {
    public void checkClientTrusted(X509Certificate[] cert, String auth) { }
    public void checkServerTrusted(X509Certificate[] cert, String auth) { }
    public X509Certificate[] getAcceptedIssuers() { return null; }
}}, new SecureRandom());
HttpsURLConnection.setDefaultSSLSocketFactory(sc.getSocketFactory());
HttpsURLConnection.setDefaultHostnameVerifier((host, session) -> true);

// ✅ 正确写法：直接删除上述代码，保留系统默认 SSL
```

---

### 1.2 `Runtime.exec()` 字符串拼接导致命令注入风险

| 条目 | 内容 |
|------|------|
| **是什么** | 使用 `Runtime.exec(String)` 拼接路径和参数，存在命令注入风险 |
| **在哪里** | 多处： |
| | `ServerUtils.java:89` — `exec(getAppDirectory() + "/busybox killall -9 " + ...)` |
| | `ServerUtils.java:457` — `exec("./busybox tar -xf " + writeTo)` |
| | `ServerUtils.java:562-574` — `exec(prefix + "mount ...")` |
| **为什么** | `Runtime.exec(String)` 会将字符串按空格拆分为参数数组。当路径或文件名包含空格、引号、`$()` 等特殊字符时，tokenization 会出错或被利用。`mountJavaLibrary()` 更是通过 `su -c` 以 root 权限执行拼接命令。 |
| **如何修复** | 始终使用 `Runtime.exec(String[])` 数组重载，显式指定每个参数，不依赖 shell 分词。对于复杂的 shell 命令，使用 `ProcessBuilder` 配合数组参数。 |

```java
// ❌ 错误写法（字符串拼接）
Runtime.getRuntime().exec(getAppDirectory() + "/busybox killall -9 php");

// ✅ 正确写法（数组参数）
Runtime.getRuntime().exec(new String[]{
    getAppDirectory() + "/busybox", "killall", "-9", "php"
});
```

---

### 1.3 `killall -9` 杀死系统上所有同名进程

| 条目 | 内容 |
|------|------|
| **是什么** | 使用 `killall -9` 无差别地杀死所有同名进程，不仅限本应用启动的进程 |
| **在哪里** | `ServerUtils.java:89` — `killall -9 php` / `killall -9 java` |
| | `FrpActivity.java:418` — `killall -9 frpc` |
| **为什么** | `killall` 按进程名匹配，不区分进程所属 UID 或父进程。`SIGKILL(-9)` 不能被捕获，被杀的进程无法做任何清理（保存数据、释放资源）。原始开发者自己也在注释中写了 TODO 警告（第 86 行）。 |
| **如何修复** | 记录已启动进程的 PID，仅 kill 自己启动的进程；或利用 Linux cgroups / process group 隔离。 |

---

### 1.4 所有网络请求均经过不安全的 `openNetConnection()`

所有涉及网络下载的功能点都经过 `ServerUtils.openNetConnection()`，意味着**全部存在 1.1 所述的 MITM 风险**：

| 功能 | 位置 | 说明 |
|------|------|------|
| 下载服务端核心 | `SettingsFragment.java:165` `MainActivity.java:767-813` | 从 Jenkins CI 下载 PocketMine/Nukkit Jar/Phar |
| 更新仓库列表 | `SettingsFragment.java:115-116` | 从 raw.githubusercontent.com 下载 urls.json |
| 获取 Jenkins API | `MainActivity.java:771` | 调用 `lastSuccessfulBuild/api/json` |
| 打开浏览器 URL | `MainActivity.java:596-612` | 从 urls.json 读取链接 (此功能本身安全，仅打开浏览器) |

---

## 2. 空指针 & 逻辑缺陷

### 2.1 `urls_json` 空指针访问

| 条目 | 内容 |
|------|------|
| **在哪里** | `MainActivity.java:600` (`openUrlFromJson()`) |
| **是什么** | `urls_json.getString(key)` 在 `urls_json` 为 null 时崩溃 |
| **为什么** | `reloadUrls()` 在 `catch(Exception)` 中静默处理错误（第 590-593 行），失败后 `urls_json` 仍为 null |
| **如何修复** | 调用前加 `if(urls_json == null) return` 检查 |

---

### 2.2 `InputStream.available()` 不可靠

| 条目 | 内容 |
|------|------|
| **在哪里** | `MainActivity.java:211,549-550` |
| **是什么** | 用 `is.available()` 返回值作为缓冲区大小分配数组 |
| **为什么** | `InputStream.available()` 返回的是 **不阻塞可读字节数** 的估计值，不等于文件总大小。对于网络流或压缩流，可能返回 0，导致读到空数据。 |
| **如何修复** | 使用 `ByteArrayOutputStream` 分块读取，或 `Files.readAllBytes()`（API 26+） |

---

### 2.3 `assert` 替代运行时检查

| 条目 | 内容 |
|------|------|
| **在哪里** | `MainActivity.java:326,364` (`assert choose != null`) |
| **是什么** | 使用 Java `assert` 关键字做 null 检查，但 assert 可在 JVM 启动时被禁用 |
| **为什么** | Android 默认不启用 assert。`assert` 只应在单元测试中使用，不应作为生产环境的防御性编程手段。 |
| **如何修复** | 替换为 `Objects.requireNonNull(choose)` 或显式 `if(choose == null) return` |

---

### 2.4 配置编辑器新增 Key 被静默丢弃

| 条目 | 内容 |
|------|------|
| **在哪里** | `ConfigEditorActivity.java:221-248` (`saveFile()`) |
| **是什么** | 保存时遍历原文件行，只替换已有 key；UI 上新增的 key 不会写入文件 |
| **为什么** | `saveFile()` 逐行读取原文件进行替换，新增的条目在迭代中从未被匹配，因此永远不会被追加到输出 |
| **如何修复** | 遍历完原文件后，将 entries 中未匹配的新条目追加到末尾 |

---

### 2.5 通知频道 ID 在 Android 8 以下为空字符串

| 条目 | 内容 |
|------|------|
| **在哪里** | `ServerService.java:20` |
| **是什么** | `channelId` 先初始化为 `""`，仅在 API 26+ 的 if 块内被设为 `"running"` |
| **为什么** | 虽然 Android 8 以下不要求通知频道，但 `NotificationCompat.Builder` 构造函数仍会收到空字符串 |
| **如何修复** | 将 `String channelId = "running"` 提前到 if 块外部，或使用常量 |

---

### 2.6 `ExternalStorageDirectory` 可能返回 null

| 条目 | 内容 |
|------|------|
| **在哪里** | `ServerUtils.java:26-27` |
| **是什么** | `Environment.getExternalStorageDirectory()` 在外部存储不可用时返回 null，且这些静态字段在类加载时初始化 |
| **导致什么** | 类加载时 NPE，应用直接崩溃 |
| **如何修复** | 改为懒加载，检查 null |

---

### 2.7 `getAcceptedIssuers()` 返回 null

| 条目 | 内容 |
|------|------|
| **在哪里** | `ServerUtils.java:394` |
| **是什么** | `getAcceptedIssuers()` 返回 `null`，部分 SSL 实现会因此抛出 NPE |
| **如何修复** | 返回空数组 `new X509Certificate[0]` |

---

### 2.8 Boolean Switch 状态不一致

| 条目 | 内容 |
|------|------|
| **在哪里** | `ConfigEditorActivity.java:98-113, 194-199` |
| **是什么** | 布尔值的 Switch 组件长按后可设置为任意字符串值，但 Switch 开关状态与值不再相关 |
| **如何修复** | 长按修改值时同步 Switch 的 checked 状态，或禁止布尔值被改为非布尔值 |

---

## 3. 线程安全问题

### 3.1 `currentLog` 数据竞争

| 条目 | 内容 |
|------|------|
| **在哪里** | `ConsoleFragment.java:131, 272-298` |
| **是什么** | `currentLog` 在 `logLine()` 中在 `synchronized(logLock)` 块内写入（第 274 行），但在 `onStart()` 中读取时（第 131 行）**没有同步** |
| **导致什么** | 写线程和 UI 线程之间存在数据竞争，可能读到陈旧或不一致的数据，导致显示异常 |
| **如何修复** | 读取 `currentLog` 时也加 `synchronized(logLock)` |

```java
// ❌ 无同步读取
label_log.setText(currentLog);

// ✅ 同步读取
synchronized(logLock) {
    label_log.setText(currentLog);
}
```

---

### 3.2 `serverProcess/stdout/stdin` 无保护并发访问

| 条目 | 内容 |
|------|------|
| **在哪里** | `ServerUtils.java:29-31`（static 字段） |
| **是什么** | `serverProcess`, `stdout`, `stdin` 三个 static 字段被多线程无序读写： |
| | `runServer()` 在**新线程**中写入（第 168-170 行） |
| | `writeCommand()` 在任意线程中读取 `stdin`（第 283 行） |
| | `isRunning()` 在 UI 线程中读取 `serverProcess`（第 102 行） |
| | `killServer()` 在任意线程中读取 `serverProcess`（第 83 行） |
| **为什么** | 所有访问均无 `synchronized`、`volatile` 或 `AtomicReference` 保护。Java 内存模型不保证一个线程的写入对其他线程可见。 |
| **如何修复** | 使用 `volatile` 或 `AtomicReference`，或在关键路径上加锁 |

---

### 3.3 `isManualStop` 静态可变字段

| 条目 | 内容 |
|------|------|
| **在哪里** | `ServerUtils.java:260` |
| **是什么** | `public static boolean isManualStop = false` — 多线程访问无同步 |
| **为什么** | 被 `writeCommand()` 线程、UI 线程、监控线程同时读取和写入，修改不一定对其他线程可见 |
| **如何修复** | 改为 `AtomicBoolean` 或 `volatile boolean` |

---

## 4. 资源泄漏 & 性能问题

### 4.1 `getView()` 中做磁盘 I/O

| 条目 | 内容 |
|------|------|
| **在哪里** | `FrpActivity.java:209-219` |
| **是什么** | ListView 的 `getView()` 在 UI 线程中读取日志文件：`BufferedReader(r)` → `FileInputStream(logFile)` |
| **为什么** | `getView()` 在列表滚动时会被频繁调用。磁盘 I/O 在主线程执行会导致 UI 卡顿甚至 ANR。 |
| **如何修复** | 在后台线程异步加载日志文件，加载完成后通过 Handler 更新 TextView |

---

### 4.2 每行日志都开关 FileOutputStream

| 条目 | 内容 |
|------|------|
| **在哪里** | `FrpActivity.java:261`（`startFrpc` 的循环内） |
| **是什么** | 每读取一行 frpc 输出，就打开和关闭一次日志文件：`new FileOutputStream(logFile, true)` / `.close()` |
| **为什么** | 频繁的文件打开/关闭操作极大地浪费系统调用资源，拖慢写入速度 |
| **如何修复** | 在循环开始前打开 FileOutputStream，循环结束后关闭；或使用 BufferedWriter |

```java
// ❌ 错误写法（每条日志开关文件）
while ((l = br.readLine()) != null) {
    FileOutputStream lfos = new FileOutputStream(logFile, true);
    lfos.write(...);
    lfos.close();
}

// ✅ 正确写法（流复用）
FileOutputStream lfos = new FileOutputStream(logFile, true);
BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(lfos));
while ((l = br.readLine()) != null) {
    writer.write(l + "\n");
    writer.flush();
}
writer.close();
```

---

### 4.3 大量 `catch(Exception ignored)` 吞掉错误

| 条目 | 内容 |
|------|------|
| **在哪里** | 全仓库约 **30+ 处** |
| **典型位置** | `ServerUtils.java:92-95, 137-140, 205-207, 339-342, 344-346, 419-420` 等 |
| **是什么** | 捕获异常后空 catch 块或不打印日志的 `ignored` |
| **为什么** | 异常被完全静默，运行时错误无法被定位和调试，导致问题难以排查 |
| **如何修复** | 至少使用 `Log.e(TAG, "...", e)` 打印异常堆栈 |

---

## 5. 代码质量问题

### 5.1 字段拼写错误

| 条目 | 内容 |
|------|------|
| **在哪里** | `TerminalColorConverter.java:141` |
| **是什么** | `public boolean modfied = false;` — `modified` 拼写为 `modfied` |
| **为什么** | 该字段在本类相关的旧实现（`sequence()`/`parseLine()`）中使用。虽然当前主逻辑不依赖它，但仍是一种代码异味。 |

---

### 5.2 不可达/死代码

| 条目 | 内容 |
|------|------|
| **在哪里** | `TerminalColorConverter.java:143-269`（`sequence()`、`parseLine()`、`parseMultiLines()` 三个方法） |
| **是什么** | 三个方法均未被任何地方调用。实际使用的只有 `control2html()`（第 51 行） |
| **为什么** | 这些废弃的方法有自己的独立实现（不同解析逻辑），留有重复逻辑的 bug（如第 138 行 `parseInt` 的负数计算 `-num`）。 |
| **如何修复** | 删除废弃方法及关联的 `modfied` 字段 |

---

### 5.3 硬编码路径

| 条目 | 内容 |
|------|------|
| **在哪里** | `ServerUtils.java:48` |
| **是什么** | `new File("/data/user/0/net.fengberd.minecraftpe_server/files/")` — 硬编码包名路径 |
| **为什么** | 如果包名更改（如 fork 后重新打包），路径会失效。硬编码不应出现在生产代码中。 |
| **如何修复** | 使用 `Context.getFilesDir()` 动态获取；仅将硬编码路径作为最后 fallback |

---

### 5.4 全局 SSL 设置污染

| 条目 | 内容 |
|------|------|
| **在哪里** | `ServerUtils.java:398-399` |
| **是什么** | `HttpsURLConnection.setDefaultSSLSocketFactory()` 和 `setDefaultHostnameVerifier()` 是 **JVM 全局设置** |
| **为什么** | 调用一次后，应用中**所有**使用 HttpsURLConnection 的代码（包括第三方库）都会使用被篡改过的 SSL 校验，不再安全 |
| **如何修复** | 仅对单独的 URLConnection 设置 SSLSocketFactory，不修改默认值 |

---

---

## 附录 A：剩余待修复小问题

以下问题均已评估为低风险，建议在后续迭代中清理：

### A.1 `exec(String)` 字符串拆分形式未统一

| 条目 | 内容 |
|------|------|
| **是什么** | `Runtime.exec()` 调用使用字符串重载而非数组重载，依赖 shell 分词 |
| **在哪里** | `MainActivity.java:365-368` |
| **为什么** | 代码为 `Runtime.getRuntime().exec("../busybox tar zxf nukkit_library.tar.gz", new String[0], new File(...))`。虽然参数字面量是硬编码的，不存在实际注入风险，但与代码库中其他统一使用数组形式的地方不一致。 |
| **如何修复** | 改为数组形式： |

```java
// 当前写法
Runtime.getRuntime().exec("../busybox tar zxf nukkit_library.tar.gz", ...);

// 推荐写法
Runtime.getRuntime().exec(new String[]{
    "../busybox", "tar", "zxf", "nukkit_library.tar.gz"
}, ...);
```

---

### A.2 `currentLog` 后台线程无同步读取

| 条目 | 内容 |
|------|------|
| **是什么** | `ConsoleFragment.currentLog` 在 UI 线程的读取已加锁，但在后台线程的 `toString()` 读取未加锁 |
| **在哪里** | `MainActivity.java:281` |
| **为什么** | `SpannableStringBuilder` 非线程安全。虽然 `toString()` 构造新字符串不太可能崩溃，但并发写入时内部字符数组可能处于不一致状态，理论上可读到损坏数据。 |
| **如何修复** | 读取前加 `synchronized(logLock)`： |

```java
String logText;
synchronized(ConsoleFragment.logLock) {
    logText = ConsoleFragment.currentLog.toString();
}
os.write(logText.getBytes(StandardCharsets.UTF_8));
```

---

### A.3 零散 `catch(Exception ignored)` 未打日志

| 条目 | 内容 |
|------|------|
| **是什么** | 代码库中仍有数处 `catch(Exception ignored) { }` 空块或仅打印简短消息 |
| **在哪里** | `MainActivity.java:501, 710, 846, 873` 等处 |
| **为什么** | 异常被完全静默，运行时错误无法被定位和调试 |
| **如何修复** | 至少使用 `Log.e(TAG, message, e)` 打印异常堆栈 |

---

## 附：涉及网络下载的所有功能一览

见 [NetworkDownloadFunctions.md](./NetworkDownloadFunctions.md) 或参考主文档的总结：

| 功能 | 调用链 | 协议 | 风险 |
|------|--------|------|------|
| 下载服务端核心 | SettingsFragment → downloadServer → getInternetString + downloadFile → openNetConnection | HTTPS | MITM |
| 更新 urls.json | SettingsFragment → downloadFile → openNetConnection | HTTPS | MITM |
| 获取 Jenkins API | downloadServer → getInternetString → openNetConnection | HTTPS | MITM |
| 打开浏览器 | openUrlFromJson → Intent.ACTION_VIEW | 系统浏览器 | 安全 |

---

## 总结

PocketServer 整体设计和功能定位清晰，作为一个在 Android 上运行 Minecraft 服务端的工具，其功能性实现完整。然而在**安全性方面存在严重短板**，最主要的风险是 **SSL/TLS 证书校验完全禁用**，结合 `Runtime.exec` 的字符串拼接和全局 SSL 设置污染，构成了一条从网络劫持到代码执行的完整攻击链。

建议优先修复顺序：
1. **SSL 校验** — 移除自定义 TrustManager，恢复系统默认
2. **Runtime.exec** — 全部改为数组参数
3. **`killall -9`** — 改为按 PID 杀进程
4. **线程安全** — 修复 `currentLog`、`serverProcess` 等数据竞争
5. **资源泄漏** — 优化 FrpActivity 的 FileOutputStream 模式
6. **`catch` 日志** — 至少打 Log 而不是完全吞噬

---

*报告生成日期: 2026-07-28 | 基于 commit 时的 master 分支源码*
