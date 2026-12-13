# 词球 Android（WordBall Mobile）

一个可拖动的小球浮在任何 App 之上，**点一下球**，自动截屏，点击单词即弹出中文释义卡片并朗读。

> 原理：截取屏幕 → ML Kit OCR 认字 → 查有道词典 → 弹卡片。

## 直接下载安装

**APK 下载地址：**

<https://github.com/JI-6469/translation/releases/download/v1.0.2/WordBall-1.0.2.apk>

或者在仓库的 **Releases** 页面下载 `WordBall-1.0.2.apk`（约 45 MB，内置离线 OCR 模型，装完不用再联网下模型）。

安装：手机上点开 APK → 允许「安装未知来源应用」→ 安装。

## 安装好之后怎么用

1. 打开「词球」，点 **开启悬浮球**
2. 依次允许两个权限：
   - **显示在其他应用上层**（悬浮窗）
   - **屏幕捕获**（每次启动确认一次；只用来给当前屏幕拍一张快照，图片不上传）
3. 屏幕上出现小圆球
4. **点一下小球** → 屏幕定格（拍一张快照盖在上面）→ 顶部提示「点单词查词」
5. **点屏幕上任意一个英文单词** → 弹出释义卡片 + 美式发音
6. **再点一下小球** → 退出定格，回到原来的界面

> 定格模式下，屏幕是"冻住"的，点哪儿都不会触发原 App 的操作，只会查词。
> 想换一个词，直接在定格画面上点另一个词就行。

设置页里可以：暂停取词、更换悬浮球图片、查看生词本、**导出生词本**、开关自动朗读。

## 导出功能

设置页 → **「生词本」** 或 **「导出生词本」** → 三种方式任选：

| 方式 | 说明 |
| --- | --- |
| **保存为 CSV 文件** | 存成 `词球生词本-日期.csv`，带 UTF-8 BOM，Excel / WPS 直接打开不乱码 |
| **分享文本** | 走系统分享，发微信、备忘录、邮件都行 |
| **复制到剪贴板** | 直接粘贴到任何地方 |

导出的内容包括：**单词、释义、加入时间**（收藏时会顺手把释义一起存下来）。

生词本数据存在 App 私有目录的 `vocab.json` 里，旧版本只存单词的格式会自动迁移。

## 手机要求

- **Android 8.0 (API 26) 及以上**
- iPhone 用不了：iOS 不允许 App 悬浮覆盖其它应用，也不允许读其它 App 的文字。

## 项目结构

```
app/src/main/java/com/wordball/mobile/
  MainActivity.java    设置页：授权、开关、换图、生词本
  FloatService.java    前台服务：悬浮球 + 截屏 + 取词主流程
  BallView.java        悬浮球（拖动 / 点击 / 长按 / 状态）
  WordCard.java        释义卡片
  OcrHelper.java       ML Kit 文字识别，取球下面的那个词
  DictService.java     有道词典接口 + 解析
  TtsHelper.java       系统 TTS 发音（美音）
  Prefs.java           配置存储
```

## 自己编译

推送到 `main` 分支后，GitHub Actions 会自动编译（`.github/workflows/android.yml`），在 Actions 的 Artifacts 里下载 APK。

本地编译（装了 Android Studio / SDK 的话）：

```bash
gradle assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

## 词典来源

与桌面版相同：有道词典网页版 JSON 接口（`dict.youdao.com/jsonapi`），失败时用 `suggest` 接口兜底，再失败退回 `dictionaryapi.dev`。只发送识别出的那一个单词，不截屏上传。

仅供个人学习使用，词典内容版权归有道所有。

## 更新记录

- **v1.0.2** — 新增生词导出（CSV / 分享 / 复制），收藏时连释义一起存。
- **v1.0.1** — 改成「定格点词」模式：点小球冻结屏幕，点哪个词查哪个词，再点小球退出。
- **v1.0.0** — 首个可安装版本。
