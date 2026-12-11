# Novel Reader

Novel Reader 是一个用于 IntelliJ IDEA 的轻量级本地小说阅读插件，目标是在不离开 IDE 的情况下完成本地小说阅读、章节导航、阅读样式调整和划词查词。

当前版本：`0.11.7`

## 目标环境

- IntelliJ IDEA 2026.3.1（兼容构建分支 `263.*`）
- IntelliJ Platform 构建分支 `263`
- JDK / JetBrains Runtime 25
- 已启用 IDEA 自带的 Web Browser (JCEF) 插件

## 主要功能

### 阅读入口与 Neat Reader

- `Tools -> Novel Reader` 菜单入口。
- 右侧 `Novel Reader` 工具窗口，包含“本地阅读”“书架”和“Neat Reader”三个 Tab。
- **书架**：「最近阅读」+「我的收藏」两个分区，使用自动换行的书籍网格卡片；卡片常驻显示放大的封面、最多两行书名和最后阅读时间（`3 小时前` / `昨天` / `2026-09-21`），收藏 / 移除放在卡片底部右侧，阅读进度、格式和完整路径通过鼠标悬浮查看；
  点卡片续读、点 ★ 收藏 / 取消收藏、点 ✕ 从历史移除，另有「打开书籍」与「清空历史」（只清未收藏的）。
  书架是**应用级**的（存在 `bookshelf.xml`），换工程不丢；封面在后台单线程懒加载，最长边 320 px 的缩略图缓存
  在 IDEA 系统缓存目录，文件名用 `sha1(path)_size_mtime.png` 做指纹，书被替换后自动失效。
- 内嵌 Neat Reader Web 端，默认打开 `https://www.neat-reader.cn/webapp`，并提供官网和外部浏览器打开入口。
- Neat Reader 内嵌页按离散档位自动缩放：插件先由窗口宽度反推「站点看到的 CSS 视口宽度」，再选档，并带迟滞带，临界附近不会反复抖动；目标优先保证"不错版"（不出现宽屏窄列版式）。
- Neat Reader 手动缩放会被记住并锁定，点「跟随窗口」可解锁回到自动换档。
- Neat Reader 新窗口拦截脚本只在页面加载完成后注入，并带校验与重试，降低空白弹窗概率。

### 书籍解析

- TXT 文件读取，支持 UTF-8、GB18030、GBK 编码回退。
- EPUB 文件读取：解析 `container.xml` / OPF manifest / spine，按阅读顺序提取 XHTML 正文。
- EPUB 编码加固：编码探测按「BOM → UTF-8 严格解码 → 声明编码白名单 → GB18030 → Big5 → UTF-8 兜底」的强信号优先顺序执行；
  对**书本身被二次转码过**的乱码（`ä½œä¸º…`）按反向映射还原；DOM 解析改走字符流，避免被文件里陈旧的 `encoding=` 声明二次解码。
- EPUB 脚注和基础复杂排版还原：脚注引用、章节末尾注释、标题、列表、引用、表格、图片 alt、ruby 注音和强调文本会转成更适合纯文本阅读的结构。
- EPUB 图片显示：正文里的 `<img>` 会渲染成图片块，排版高度只取文件头探测到的内建宽高（**不解码**），
  位图在后台线程解码后再 repaint，不会引起正文重排。SVG 等拿不到内建尺寸的按固定占位框渲染。

### 章节识别

- **EPUB 由目录驱动**：优先读 `nav.xhtml`、没有则读 `toc.ncx`。两种都支持是硬要求 —— 只认 nav 会在只有 NCX 的书上直接退化。
  层级按「每层条目数落在 `[8,120]` 取最深合格层，再并上更浅层里的叶子条目」自动选择，不用人工指定。
- **章节标题取自目录**，不再用 spine 文件名或 `h1`/`title` 猜；裸的「§1」会按父标题补全成「第一篇 世界作为表象初论 · §1」。
  目录缺失时自动降级为「一篇 spine 一章」。
- **TXT 用规则表识别**：8 条规则分强弱。强规则（`第N章/回/节/卷/集/部/篇`、`卷N/篇N/章N`、英文 `Chapter/Part/Prologue/…`、
  独立标题词、Markdown `#`）命中即认；弱规则（中文序号 `一、`、阿拉伯序号 `1.`、罗马数字 `IV.`）
  额外要布局证据（本行是首行 / 上一行是空行 / 上一行以句末标点结尾），从而不把正文里的编号列表当成章。
- **章节区间连续覆盖 `0..全文长度`**，不留无处归属的空洞：短前导把首章起点钳到 0，长前导才补一个「开头」章。
- 上一章 / 下一章 / 章节下拉框导航。

### 脚注

