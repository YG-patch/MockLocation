# 踩坑记录

这个项目本身不大，值钱的是下面这些坑。都是实际撞出来的，不是查文档抄的。

---

## 一、构建环境是条锁链

AGP 9 内置了 Kotlin 编译器，不需要单独声明 `kotlin("android")` 插件版本 —— 但它内置的 KGP 版本（2.2.10）会直接决定 Compose 编译器插件版本，进而决定 Compose BOM 能用到哪个。

于是形成一条单向锁链：

```
AGP 9.x
  └─ 内置 KGP 2.2.10
       └─ Compose Compiler Plugin 2.2.10
            └─ Compose BOM 2025.09.00
                 └─ activity-compose 1.10.1 / lifecycle 2.9.1 / core-ktx 1.17.0
```

**其中任何一个单独升级，都会在编译期炸**（Compose 编译器版本与运行时版本不匹配时，报的是 `Compose Compiler requires Kotlin version X`，看着像 Kotlin 版本问题，实际要往回退一整层）。

结论：升级要整条一起动，不要零敲碎打。

### Gradle 发行版

`gradlew` 下载发行版时在本机遇到过证书验证失败。绕法是预先手工放置发行版到：

```
~/.gradle/wrapper/dists/gradle-9.8.0-bin/<hash>/
```

这个目录别删，删了就得重新面对证书问题。

---

## 二、模拟定位的权限模型和文档写的不一样

`ACCESS_MOCK_LOCATION` 的 protectionLevel 是 `signature|development`。写在 manifest 里**完全无效**，因为 App 拿不到 signature 签名、`development` 位也不是给自己声明的。

真正生效的是 AppOps 里的 `OP_MOCK_LOCATION`：

```sh
adb shell appops set <package> android:mock_location allow
```

或者开发者选项里手选「模拟位置信息应用」。没做这一步，`addTestProvider()` 直接抛 `SecurityException`。

### 关键认知：mock 标记抹不掉

调用 `addTestProvider()` 之后，**system_server 侧会把该 provider 标记为 mock**（`mIsMockProvider = true`）。这个标记由系统写入，应用层没有任何 API 能改。

所以：

- 删掉自己代码里的 `setMock(true)` **不会**消除标记 —— 系统注入时自己会置位
- `Location.isMock()` / `isFromMockProvider()` 一定返回 true
- 想让第三方应用看不出来，只能在 system_server 或目标进程内 hook（LSPosed 那套），不是应用层能解决的

写这个 App 时不必在这上面浪费时间，它是路线的物理上限。

### FUSED provider 在 GMS 机器上注册不上

`LocationManager.FUSED_PROVIDER` 注册成功率取决于设备。带 Google Play 服务的机器上大概率失败（GMS 自己占着这个 provider）。

处理方式是降级：GPS / NETWORK 注册成功就继续跑，FUSED 失败只记一条日志。别让它阻断启动。

### Android 14+：前台服务 type=location 需要定位权限

`startForeground()` 带 `FOREGROUND_SERVICE_TYPE_LOCATION` 时，如果用户拒绝了 `ACCESS_FINE_LOCATION`，会抛 `SecurityException`。

`startForegroundService()` 启动的服务若 5 秒内没走到 `startForeground()`，系统会直接 ANR 掉进程。两条叠一起，就是「点开始就闪退」。

正确顺序：**先 `startForeground()`，再判断是否已在运行**。反过来的话，二次启动会跳过 `startForeground`，直接踩 5 秒规则。

---

## 三、坐标系：只在一个地方转换

高德瓦片是 GCJ-02（火星坐标），设备 GPS 输出是 WGS-84。直接拿 WGS-84 去请求高德瓦片，位置会偏移几百米。

设计原则：**内部状态一律 WGS-84，只在「喂给地图」和「从地图取」两个边界上转换**。这样业务代码永远不用想坐标系的事。

正算（WGS → GCJ）是确定的解析式。反算（GCJ → WGS）没有解析解，只能迭代：

```
wgs = gcj
重复 8 次：wgs = gcj - (wgsToGcj(wgs) - gcj)
```

8 次迭代后往返误差小于 1 cm，够用。迭代次数少了会有几米残差，在 18 级缩放下肉眼可见。

单测里固定了「往返误差 < 1cm」「境外坐标不偏移」两条断言，改算法时能立刻发现退化。

---

## 四、osmdroid 的程序化移动会和用户操作打架

用代码 `controller.setCenter()` 移动镜头，osmdroid 会触发 `onScroll` 回调 —— 和用户手指拖动走的是同一条路径。如果 `onScroll` 里回写坐标到状态，就会形成循环：程序移镜头 → onScroll → 改坐标 → 再移镜头。

处理方式两层：

1. **抑制窗口**：程序移动镜头前置一个 1200ms 的时间窗，窗口内的 `onScroll` 直接忽略
2. **差值阈值**：外部坐标同步时，位移小于 `5e-6` 度（约 0.5m）不触发移动，避免浮点抖动引发微循环

只做其中一个都不够：只做窗口，快速连续操作会漏；只做阈值，大跨度移动还是会震。

还有一点：`onScroll` 本身要节流（120ms），否则拖动时每秒几十次回调，Compose 重组会把主线程拖死。

---

## 五、别把高频状态写进 SharedPreferences

路线模拟时每个 tick 都在改当前坐标。如果状态变化直接触发落盘，30 分钟能攒出四五千次 `SharedPreferences` 提交 —— 每次都是同步 IO + 全量序列化。

两个修法：

1. **debounce**：状态变化延迟 400ms 再写，连续变化只落最后一版
2. **运行期不落盘**：只在停止时写一次最终位置

第二个更重要。模拟运行中的中间坐标没有保存价值，用户要的是「上次停在哪」。

同理，摇杆位移过程中也不该落盘。

---

## 六、几个 Compose / Kotlin 的小坑

**`remember(key)` 会吃掉用户输入。** 用状态值当 key 做 `remember`，值一变就重建并覆盖输入框内容。用户正在手输坐标时，后台推一次定位就把输入框刷掉了。正确做法是用 `onFocusChanged` 判断焦点，失焦时才同步。

**时间戳当 ID 会撞。** `System.currentTimeMillis()` 在同一毫秒内两次调用返回相同值。收藏点用时间戳当主键，快速点两次收藏会造出两条同 ID 记录，删一条连带删掉另一条。修法是 `max(now, maxExistingId + 1)`。

**坐标别用 Float 存。** `Float` 只有 7 位有效数字，经纬度存进去能丢到米级精度。持久化用 `String`（或 `Double` 的位模式），别图省事。

---

## 七、这条路线的上限在哪

说清楚，省得后来者重复投入：

| 手段 | 能否绕过 |
|---|---|
| 直接读 `LocationManager` / `FusedLocationProvider` | ✅ 能骗过 |
| `Location.isMock()` / AppOps 反查 | ❌ 系统标记，应用层改不掉 |
| WiFi BSSID / 基站交叉验证 | ❌ 需要另外伪造，且指纹库在服务端 |
| 加速度计 / 陀螺仪交叉验证 | ❌ 静止的「定位」会露馅 |
| 国产 ROM 限制第三方 test provider | ⚠️ 机型相关，需逐台实测 |

所以这个 App 的定位是**调试工具**，不是位置伪装工具。要突破上表，得走 Xposed/LSPosed 进程内 hook 那一类方案，那是完全不同的技术栈。
