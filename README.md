# 浮岛 · IslandHub

[简体中文](#简体中文) · [English](#english)　|　Android 10+ · Java · v1.8 · `dev.ben.island`

浮岛把时间、音乐控制、通知和持续活动放在屏幕顶部的同一个胶囊里。三合一圆环用一枚图标显示蜂窝信号、Wi-Fi 和电量，可以独立摆放，也可以嵌入胶囊。

IslandHub puts the clock, playback controls, notifications and ongoing activities in a single Android overlay. A separate or embedded ring shows cellular signal, Wi-Fi and battery level at a glance.

![时钟、播放与通知下拉示意图 · Clock, playback and notification preview examples](docs/overview.svg)

*界面示意，使用示例内容。应用界面为简体中文。 · Illustrations with sample data. The app interface is in Simplified Chinese.*

## 简体中文

[首次使用](#首次使用) · [手势](#手势与快捷操作) · [自动轮播](#自动轮播) · [通知](#通知自动下拉) · [分场景显示](#分场景显示) · [圆环校准](#校准三合一图标) · [三星设置](#三星-one-ui-85-的重复提示) · [构建](#从源码构建)

### 首次使用

1. 使用可信来源的安装包，或按[构建步骤](#从源码构建)生成 `IslandHub-1.8.apk`，传到手机后打开安装。覆盖更新需要相同签名。如果同时运行 O.status 等悬浮图标，建议先关掉重复的显示项。浮岛不会导入其他应用的设置。
2. 打开浮岛，按提示允许「在其他应用上层显示」。如果系统打开应用列表，选择「浮岛」。回到首页，点按或横滑切换「灵动岛」与「三合一」标签，分别打开需要的模块。
3. 想听歌时随时控制播放，在「灵动岛 → 音乐与通知」打开「音乐控制」，按提示授予「通知使用权」。播放一首歌，从胶囊向下滑即可试用。只想看时间和圆环，可以跳过这一步。
4. 想看新消息，打开「应用通知」。可先用「内容与位置 → 消息」预览样式，再让另一台设备发来一条真实消息，检查通知使用权和来源过滤是否生效。
5. 点右上角「权限」调整运行方式。关闭两个主开关，或在常驻运行通知中点「全部关闭」，可停止悬浮服务。勾选「开机恢复」后，系统允许时会在重启解锁后恢复之前的模块。

**推荐初始设置**　打开两个主开关，选「合并显示 → 居中」，开启时间、日期、音乐控制和应用通知。打开「持续活动」及「通知自动下拉」，关闭「自动轮播」和「固定时间和日期」。空闲时显示时钟，播放时保持歌曲，新消息短暂下拉，收起后仍能随时控制音乐。

### 权限和隐私

| 权限或设置 | 用途 | 何时需要 |
| --- | --- | --- |
| 在其他应用上层显示 | 创建普通悬浮窗 | 显示胶囊或独立圆环 |
| 允许浮岛发送通知 | 显示运行状态和「全部关闭」按钮 | 需要从通知栏管理服务时 |
| 通知使用权 | 获取系统发布的通知和媒体会话 | 音乐、消息和持续活动共用。授权范围比单独控制播放更广 |
| 辅助功能 · 顶层显示 | 在状态栏区域接收触摸，按需识别默认桌面 | 可选。桌面和应用内使用不同规则时需要连接 |

如需顶层显示，在「权限 → 辅助功能 · 顶层显示」查看说明，再到系统「已安装的应用程序」选择「浮岛 · 顶层显示」。服务不读取窗口节点、不截屏、不模拟手势，无需录屏。若系统提示限制访问，请先阅读 [Android 受限制设置说明](https://support.google.com/android/answer/12623953?hl=zh-Hans)，仅在信任安装包时决定是否授权。可在系统设置撤销授权。

[应用清单](app/src/main/AndroidManifest.xml)未申请联网、定位或读取电话状态权限。设置、排除的包名和最近一次可检测的中断时间及原因保存在本机。消息仅在内存中暂存，不保存通知历史。默认仅提示来源，打开详情前请考虑旁人和投屏可见性。

### 手势与快捷操作

| 操作 | 效果 |
| --- | --- |
| 点按收起的胶囊 | 展开当前时钟、音乐、通知或活动卡片 |
| 从任意页面的胶囊下滑 | 优先打开正在播放的音乐，其次是可用的持续活动，再次是当前页 |
| 在收起的音乐页横滑 | 上一首或下一首。播放器支持定位时，可在展开卡片拖动进度条 |
| 点按下拉消息或横滑提示 | 点按查看详情，横滑仅收起浮岛提示，原通知保留在系统中 |
| 点「打开」或「类别」 | 有对应入口时，进入来源应用或系统通知类别设置 |
| 点上箭头、胶囊或卡片外部 | 收起详情。无操作时音乐卡约 12 秒、其他卡约 20 秒后收起 |

### 自动轮播

「自动轮播」默认关闭。从 1.7 升级会保留原开关与间隔。音乐需开启「音乐控制」，持续活动需开启「应用通知」和「持续活动」。这两类功能共用通知使用权。

- **关闭时**，默认固定正在播放的音乐，其次是最新有效的持续活动，没有活动时恢复时钟。新消息仍会短暂展示。想沿用旧版时钟布局，可打开「固定时间和日期」。此时仍可下拉控制播放，已设定的标语和提醒继续生效。
- **开启时**，播放中的音乐优先，其次是最近开始的持续活动，再次是时钟。主画面停留时间可选 10 秒、1 分钟、5 分钟。到达间隔时，插播时钟或其他活动约 4 秒，再回主画面。多条次要内容依次穿插。新消息即时显示约 5 秒，收起或到期后返回主画面。正在阅读的卡片、倒计时到期和每日提醒仍受各自规则控制。
- 暂停、连接和缓冲中的播放器不会进入轮播。已展开的音乐卡仍可恢复播放。标准播放通知和名为 `PLAY_SERVICE_CHANNEL` 的通知频道均交给媒体会话处理，不重复显示。普通后台服务、空白通知和已完成的下载不再占用常驻页。浮岛依据系统提供的媒体状态、活动类别、计时、进度和操作按钮等信息判断。来源应用报告的状态不准确或缺少这些信息时，可能误判或漏掉活动。
- 只有一个可用页面时不启动页面轮播计时。开启轮播后，超长标语按所选间隔分页。固定活动时通过媒体回调更新状态，不启动轮播计时。开启「固定时间和日期」并离开播放器控制界面后，浮岛解除媒体会话监听。时钟、倒计时、通知到达和三合一状态仍会按需更新。

### 通知自动下拉

在「灵动岛 → 音乐与通知」开启「应用通知」后，可开启「通知自动下拉」。默认关闭，沿用胶囊内的紧凑提示。开启后，新消息从胶囊下方展开，顶部仍能显示当前主画面，约 5 秒后自动收起。点按下方卡片看详情，横滑可收起该提示，不会取消系统原通知。若已经展开卡片，消息会先在上沿提示，避免打断操作。

- 关闭「显示通知详情」时只显示来源和新消息提示。若只开「仅展开时显示详情」，需手动点开才显示正文。系统或来源应用隐藏的内容无法还原。
- 打开「内容与位置 → 消息」可预览。预览使用示例文本，不会发布系统通知。
- 浮岛依靠 [Android 通知监听服务](https://developer.android.com/reference/android/service/notification/NotificationListenerService) 接收已发布的消息。关闭来源应用的「允许通知」通常会让普通消息无法到达浮岛。若只想隐藏状态栏小图标，可保留「允许通知」，将三星「设置 → 通知 → 状态栏」里的通知风格调为「无」。音乐和投屏指示另见下文。

### 通知来源与状态更新

1. 在「灵动岛」开启「应用通知」并授予通知使用权。进入「通知来源」可搜索应用、按包名排除系统组件，或恢复全部。默认接收当前用户下所有允许浮岛读取的应用。排除只影响浮岛中的通知，不会关闭原应用通知或单独的媒体控制。
2. 短消息立即显示，同组消息优先显示各条内容。若只有摘要，则保留摘要。Android 11 起可读取系统提供的聊天样式消息。开启持续活动且未固定时钟时，无音乐播放时新活动优先展示，同一活动的进度更新不会重启轮播。通知撤回后会退出，解锁或监听重连时只恢复当前持续活动。
3. 在「显示通知详情」开启时，可在胶囊里看到可用的正文和进度。也可选择「仅展开时显示详情」。支持系统进度字段，另可从带下载或上传等明确语境的百分比中识别进度。纯文字识别有误判和漏判的可能。关闭这两种详情设置时，只显示来源和状态。
4. 自动整理的范围受系统实际提供的通知、静默和持续活动开关、勿扰模式及隐私设置限制。完全关闭来源通知、来源只绘制自定义界面或系统未提供正文时，浮岛无法还原消息。不会取消原通知，不会额外发布一条系统实时通知。

### 分场景显示

从任一标签页进入「分场景显示」。首页的总开关决定可用模块，场景开关决定该场景是否显示。两个模块同时启用时，布局可选「跟随首页」「合并」「分开」。如果只显示圆环，将使用「三合一 → 位置、大小与颜色」里的独立位置与颜色。

| 场景 | 默认显示 | 可选配置示例 |
| --- | --- | --- |
| 亮屏锁屏 | 隐藏 | 只开三合一 |
| 桌面 | 沿用首页 | 两项都开，选择合并 |
| 应用内 | 沿用首页 | 只开灵动岛 |

锁屏时，灵动岛只能显示时间、日期、星期等基础信息，圆环可独立显示。时间、日期、星期都关闭时锁屏胶囊仍显示时间。此时不接收触摸，不显示消息、音乐、标语、倒计时或提醒。息屏时全部隐藏。部分系统会限制锁屏悬浮窗，无法保证在所有 One UI 页面显示。

桌面与应用的实际规则不同时，需连接「浮岛 · 顶层显示」。此时通过 [窗口状态变化事件](https://developer.android.com/reference/android/view/accessibility/AccessibilityEvent#TYPE_WINDOW_STATE_CHANGED) 的包名和类名识别默认桌面、排除键盘和系统窗口，不读取窗口文字或节点，不保存应用历史。不需要使用情况访问权。未连接、没有可识别的桌面或尚未收到首次有效切换事件时，按应用内规则显示。桌面抽屉、最近任务、多窗口和更换启动器时可能误判。关闭某个场景的灵动岛后，该场景暂停通知和媒体处理。恢复显示时只恢复当前有效活动，不补发旧消息。

### 合并显示

1. 开启「灵动岛」和「三合一图标」。两项都开启时默认合并，左边显示时间，中间显示圆环，右边显示日期。旧版显式设置优先。若要恢复这个布局，请在任意标签页开启「合并显示」，选择「居中」，并在灵动岛页开启时间和日期。未自定义时默认不带秒数和星期。
2. 「灵动岛 → 内容与位置」控制黑框尺寸和位置。水平偏移为 0 时，黑框相对屏幕居中。左右文字、通知图标、曲名和控制图案会给圆环留出空间。圆环换边、居中和水平微调都不会触发下移，前摄可能挡住圆环。若之前手动开启过「移到状态栏下方」，请关闭这个开关以恢复保存的顶距。
3. 「三合一 → 位置、大小与颜色」调圆环大小。合并时用浅色在黑底上绘制，Pixel Shifting 仅移动圆环。独立显示的颜色、边距、靠边方向和顶距会保留。展开详情时圆环仍在卡片顶部。
4. 选择「跟随首页」的场景可通过关闭「合并显示」恢复两个独立悬浮窗。只关闭一个主开关时，另一个模块独立运行。两者再次开启后沿用合并设置。

### 动态宽度

- 在「灵动岛 → 内容与位置」点选「时钟」「音乐」「消息」「进度」，查看同一套绘制和伸缩逻辑。示例不会发送通知或改变实际音乐播放。
- 「基础宽度」控制日常时钟的宽度，默认 158 dp。收到消息或切换至音乐、提醒、导航及下载等内容时，胶囊根据两侧文字、图标和控件的实际尺寸平滑展开。回到时钟时收窄。展开约 270 毫秒，收窄约 330 毫秒，跟随系统动画设置。
- 「最大宽度」默认 300 dp。基础宽度、圆环及文字的最小间距优先。到达屏幕边缘或遇到独立图标时会限制扩张。居中布局按偶数像素改变宽度，保持圆环中心稳定。单独开启左侧避让时仅向右延伸。关闭动态宽度可恢复固定宽度。
- 「最大宽度」控制收起时的胶囊。点开详情卡会单独留出阅读和操作空间。若希望状态栏两边保留更多空间，可调小最大宽度。

### 校准三合一图标

- 默认关闭 Pixel Shifting。进入「位置、大小与颜色」，选择靠左或靠右，通过滑块粗调，再用加减键按 1 个物理像素微调。点数值可以直接输入。预览区展示外观，位置以屏幕顶部的实际悬浮窗为准。
- 固定时不启动位移计时器，也不因勿扰模式调整坐标。打开 Pixel Shifting 后，每 60 秒沿 9 个位置移动一次，每个轴最多偏离 1 个物理像素。关闭会立即恢复基准位置。长时间固定高亮图标会减少像素轮换。
- 在相同分辨率和方向下，对比开启后和数分钟后的截图时，请以屏幕边缘为基准。旋转屏幕、调整分辨率或系统对悬浮窗的限制仍可能影响绝对位置。
- 电量从左下方约 8 点钟方向顺时针延伸，半电到顶部，满电到右下方。充电时绿色，低电量时红色。中央是 Wi-Fi 和可选百分比，底部沿圆周的五点表示手机默认数据卡的信号等级。系统未提供读数时可能灰显。颜色可以跟随系统深浅主题，也可固定黑色或白色。
- 若三星自带状态图标重叠，可用 Good Lock 的 QuickStar 调整系统图标可见性，或增大侧边距。浮岛不会替你修改系统图标或手机设置。

### 时钟、提醒和触摸区域

- [Android 普通悬浮窗](https://developer.android.com/reference/android/view/WindowManager.LayoutParams#TYPE_APPLICATION_OVERLAY)在系统状态栏下层。贴顶显示且没有使用顶层窗口时，可点手柄短线。关闭手柄后保留顶边坐标，黑框必要时向下加高，使下沿露出约 12 dp 供点按。独立贴顶显示时支持「避让左侧胶囊」。
- 右上角「权限」可核对辅助功能是否连接、顶层窗口是否启用。开启「移到状态栏下方」后可以点按整个胶囊。若想在状态栏内点按，需确认正在使用顶层并关闭手动下移。实际点按行为由系统决定。
- Android 11 起，灵动岛与独立圆环的全屏隐藏设置分开。升级后灵动岛默认不自动隐藏，独立三合一沿用原设置，合并时跟随灵动岛。部分[系统页面可以限制悬浮显示](https://developer.android.com/reference/android/view/Window#setHideOverlayWindows(boolean))，这些页面内仍有可能看不到浮岛。
- 时间、秒、日期和星期分别开关。关闭时间时秒数隐藏，日期和星期可分列两侧。全部关闭且没有其他内容时不画空白胶囊。标语代替日历，每日提醒在对应分钟进入时钟页，倒计时到期提示 10 秒。均不响铃或唤醒设备。

### 偶发消失的排查

1. 在「权限 → 运行方式」确认「全屏时隐藏灵动岛」的选择。锁屏时默认隐藏，可在「分场景显示」里开启，部分受保护的系统页面也可能限制悬浮窗。启用通知详情后，投屏端可能隐藏含隐私信息的悬浮窗，建议同时看手机本机屏幕。
2. 浮岛会在解锁、窗口意外脱离和挂载失败时进行有限次数的延迟重试。顶层暂时不可用时先尝试普通悬浮窗，正常显示时没有定时检查窗口的任务。
3. 查看「重新显示浮岛」下方的最近一次中断。只在本机记录能检测到的时间和原因，不记录前台应用、通知内容或轨迹。点按这一项可按已保存设置重建悬浮窗。
4. Android 11 及以上可点「浮岛上次退出」，按需查看[系统记录的进程退出原因](https://developer.android.com/reference/android/app/ActivityManager#getHistoricalProcessExitReasons(java.lang.String,int,int))。时间与消失时间相符时才有参考意义。升级本身也可能造成退出。系统隐藏窗口而进程未退出时，可能没有对应记录。

### 三星 One UI 8.5 的重复提示

普通通知可从浮岛「权限 → 普通通知横幅」选择应用。保留应用和类别的「允许通知」，进入具体类别，只关闭「显示为弹出窗口」。如果没有类别列表，先在系统「设置 → 通知 → 高级设置」中打开按应用管理通知类别。详见[三星通知类别说明](https://www.samsung.com.cn/support/mobile-devices/what-to-do-if-notifications-are-not-showing-or-there-is-no-sound-on-your-samsung-galaxy-device/)。完全关闭来源通知后，浮岛无法恢复系统未提供的消息。

汽水音乐的 PLAY_SERVICE_CHANNEL 关闭后，切歌时左侧音乐胶囊仍可能重现。Android 13 起[系统音乐控件从媒体会话读取信息](https://developer.android.com/media/media3/session/background-playback#notification_customization)。进入「灵动岛 → 播放器通知类别」，在本页点「下一首」，对比当前与首次检测的频道。这里只显示与当前应用的播放会话匹配，或由该应用标记为媒体播放的频道。未找到匹配的通知时，媒体会话仍可能工作。只有系统通知设置页能确认某个开关的实际状态。比较结果只保留在当前页面内。

左上角正在播放或录音的胶囊可能是三星「实时通知」。在支持的系统上，可到「设置 → 锁定屏幕和息屏提醒 → 实时窗 → 实时通知 → 查看全部」单独调整对应应用。这可能同时影响锁屏实时窗。菜单因 One UI 版本而异，见[三星说明](https://www.samsung.com.cn/support/mobile-devices/how-to-use-the-now-bar-on-the-lock-screen-of-your-samsung-galaxy-device/)。浮岛不修改这些系统设置，也不拦截系统投屏和隐私指示。

三星说明[状态栏实时通知、通知面板和锁屏显示存在关联](https://www.samsung.com/us/support/troubleshoot/TSG10005233/)。Android 16 及以上可从「权限 → 按应用调整实时通知」尝试进入[标准实时通知设置](https://developer.android.com/reference/android/provider/Settings#ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)。系统未提供对应页面时会打开应用通知设置。此入口不保证适用于三星特有的媒体控件。

[投屏指示器](https://developer.android.com/media/grow/media-projection#status-bar-chip-auto-stop)由系统控制。可在「权限 → 调整左侧留白」增加预留像素，限制收起状态下的胶囊宽度，0 表示关闭。原有水平偏移和顶距不变。屏幕空间不足时优先保留圆环和文字的最小宽度。留白不影响展开卡片、单侧布局或移到状态栏下方的胶囊。

### 从源码构建

使用 Windows、PowerShell 7、JDK 17、Android SDK Platform 35 和 Build Tools 35.0.0。设置 `JAVA_HOME` 和 `ANDROID_HOME`（也支持 `ANDROID_SDK_ROOT`），在仓库根目录运行以下命令。测试只需 JDK 和 PowerShell。

```powershell
pwsh -File .\test.ps1
pwsh -File .\build.ps1
```

也可以通过 `-Jdk` 指定 JDK 根目录，构建时另可传入 `-Sdk` 和 `-BuildToolsVersion`。脚本直接调用 Android 工具链，不需要 Gradle。中间文件写入 `out/`，生成的 `IslandHub-1.8.apk` 位于仓库根目录。构建脚本校验签名、ZIP 对齐、包名和启动入口。

**签名和更新**　首次构建会生成 `private/islandhub.p12` 和 `private/islandhub.pass`。请在本机之外安全备份，切勿提交到 GitHub。仓库不含原始签名。新生成密钥签署的 APK 无法直接覆盖另一密钥签署的版本，卸载会清除应用数据。

[客户端代码](app/src/main/java/dev/ben/island/)涵盖窗口、通知、媒体会话与绘制逻辑。[资源](app/src/main/res/)和 [11 组 JVM 测试](tests/)随源码提供。测试覆盖布局、场景切换、轮播、通知预览与窗口恢复等逻辑。锁屏、系统触摸拦截和 One UI 实时通知仍需在目标手机上验证。

### 参考项目与许可说明

通知处理参考了 [LiveBridge](https://github.com/appsfolder/livebridge) 的[通知监听与生命周期](https://github.com/appsfolder/livebridge/blob/33c6d6d05e97a0ceb653bc5a14addeaa1aed05a5/android/app/src/main/kotlin/com/appsfolder/livebridge/liveupdate/LiveUpdateNotificationListenerService.kt)和[过滤与进度识别](https://github.com/appsfolder/livebridge/blob/33c6d6d05e97a0ceb653bc5a14addeaa1aed05a5/android/app/src/main/kotlin/com/appsfolder/livebridge/liveupdate/LiveUpdateNotifier.kt)思路。浮岛独立用 Java 实现，直接交给本地悬浮窗显示。未打包 LiveBridge 的代码、资源或词典，未引入在线更新、验证码提取或自动移除通知等功能。

本项目以原生 Java 实现，参考了 [DynamicSpot](https://github.com/Hatsushigure/DynamicSpot) 的时钟、标语、时间表和倒计时功能。原项目的 [Qt 桌面构建配置](https://github.com/Hatsushigure/DynamicSpot/blob/main/CMakeLists.txt) 及 [MIT 许可](https://github.com/Hatsushigure/DynamicSpot/blob/main/LICENCE) 可在线查阅，[许可文本](app/src/main/assets/DynamicSpot-LICENCE.txt)随包附带。没有移植桌面命令执行功能。三合一图标独立设计，没有打包 [O.status 的受限源码或资源](https://github.com/CATCHINGL/O.status/blob/main/LICENSE)。不含原应用的 Shizuku 取色、网络详情页或所有附加功能。 上游项目的许可仅说明其各自的授权范围。

## English

[Quick start](#quick-start) · [Permissions](#permissions-and-privacy) · [Gestures](#gestures) · [Rotation](#what-stays-on-screen) · [Notifications](#notifications-and-ongoing-activities) · [Scenes](#lock-screen-home-screen-and-apps) · [Ring](#position-and-calibrate-the-ring) · [One UI](#samsung-one-ui-and-troubleshooting) · [Build](#build-from-source)

### Quick start

1. Install a trusted APK or [build one from source](#build-from-source) and open `IslandHub-1.8.apk` on the phone. An in-place update requires the same signing key. If another overlay such as O.status is running, turn off any duplicate indicators. Settings from other apps are not imported.
2. Launch **浮岛**. Allow **Display over other apps** (在其他应用上层显示). If Android shows an app list, select 浮岛. Tap the tabs or swipe between **Island** (灵动岛) and **Three-in-one** (三合一). Each has its own master switch.
3. For playback, go to **灵动岛 → 音乐与通知 → 音乐控制** and grant notification access. Start a song, then swipe down on the capsule to open the player. The clock and status ring work without notification access.
4. For incoming messages, turn on **应用通知**. Try the **内容与位置 → 消息** preview, then send a real test message from another device to check access and filters. Previews use sample data and leave system notifications and playback untouched.
5. Open **Permissions** (权限) in the top right for startup and full-screen options. Turn off both master switches or tap **全部关闭** in the running service notification to stop both overlays. **开机恢复** asks Android to restore previously enabled modules after reboot and unlock.

**Suggested setup for music** — Enable both modules, choose **合并显示 → 居中** and show the time and date. Enable **音乐控制**, **应用通知**, **持续活动** and **通知自动下拉**. Leave **自动轮播** and **固定时间和日期** off. The clock appears when idle, the track stays visible during playback and incoming messages briefly open below it.

### Permissions and privacy

| Setting | What it enables | When to use it |
| --- | --- | --- |
| Display over other apps (在其他应用上层显示) | The standard overlay window | Basic capsule or standalone ring |
| Allow notifications for 浮岛 | The service status notification and stop action | To manage the service from the notification shade |
| Notification access (通知使用权) | Android notifications and active media sessions | Music, messages and ongoing activities. Android grants broader access than playback control alone requires |
| Accessibility (辅助功能 · 顶层显示) | An optional higher overlay layer and launcher detection | To improve status bar interaction or distinguish Home from other apps |

To use the optional layer, read **权限 → 辅助功能 · 顶层显示** and select **浮岛 · 顶层显示** under the system's installed accessibility services. The service does not inspect the view hierarchy, capture the screen or inject gestures. No screen recording session is required. If Android blocks access, read [Android's restricted settings guidance](https://support.google.com/android/answer/12623953?hl=en) before deciding whether to trust the build. Access can be revoked in system settings.

The [manifest](app/src/main/AndroidManifest.xml) requests no Internet, location or phone-state permission. Preferences, excluded package names and the time and reason for the last detected interruption remain on the device. Notification content is held temporarily in memory. The app keeps no notification history. Only the source is shown by default.

### Gestures

| Action | Result |
| --- | --- |
| Tap the compact capsule | Open details for the current clock, player, notification or activity |
| Swipe down from any compact page | Open active playback first, then an available ongoing activity, otherwise the current page |
| Swipe horizontally on the compact music page | Skip tracks. Drag the expanded progress bar to seek if the player supports it |
| Tap a drop-down or swipe the alert sideways | Open details or dismiss the IslandHub preview. The original system notification remains |
| Tap 打开 or 类别 when available | Open the source app or its notification category settings |
| Tap the up arrow, capsule or outside the card | Collapse the card. Idle cards close after about 12 seconds for music and 20 seconds for other content |

The player can show artwork, track, artist, progress and transport buttons. Available controls depend on the media session. Expanded messages support scrolling and can show a progress bar. A new alert can appear along the top edge while the player stays open.

### What stays on screen

| Mode | Main page | Temporary changes |
| --- | --- | --- |
| Rotation off (自动轮播, default) | Playing media, then the latest eligible ongoing activity, then the clock | New messages appear for about five seconds |
| Rotation off + 固定时间和日期 | Keep the clock layout | Alerts can still appear. Swipe down for the player |
| Rotation on | Same playback and activity priority | After 10 seconds, 1 minute or 5 minutes, show one secondary page for about four seconds, then return |

Only eligible pages rotate. Paused, connecting and buffering sessions, completed downloads and empty background services do not take up a slot. An open player can still resume playback. With a single page there is no rotation timer. Activity progress updates do not restart the cycle.

Time, seconds, date and weekday have separate switches under **内容与位置**. Seconds require time. A slogan can replace the calendar. Daily reminders appear during their scheduled minute and a finished countdown appears for ten seconds. These are visual cues and do not ring or wake the phone.

### Notifications and ongoing activities

- Turn on **应用通知** under **灵动岛 → 音乐与通知**. The default compact alert stays inside the capsule. Enable **通知自动下拉** for a larger preview underneath it for about five seconds. Tap for details or swipe to hide the preview. An open card stays available while new messages arrive.
- Leave **显示通知详情** off for source-only alerts. For text only after a manual tap, leave it off and enable **仅展开时显示详情**. Enable **显示通知详情** for inline text and progress. Android or the sender may redact content. A protected overlay can appear black in screenshots or screen sharing, including the embedded ring.
- Use **通知来源** to search for and exclude apps or package names. **包含静默通知** controls silent notifications. These filters affect IslandHub alerts. They leave the source app's settings and separate music controls intact.
- Enable **持续活动** with app notifications for navigation, recording, timers and transfers. Detection uses available categories, timers, progress and actions. Percentage text can be ambiguous. Ordinary playback notifications are handled through media sessions to reduce duplicates. When a notification is removed, the matching activity leaves the island.
- IslandHub relies on [Android's notification listener](https://developer.android.com/reference/android/service/notification/NotificationListenerService). Keep notifications enabled in each source app. If the app never posts a message, the listener cannot retrieve it independently. Android privacy rules, Do Not Disturb and work profiles can also limit what arrives. The overlay never cancels the source notification.

### Lock screen, Home screen and apps

Open **分场景显示** from either tab. The master switches determine which modules are available. Each scene can hide one or both. With both visible, select **跟随首页** (follow global layout), **合并** (merge) or **分开** (separate).

| Scene | Default | Example configuration |
| --- | --- | --- |
| Screen on, locked | Hidden | Standalone ring only |
| Home screen | Follow global settings | Clock and ring merged |
| Inside apps | Follow global settings | Island only |

The lock screen only allows a passive clock, date, weekday and ring. If all clock fields are disabled, a visible lock-screen capsule falls back to the time. Messages, media, slogans, countdowns and reminders stay hidden. Touch is disabled. Everything disappears when the screen turns off.

When Home and app rules differ, **浮岛 · 顶层显示** uses the package and class names of [window state events](https://developer.android.com/reference/android/view/accessibility/AccessibilityEvent#TYPE_WINDOW_STATE_CHANGED) to identify the launcher. No usage access or app history is needed. Without a connection, a recognized launcher or the first usable event, the app rule applies. Recents, app drawers and split screen may be misclassified. Hiding the island in a scene suspends message and media processing. Returning restores current activities without replaying old messages.

### Position and calibrate the ring

1. Enable both modules and select **合并显示**. Choose left, center or right for the ring. A horizontal offset of zero centers the capsule. The other content makes room for the ring. Centering leaves the saved top position unchanged, so a camera cutout may cover the ring.
2. In **灵动岛 → 内容与位置**, preview clock, music, message or progress states. Dynamic width starts at 158 dp for the clock and expands toward a default maximum of 300 dp as content changes. Screen edges, minimum spacing and a separate ring constrain the width. Disable dynamic width for a fixed capsule. Expanded cards have their own width.
3. In **三合一 → 位置、大小与颜色**, choose the standalone side, size, margin, top offset and color. Use the slider, tap a value to type it or use the plus and minus buttons for one physical pixel at a time. The embedded ring uses a light color on black. Standalone settings are retained.
4. The battery arc runs clockwise from the lower left through the top to the lower right. Green indicates charging and red indicates low battery. Wi-Fi and an optional percentage sit inside. Five dots along the bottom represent cellular signal for the default data SIM. Unavailable readings may be dimmed.
5. **Pixel Shifting** is off by default. When enabled, the ring moves through nine positions at 60-second intervals, at most one physical pixel per axis from the saved position. Turning it off restores that position immediately. Compare screenshots at the same resolution and orientation.

### Samsung One UI and troubleshooting

| Symptom | What to check |
| --- | --- |
| Both the system and IslandHub show ordinary messages | Keep the source app and channel enabled. In its notification category, turn off **Show as pop-up** only. If categories are missing, enable per-app category management under Advanced settings. For small icons, try **Settings → Notifications → Status bar → None** if available |
| A music or recording chip returns after a track change | Check **灵动岛 → 播放器通知类别** before and after skipping. A media session can survive a channel change. On supported devices, check **Lock screen and AOD → Now bar → Live notifications → See all**. This can also affect the lock screen. [Samsung's display guidance](https://www.samsung.com/us/support/troubleshoot/TSG10005233/) |
| Casting or privacy indicators overlap | System indicators remain under Android's control. Use **权限 → 调整左侧留白** to reserve space for the compact capsule, or move it below the status bar. Set the reserve to zero to disable it |
| Taps reach the system status bar | Try the exposed lower edge or **点按手柄**. Check the optional top layer connection, or enable **移到状态栏下方** for easier access |
| The overlay disappears | Check scene rules and full-screen hiding. From Android 11, separate modules have individual full-screen options. A merged ring follows the island. Some [protected system windows](https://developer.android.com/reference/android/view/Window#setHideOverlayWindows(boolean)) can hide overlays. Compare the phone screen with the mirrored view |
| It fails to return | Open **权限 → 运行方式 → 重新显示浮岛** to rebuild the overlays. Check the last interruption and, on Android 11+, **浮岛上次退出** for system process-exit records. A hidden window may leave no exit event |

### Build from source

Use Windows, PowerShell 7, JDK 17, Android SDK Platform 35 and Build Tools 35.0.0. Set `JAVA_HOME` and `ANDROID_HOME` or `ANDROID_SDK_ROOT`. From the repository root, run the following commands. The first requires only PowerShell and the JDK.

```powershell
pwsh -File .\test.ps1
pwsh -File .\build.ps1
```

Both scripts accept `-Jdk`. The build also accepts `-Sdk` and `-BuildToolsVersion`. The scripts invoke Android tools directly without Gradle. Intermediate files go into `out/`. The build checks the signature, ZIP alignment, package and launcher, then writes `IslandHub-1.8.apk` to the repository root.

**Signing and updates** — The first build generates `private/islandhub.p12` and `private/islandhub.pass`. Back up both securely and keep them out of version control. The original signing key is excluded. A locally generated key cannot update a differently signed installation in place. Uninstalling clears app data.

Browse the [Java implementation](app/src/main/java/dev/ben/island/), [Android resources](app/src/main/res/) and [11 JVM test suites](tests/). They cover layout, ring geometry, scenes, rotation, preview privacy and recovery. Lock-screen visibility, status bar touch handling and One UI live notifications still need testing on the target phone.

### Credits and notices

- [DynamicSpot](https://github.com/Hatsushigure/DynamicSpot) inspired the clock, slogan, scheduling and countdown features. Its [MIT notice](app/src/main/assets/DynamicSpot-LICENCE.txt) is bundled with the app. The desktop command runner is omitted.
- [O.status](https://github.com/CATCHINGL/O.status) inspired the three-in-one indicator. The ring is independently drawn in Java. No O.status code or resources are bundled. See its [upstream terms](https://github.com/CATCHINGL/O.status/blob/main/LICENSE).
- [LiveBridge](https://github.com/appsfolder/livebridge) inspired notification lifecycle, filtering and progress detection. IslandHub implements these locally in Java without bundling LiveBridge code, assets or dictionaries.

Upstream notices apply to their respective projects. No repository-wide license is specified for IslandHub.

[返回顶部 · Back to top](#浮岛--islandhub)
