# HyperOS4 闹钟 Ext

包名 `io.github.clockext.hyperos4alarm`，versionCode 1 / versionName 1.0。

小米澎湃 OS（HyperOS 4）自带时钟 / 闹钟的「重复」页扩展，在官方「自定义」同一张卡片里新增三种周期规则：

- **自定义按月**：指定每月某一天（含 29 / 30 / 31 日的月末回退处理）
- **大小周制（本周休周日）**
- **大小周制（本周休周六、日）**

其余重复项（每天、工作日、每周、每月、每年等）保持原生行为不变。

## 支持的设备

| 项目 | 说明 |
| --- | --- |
| 系统 | 小米澎湃 OS（HyperOS）4，Android 14+ |
| 作用域 | `com.android.deskclock`（安装后自动勾选） |
| 框架 | LSPosed（Xposed API 93+） |
| 测试环境 | Xiaomi 15 / Android 17 / LSPosed 2.2.1 (7930) |

> 只声明了 `com.android.deskclock`。若你的机型时钟包名不同（例如部分版本是 `com.miui.clock`），需要自行在 `module/res/values/arrays.xml` 里改作用域后重新构建。

## 安装

1. 从 [Releases](https://github.com/w514422/hyperos4-clock-ext/releases) 下载最新 APK 安装。
2. 打开 LSPosed → 模块 → 启用「HyperOS4闹钟Ext」。
3. 作用域已预填 `com.android.deskclock`，确认勾选后强制停止时钟（或重启手机）。
4. 打开时钟 → 新建/编辑闹钟 → 点「重复」，即可看到新增的三个选项。

> 从旧包名 `io.github.w514422.hyperos4clockext` 升级：两者是不同的模块，安装新版后在 LSPosed 里停用并卸载旧版，避免同时 Hook 时钟。

## 功能说明

- 新增项与官方「自定义」渲染在同一张卡片里，标题区分明显，避免混淆。
- 大小周用 repeat 掩码的扩展位存储，并按周序号相位判断本周是大周还是小周。
- 同时重写了「下次响铃时间」与「重复描述」的取值逻辑，保证列表和通知里显示正确。
- 保存时会做回填校验，避免系统在保存时把扩展位抹掉。

## 已知限制

- 小米系统升级若调整 `AlarmRepeatAdapter` 等类结构，可能导致 Hook 失败，需要适配新版本。
- 未在全部 HyperOS 4 机型上验证，仅保证上述测试环境可用。
- 模块没有 UI，所有配置都在系统时钟内部完成。

## 构建

不用 Gradle / AGP，走 aapt2 → javac → d8 → zipalign/apksigner 的手动链，`build.sh` 一键重建：

```bash
JDK=/path/to/jdk17 \
BUILD_TOOLS=/path/to/build-tools/35.0.0 \
ANDROID_JAR=/path/to/platforms/android-35/android.jar \
KS=/path/to/keystore.jks KS_PASS=yourpass KS_ALIAS=mr \
./build.sh
```

- 需要 JDK 17、Android SDK build-tools、对应 platform 的 `android.jar`。
- 不传 `KS` 则只产出未签名 APK。
- 版本号从 `module/AndroidManifest.xml` 读取，产物为 `build/HyperOS4ClockExt-<versionName>.apk`。
- `stubs/` 是 Xposed API 的最小编译期桩，只参与编译，不进 dex。

## 目录结构

```
build.sh                    构建脚本
module/AndroidManifest.xml  模块声明（xposedmodule / xposedscope）
module/assets/xposed_init   入口类声明
module/res/values/          模块名称与作用域
module/src/...              Hook 与重复规则实现
stubs/                      编译期 Xposed API 桩
```

## 排障

打开 LSPosed → 日志，过滤 `MonthRepeat` 关键字，正常应能看到 `hooked` / `setData size` / `applied mask` 三类打点。若一条都没有，检查模块开关、作用域是否勾选、时钟是否被强制停止过。

## 更新日志

见 [CHANGELOG.md](CHANGELOG.md)。

## 许可

[MIT](LICENSE)