- 两条识别通道：标注通道（`epub:type` / `class` / `id` 带脚注语义）与互指锚点通道（双向 `#frag` 配对）。
  互指通道用**结构性判据**（注释条目那个锚点必须领衔其所在块）判定，**不要求两端编号相等**
  —— 很多转换器给注释条目的编号是按小节重新起算的，要求相等会整片漏掉。
- **注释区容器会继续下钻**：`<section id="footnotes">` 这类外层容器不再抢命中，里面的 `<aside id="fnN">` 每条单独成一条注释。
- 正文脚注引用显示为可点击的 `[注N]`，弹窗直接显示注释正文、不做跳转；
  弹窗标题保留书里原本的标记（如 `[1]`），便于和插件编号对不上时排查。
- **注释按章归属**：本章首次引用到的注释写在本章末尾【注释】，从没被引用过的在文档末尾兜底；
  配对键是 `文档#id` 全书唯一，跨文档复用 id 的老书不会串章显示错注释。
- 脚注引用内联排版：正文里的脚注引用 `[注N]` **跟前后正文排在同一行**（不再被强制换行，也不再多出空行）。
  XHTML 源码里的缩进换行是给人看源码用的、不是语义换行，数据层先把它们折叠成空格，
  渲染层再把连续的可内联块并成一段折行；段落分隔仍由块内容自带的换行表达，不会因此粘连。
- 脚注标记着色：正文里的 `[注N]` 与章末注释条目开头的 `[注N]` 用**区别于正文的颜色并加下划线**显示，
  一眼能看出哪些字是注解入口。颜色跟随阅读主题换算（浅底深蓝、深底亮蓝），并按 WCAG 对比度兜底，
  保证在任何主题下都清晰可辨。只有含脚注的行才走分段绘制，纯正文行的绘制开销不变。

### 阅读与渲染

- 全书虚拟阅读渲染：滚动条对应整本书连续高度，只绘制当前可见行，章节边界不再替换正文内容。
- 窗口缩放时延迟重排并按可视锚点恢复，减少缩放过程中的卡顿和章节漂移。
- 图片灯箱：点击正文图片可放大查看，支持滚轮缩放、拖拽平移、1:1、适配窗口，Esc 关闭。
- 热区手型光标：鼠标移到脚注引用或图片上会变成手型。开了「隐藏光标」时手型光标仍然优先显示，
  否则隐藏光标会让注解和图片点不到。
- 阅读记录持久化：保存全书字符偏移、原文锚点和章节内进度，降低窗口大小、字号、行距变化对恢复位置的影响。
- 重新打开同一本 TXT/EPUB 或重启 IDE 后，会优先按上次阅读锚点恢复，避免从头开始。
- 虚拟阅读组件按行保存字符位置，提升行尾选字和跨行拖选稳定性。
- 阅读区右侧选字缓冲，方便选中行尾最后一个字。

### 阅读样式与工具

- 字号、行距、字体、多档字重、文字颜色、主题和阅读宽度调整。
- 本章进度和全书进度显示。
- 阅读快捷键。
- 隐藏鼠标光标。
- 紧凑工具栏，高级设置默认隐藏。
- 文字按钮 / 简略图标按钮两种工具栏显示方式。
- 选中文本后右键进行本地词典查找、汉典查词、百度搜索和复制。

## Neat Reader 缩放调参

内嵌网页的自动缩放以「站点看到的 CSS 视口宽度」为目标（CEF 语义：`cssWidth = 窗口像素宽 / zoomFactor`），目标区间写在
`NeatReaderPanel.kt` 的 `TARGET_CSS_WIDTH_MIN` / `TARGET_CSS_WIDTH_MAX` 两个常量里。站点真实断点需要真机测量，测量方法：

1. `Help -> Show Log in ...` 打开 IDE 日志，搜索 `Neat Reader 缩放`。
2. 缓慢拖动工具窗口宽度，日志会逐档打印：

   ```text
   Neat Reader 缩放[resize 防抖] viewportWidth=1180 zoomLevel=0.80 zoomFactor=1.157 cssWidth=1020 档位=2 显示=115% 目标区间=[600,1024] 迟滞=40 locked=false
   Neat Reader 页面回报: metrics innerWidth=1020 clientWidth=1020 bodyWidth=1020
   ```

3. 找到**第一次出现「双列 / 窄正文 + 侧边栏」版式**的那一行，把它当时的 `cssWidth`（或 `innerWidth`）记下来，
   把 `TARGET_CSS_WIDTH_MAX` 改成比它小 40~80 的值。
4. 反之，若窄窗口下正文被挤压或出现横向滚动，把那一刻的 `cssWidth` 记下来，把 `TARGET_CSS_WIDTH_MIN` 改成比它大 40~80 的值。
5. 档位切换太迟钝或太敏感时调 `HYSTERESIS_CSS_PX`；相邻档肉眼看不出区别时把 `ZOOM_LEVEL_STEP` 调大。

