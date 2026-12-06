# MockLocation

Android 上手动指定 GPS 坐标的调试工具。地图上点一个点，或者在摇杆/路线上跑起来，让系统把这份坐标当成你的当前位置分发出去。

只用于调试和测试。

> **探索性项目，不承诺维护。** 代码完成后即归档，issue 与 PR 可能长期不回。

---

## 原理

Android 从 4.3（API 18）起允许普通应用注册一个 **test location provider** —— 前提是被用户选为「模拟位置信息应用」。注册之后，你往这个 provider 里 `setTestProviderLocation()` 什么坐标，系统就把它当成真实定位喂给其他应用，不需要 root，也不需要 Xposed。

这个 App 就是那个 provider 的控制面板。它做的事只有三件：

1. `LocationManager.addTestProvider()` 注册 GPS / NETWORK 两个 provider（API 31+ 再试一次 FUSED），并 `setTestProviderEnabled()`
2. 前台服务里按固定间隔 `setTestProviderLocation()` 推送当前坐标
3. 停止时 `removeTestProvider()` 撤掉注册

权限 `ACCESS_MOCK_LOCATION` 是 `signature|development` 级别，写在 manifest 里没有任何作用。真正生效的是 AppOps 里的 `OP_MOCK_LOCATION`，由开发者选项控制 —— 见下面的「前提条件」。应用启动时也会用 `AppOpsManager` 自检一次授权状态。

## 功能

| | |
|---|---|
| **地图选点** | osmdroid 原生 MapView，点哪走哪；中心图钉即目标点 |
| **摇杆** | 按住方向持续位移，松开停止，速度可调 |
| **路线模拟** | 一串坐标点按速度插值前进，同时算方位角 |
| **收藏点** | 常用位置存下来，一键切换 |
| **底图切换** | 高德（GCJ-02）/ OSM（WGS-84）/ 无底图 |

坐标处理是这里最容易出错的地方：**内部一律用 WGS-84，只有在地图上显示时才和 GCJ-02 互换**。高德瓦片是火星坐标，直接拿 WGS-84 去请求会偏移几百米。`GeoConvert` 里用迭代法做反向纠偏，往返误差小于 1 cm，有单测覆盖。

## 前提条件

必须先打开开发者选项，并且把本应用指定为模拟位置应用：

```
设置 → 开发者选项 → 选择模拟位置信息应用 → MockLocation
```

或者用 adb：

```sh
adb shell appops set io.github.ygpatch.mocklocation android:mock_location allow
```

没做这一步，点「开始模拟」会失败 —— 异常被捕获后提示「未获得模拟位置授权」，不会闪退。

## 构建

需要 JDK 17。Android Studio 自带的 JBR 就够了：

```sh
cd MockLocation
JAVA_HOME="/path/to/android-studio/jbr" ./gradlew assembleDebug
```

Windows 下：

```powershell
$env:JAVA_HOME = "D:\Android Studio\jbr"
.\gradlew.bat assembleDebug
```

产物在 `app/build/outputs/apk/debug/app-debug.apk`。

跑单测（坐标纠偏与路线插值）：

```sh
./gradlew testDebugUnitTest
```

## 技术栈

- Kotlin，Compose + Material3，单 Activity，状态集中在 `MockState` 这个 object 单例里
- `minSdk 26` / `targetSdk 37`
- 地图用 [osmdroid](https://github.com/osmdroid/osmdroid) 原生 View 包在 `AndroidView` 里，避开 Google Maps 的 API key

```
app/src/main/java/io/github/ygpatch/mocklocation/
├── mock/        MockEngine（注册 provider）、MockLocationService（推送循环）、RouteMath（插值/方位角）
├── map/         OsmMapView（地图封装）、TileSources（高德瓦片）、GeoConvert（坐标系纠偏）
├── ui/          MainScreen、Joystick、各功能分区
├── data/        Prefs、FavoritesStore（SharedPreferences + org.json）
├── model/       MockState、Favorite、TileSource
└── util/        MockPermission（用 AppOps 自检模拟位置授权）
```

## 验证是否生效

启动模拟后，用 adb 看系统里是否真的挂上了 mock provider：

```sh
adb shell dumpsys location | grep -i mock
```

能看到带 `mock` 的 provider 条目，就说明注册成功。此时打开任意地图应用，当前位置应该停在你设的那个点上。

## 已知限制

说清楚省得踩坑：

- **只骗得过不检查 mock 标记的应用**。`Location.isMock()` / `isFromMockProvider()` 一查就露 —— 这两个标记由 system_server 在每次回调时自己置位，应用层没有任何 API 能覆盖；WiFi BSSID、基站、传感器交叉验证也都能识破。要靠这个过风控是不现实的。
- **国产 ROM 可能不认**。部分系统限制了第三方应用注册 test provider，入口也被藏起来，需要按机型实测。
- **FUSED provider 在带 GMS 的机器上大概率注册失败**。代码里已经降级处理：GPS / NETWORK 成功就继续跑。
- **Android 14+ 需要定位权限**：前台服务 `type=location` 必须持有 `ACCESS_FINE_LOCATION`。用户拒绝授权时通知起不来，应用会给出提示后自行停止，不会崩。但这一步绕不开 —— 想常驻就必须给权限。
- 服务用 `START_NOT_STICKY`，没有电池优化白名单的话息屏会被系统回收。

构建环境、坐标系、地图交互上实际踩过的坑，单独记在 [NOTES.md](NOTES.md)。如果打算改这个项目，建议先看那份。

## License

MIT，见 [LICENSE](LICENSE)。
