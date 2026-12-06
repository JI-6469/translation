# 词球 Android（WordBall Mobile）

把桌面版「词球」搬到手机上：一个可拖动的小球浮在任何 App 之上，把球放到英文单词上，**点一下球**，就弹出中文释义卡片并朗读。

> 手机没有鼠标，所以桌面版的「悬停查词」在手机上改成 **「摆好球 + 点一下」**。
> 原理和桌面版一致：球下面截一小块屏幕 → ML Kit OCR 认字 → 查有道词典 → 弹卡片。

## 现在的进度

- [x] 工程骨架（Gradle / Manifest / 权限 / 基础资源）
- [x] GitHub Actions 自动编译 APK
- [x] 悬浮球（拖动、点击、长按回设置）
- [x] 截屏取词（MediaProjection + ML Kit OCR）
- [x] 释义卡片（音标、词性、例句、收藏）
- [x] 发音（系统 TTS，美音）
- [x] 换图 / 暂停 / 生词本
- [ ] 真机联调（需要装到手机上跑一遍）

## 手机要求

- **Android 8.0 (API 26) 及以上**
- iPhone 用不了：iOS 不允许 App 悬浮覆盖其它应用，也不允许读其它 App 的文字，这个功能在 iOS 上无法实现。

## 首次使用要给的权限

| 权限 | 为什么 |
| --- | --- |
| 显示在其他应用上层（悬浮窗） | 让小球浮在浏览器/微信上面 |
| 屏幕捕获（MediaProjection） | 截取球下面那一小块来认字，每次启动确认一次 |
| 通知 | 前台服务常驻，防止被系统杀掉 |

## 自己编译 APK

不用装 Android Studio，推到 GitHub 后由 Actions 自动编译：

1. 把本目录推到 GitHub 仓库；
2. 打开仓库的 **Actions** 标签页，等 `Build APK` 跑完（约 3–5 分钟）；
3. 在本次运行的 **Artifacts** 里下载 `WordBallMobile-apk`，解压得到 `app-debug.apk`；
4. 传到手机安装（首次需允许「安装未知来源应用」）。

本地编译（装了 Android Studio / SDK 的话）：

```bash
gradle assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

## 目录

```
app/src/main/java/com/wordball/mobile/
  MainActivity.java    设置页：开权限、开关、换图
  FloatService.java    前台服务：悬浮球 + 截屏 + 取词主流程
  BallView.java        悬浮球（拖动 / 点击 / 长按 / 状态）
  CardView.java        释义卡片
  OcrHelper.java       ML Kit 文字识别，取光标下的词
  DictService.java     有道词典接口 + 解析
  TtsHelper.java       系统 TTS 发音
  Prefs.java           配置存储
```

## 词典来源

与桌面版相同：有道词典网页版 JSON 接口（`dict.youdao.com/jsonapi`），失败时用 `suggest` 接口兜底。只发送识别出的那一个单词，不截屏上传。

仅供个人学习使用，词典内容版权归有道所有。
