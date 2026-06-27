# Music Downloader

批量下载酷我音乐歌曲的 Java 命令行工具，支持从 `play_detail` 页面链接或 CDN 直链下载 MP3 音频文件。

## 环境要求

| 依赖 | 最低版本 |
|------|----------|
| JDK | 11+ |
| Maven | 3.6+ |

## 快速开始

### 1. 编辑下载列表

在项目根目录的 `download_list.txt` 中粘贴歌曲链接，一行一个：

```
# 方式一：粘贴 kuwo.cn 歌曲页面链接（推荐，自动获取歌名和歌手）
https://kuwo.cn/play_detail/594551679

# 方式二：F12 抓取 CDN 直链（复制后直接粘贴）
https://lv-sycdn.kuwo.cn/66ec3f.../resource/.../M800000BeqZB1QfJce.mp3
```

以 `#` 开头的行为注释，空行会被忽略。

### 2. 运行

```bash
mvn exec:java
```

### 3. 查看结果

下载的文件保存在 `downloads/` 目录，文件名格式为 `歌手 - 歌名.mp3`。

## 使用方式详解

### 方式一：play_detail 页面链接（推荐）

1. 在浏览器打开酷我音乐任意歌曲页面，如 `https://kuwo.cn/play_detail/594551679`
2. 复制浏览器地址栏的完整链接
3. 粘贴到 `download_list.txt`

程序会自动解析歌曲名、歌手，并获取真实 MP3 下载地址。

### 方式二：F12 Network 抓取 CDN 直链

当歌曲页面无法正常解析时，可直接抓取音频直链：

1. 浏览器打开歌曲页面 `https://kuwo.cn/play_detail/xxxx`
2. 按 **F12** 打开开发者工具
3. 切换到 **Network**（网络）标签
4. 在筛选框输入 `mp3`
5. 点击页面上的**播放按钮**
6. 在 Network 中找到以 `mp3` 结尾的请求（通常在 `resource/` 路径下）
7. 右键该请求 → **Copy** → **Copy link address**
8. 粘贴到 `download_list.txt`

> **注意**：CDN 直链有时效性，短时间内有效。建议优先使用方式一。

## 运行输出示例

```
=== Music Downloader v1.0 ===

Found 3 URL(s) to process.

[1/3] https://kuwo.cn/play_detail/594551679
  [INFO] Kuwo resolved: 落日微醺 - 黄昏（纵然青丝如霜）

Downloading: 落日微醺 - 黄昏（纵然青丝如霜）.mp3  [==============================] 100.0%
[OK  ] 落日微醺 - 黄昏（纵然青丝如霜）.mp3 (177.3 KB)

[2/3] https://lv-sycdn.kuwo.cn/.../M800000BeqZB1QfJce.mp3
  [INFO] Direct resolved: Direct Download - M800000BeqZB1QfJce

Downloading: Direct Download - M800000BeqZB1QfJce.mp3  [==============================] 100.0%
[OK  ] Direct Download - M800000BeqZB1QfJce.mp3 (1.2 MB)

[SKIP] 已存在的歌曲.mp3 (already exists)

======================================
Done: 2 succeeded, 1 skipped, 0 failed out of 3 total
Files saved to: D:\Project_Base\Java\downLoadPro\downloads
======================================
```

## 输出状态说明

| 状态 | 含义 |
|------|------|
| `[OK]` | 下载成功 |
| `[SKIP]` | 文件已存在，跳过 |
| `[ERROR]` | 下载失败（网络错误、链接失效等） |
| `[WARN]` | 无法识别对应平台的链接 |

## 项目结构

```
downLoadPro/
├── pom.xml                              # Maven 构建配置
├── download_list.txt                    # 下载链接列表（一行一个）
├── README.md
├── .gitignore
└── src/main/java/com/downloader/
    ├── App.java                         # 程序入口
    ├── model/
    │   └── ResolvedSong.java            # 歌曲信息（歌名、歌手、下载地址）
    ├── resolver/
    │   ├── UrlResolver.java             # 解析器接口（可扩展）
    │   ├── KuwoUrlResolver.java         # kuwo.cn 页面链接解析
    │   └── DirectMp3UrlResolver.java    # CDN 直链解析
    ├── parser/
    │   └── DownloadListParser.java      # 读取并解析 download_list.txt
    ├── downloader/
    │   └── SongDownloader.java          # HTTP 流式下载 + 进度条
    └── manager/
        └── DownloadManager.java         # 编排器，串联全部组件
```

## 扩展其它音乐平台

项目采用策略模式，添加新平台只需两步：

1. 在 `resolver/` 下新建类实现 `UrlResolver` 接口
2. 在 `DownloadManager.java` 中注册一行：

```java
this.resolvers.add(new XxxResolver(httpClient, objectMapper));
```