改完重新编译即可，不需要动其它逻辑。手动「缩小 / 放大」会被持久化并锁定自动换档，点「跟随窗口」解锁。

### 排查：宽窗口下「保不错版」失效

缩放档位受 `MIN_ZOOM_LEVEL` / `MAX_ZOOM_LEVEL`（默认 `-3.0 ~ 3.0`，对应倍率 `0.578 ~ 1.728`）限制。
如果窗口太宽，需要的放大倍率超过上限，`cssWidth` 就压不回 `TARGET_CSS_WIDTH_MAX`，宽屏版式仍会出现。
这时日志里会有明确的 WARN：

```text
Neat Reader 缩放已达上限，cssWidth 压不回目标区间：viewportWidth=2000 zoomLevel=3.00 zoomFactor=1.728 cssWidth=1157 目标区间=[600,1024] ...
```

**排查顺序**：先搜日志里有没有 `缩放已达上限` / `缩放已达下限`。

- **有** → 根因是缩放上下限被夹住，**改 `TARGET_CSS_WIDTH_MAX` 是无效的**，应放宽 `MAX_ZOOM_LEVEL`（窄窗口则放宽 `MIN_ZOOM_LEVEL`）。
- **没有** → 才是断点猜错了，按上面第 3 步调 `TARGET_CSS_WIDTH_MAX`。

## 划词查词

阅读区选中文字后右键可使用：

- `本地词典查找`：在插件内弹窗显示本地词典结果。
- `汉典查词`：打开汉典网页进行外部查词。
- `百度搜索`：打开百度搜索作为兜底。
- `复制`：复制选中文本。

本地词典数据来自 [pwxcoo/chinese-xinhua](https://github.com/pwxcoo/chinese-xinhua)，当前随插件打包的资源包括：

- `src/main/resources/dictionary/word.json`
- `src/main/resources/dictionary/ci.json`
- `src/main/resources/dictionary/chinese-xinhua-LICENSE`

`chinese-xinhua` 使用 MIT License，版权信息为 `Copyright (c) 2018 PWXCOO`。本项目保留了其许可证文件。该词典数据由原项目整理自网络公开资料，若用于公开分发或上架插件市场，请自行评估数据来源和版权风险。

## 构建

在本机 macOS 上，可以直接使用已安装的 IDEA 2026.3 SDK 离线编译、打包和运行回归检查：

```sh
python3 scripts/build-idea-2026.py
python3 scripts/test-idea-2026.py
```

默认使用 `/Applications/IntelliJ IDEA.app/Contents`；其他安装位置可通过 `IDEA_SDK` 指定。
安装包为 `build/distributions/Novel-Reader-0.11.7-idea2026.3.zip`，在插件设置中选择「从磁盘安装插件」，直接选择 ZIP 即可。
旧的 `0.11.6-idea2023.1.1` 安装包限制为 `231.*`，升级 IDEA 后应换装新版。

推荐使用项目自带 Gradle Wrapper：

```powershell
.\gradlew.bat buildPlugin
```

如果已经安装 Gradle，也可以运行：

```powershell
gradle buildPlugin
```

生成的插件 ZIP 位于：

```text
build/distributions/
```

如果在 Windows 上使用 IntelliJ IDEA 自带 JBR 25 构建，可以参考：

```powershell
$env:JAVA_HOME='D:\software\IntelliJ IDEA 2026.3.1\jbr'
$env:Path="$env:JAVA_HOME\bin;$env:Path"
.\gradlew.bat buildPlugin --no-daemon
```

## 本地开发

1. 使用 IntelliJ IDEA 打开项目根目录。
2. 等待 Gradle 同步完成。
3. 在 Gradle 工具窗口运行 `buildPlugin` 生成插件包。
4. 在 IntelliJ IDEA 中通过 `Settings -> Plugins -> Install Plugin from Disk...` 安装 `build/distributions/` 下的 ZIP。

## 说明

- 插件目前优先面向 TXT 和 EPUB 小说阅读，暂不支持 PDF、MOBI 或在线书源。
- `0.9.0` 是 breaking change：EPUB 章节改由目录驱动后 `plainText` 有变化（增量全部是章节边界的空行和 `[注N]` 标记，正文内容不变），
  旧版本保存的阅读位置会漂移几行，靠原文锚点可恢复到正确文字附近。
- EPUB 目录层级是自动选择的（`[8,120]` 取最深合格层）。个别书若层级特殊可能偏粗或偏细，
  例如某本只有 4 条二级条目的书会按规则合并到父章节（内容不丢，只是不单独成章）。
- 本地词典采用首次查词时懒加载，首次查询可能略慢。
- 词典 JSON 数据会显著增加插件包体积，当前版本选择随包内置，后续可考虑改为可选下载数据包。
