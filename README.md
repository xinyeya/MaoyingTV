# 云视听猫影 · 电视客户端

独立 Android TV 原生客户端，连接现有 MoonTV 服务。项目目录：`D:\xinye\AI\Docker\MaoyingTV`。

## 当前版本

- 0.1.8；提供正式 Release 包和测试包。独立包名 `com.xinye.maoying.tv`，支持电视和手机横屏触屏。
- 最低 Android 5.0 / API 21。海信型号和系统版本未知，实际兼容性待实机验证。
- Java 原生 Views + Media3 1.5.1，减少旧电视对新 UI 库的兼容要求。
- 支持登录、搜索、海报、来源选择、详情、选集、原生 HLS/MP4 播放、上一集/下一集、收藏与观看记录。
- 服务固定为 `http://tv.xinyehome.top`，用户只需登录。
- 点影片先进入详情页，线路后台自动测速，页面仅保留显示当前源的切换按钮；点击打开自定义弹框。测速失败不禁用手动选择。
- 播放页移除常驻底部按钮，标题随控制栏隐藏，视频占满播放器窗口；播完自动进入同源下一集。保留原生暂停、快进快退和可拖动进度条，遥控器确认键可呼出控制栏。返回详情可手动换源和选集，详情页返回原入口。
- 界面以 MoonTV **增强版电脑端**为依据，始终横屏：猫影 Logo、顶部横向分类导航、满宽内容区、居中“首页 / 历史 / 追更 / 收藏夹”胶囊、2:3 海报横排。保留浅色渐变与深色切换，遥控器焦点对应网页 hover 的放大与播放遮罩。
- 顶部电影、剧集、短剧、纪录片、动漫、综艺、榜单使用既有增强版推荐接口。动漫当前为番剧推荐，不含网页每日放送功能；分类暂只加载首批 25 条，没有完整筛选和翻页。
- 搜索使用 `/api/enhanced/search?stream=1` 的逐行 JSON，哪条源先到先显示；详情接入 `/api/enhanced/detail`，空详情保留搜索返回的有效集数和元数据。收藏/历史仍用共享账号接口。
- 首页接入热门电影、剧集、综艺和继续观看；推荐片点击后在详情页后台匹配同名同年份来源，不等待所有慢源，用户决定何时播放。
- 旧电视 HTTPS 使用系统证书库和附带的 Mozilla 公共根证书补充验证，仍校验证书链和域名。证书来源与哈希见 `docs/电视HTTPS兼容.md`。
- 扫码登录、语音搜索、弹幕、更新机制和网页解析线路未实现。
- 账号同步要求服务器使用 Redis 等账号存储模式；localstorage 单密码模式只支持登录/搜索/播放，暂不支持客户端本地收藏和历史。
- 正式 APK 使用长期发布签名；测试 APK 使用调试签名。首次切换签名需要卸载测试版。构建与备份说明见 [正式签名与打包](docs/正式签名与打包.md)。

## 构建

Android Studio 打开本目录。需要 Java、Android SDK 36；`local.properties` 设置 SDK 路径。

Windows PowerShell 运行：

```powershell
cd D:\xinye\AI\Docker\MaoyingTV
.\build-test.bat
```

输出：`release\云视听猫影-TV-v0.1.8-test.apk`，校验值见 `release\sha256.txt`。

## 测试

见 [电视测试说明.md](电视测试说明.md)。本机 Android TV AVD 名称为 `MaoyingTV_API28`。

后台网络测试已在模拟器通过，记录见 `test-evidence/transport-checks.txt`。生产影片播放、海信和手机实机仍需验收。

## 源码

- `MainActivity.java`：界面、遥控器、播放器与进度同步。
- `MoonApi.java`：MoonTV API 与服务器专属认证 Cookie。
- `AndroidManifest.xml`：电视启动入口、横屏、无触摸屏要求。

本仓库为独立 Android 客户端，不包含 MoonTV 服务器项目。

## 正式打包

运行 `build-release.bat`，使用本机 `signing` 文件夹内的长期签名。输出 `release\云视听猫影-TV-v0.1.8-release.apk` 和无后缀副本。签名文件及密码配置按项目所有者要求保存在私密仓库内；请继续单独备份整个 `signing` 文件夹，保持仓库私密。
