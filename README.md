# 堆域 Github

手机上专门用来**存取 GitHub** 的安卓客户端。

原生 Java 写的，零第三方依赖、不用 androidx、不用 lambda、不用 Gradle ——
所以只有 AIDE 的老工程也能直接打开编译。界面沿用 yytt（堆域浏览器）的同一套布局和配色。

---

## 为什么有这个

官方 GitHub Mobile 在国内手机上不好装（Play 商店要账号、新版只放 aab），
第三方客户端要么没有中文，要么不能建仓库、不能往仓库里发文件夹。

这个 App 只干一件事：把仓库读写这件事在手机上做干净的。

## 功能

| 功能 | 说明 |
|---|---|
| 令牌登录 | 填一次 PAT，保存在本机，不上传 |
| 仓库列表 | 我的仓库 / 星标 / 通知，按更新时间排序 |
| 搜索 | 按关键词搜全站仓库 |
| 新建仓库 | 名字、简介、公开/私有、可选 README 初始提交 |
| 分支 | 列出全部分支，随时切换 |
| 文件树 | 逐层浏览目录，面包屑返回上一级 |
| 看文件 | 文本直接预览（横向滚动，长行不折行），二进制显示大小 |
| 编辑 / 新建 / 删除 | 每次操作都是一次真实提交（带 sha，冲突会提示） |
| **整文件夹上传** | 选手机里的一个文件夹，整批提交到当前分支（Git Data API，一次提交） |
| 下载 | 整个仓库下载成 zip；单个文件也能另存 |
| 提交历史 | 看最近 30 条提交 |
| Issues | 列表、正文、评论，能直接发评论 |
| 标星 | 看仓库时一键标星 / 取消 |

## 装哪个

仓库根目录的 `apk/` 里就是编译好的安装包：

```
apk/duiyu-github-1.0.0.apk
```

也可以点仓库的 **Releases**，或者 **Actions** 里下载构建产物。

## 令牌怎么弄

1. 打开 https://github.com/settings/tokens/new
2. Note 随便写，比如 `DuiyuGithub`
3. 勾上 **repo**（要读私有仓库、要能提交）
4. 生成后复制，粘进 App

令牌只存在手机本地（SharedPreferences），App 不会发到任何第三方。

## 在 AIDE 里编译

1. AIDE → 菜单 → **Git / Clone repository**
2. 地址：`https://github.com/FeiNanShu/duiyu-github.git`
3. 克隆完直接 Run
4. 如果报找不到 `android-28`，打开 `project.properties`，把
   `target=android-28` 改成 AIDE 里装了的版本（`android-21` / `android-26` …）

> ⚠️ 改代码时不要引入 androidx、lambda、Java 8 的 Stream，
> 否则 AIDE 会编译失败。这个工程刻意全部用的是老写法。

## 用命令行编译

```bash
bash build.sh
# 产物：build/duiyu-github-1.0.0.apk
```

`build.sh` 里写死了工具链路径，换机器时改开头三行（`JAVA_HOME` / `BT` / `AJ`）。

## 目录结构

```
AndroidManifest.xml                 清单（INTERNET）
project.properties                  target SDK，按 AIDE 里有的版本改
.project                            Eclipse / AIDE 工程描述
build.sh                            命令行构建脚本
src/com/feinanshu/duiyugithub/
    MainActivity.java               全部界面 + 交互
    GhApi.java                      GitHub REST 封装（含同步链路，给批量上传用）
    GhStore.java                    令牌 / 账号本地存储
res/values/strings.xml              App 名字
res/values/styles.xml               主题
res/drawable/ic_launcher.xml        图标（vector）
.github/workflows/build.yml        推代码自动出 APK
```

## 已知限制

- 私有仓库的 zip 下载要令牌，已做重定向跟随；个别企业版实例可能拦
- 一次批量上传最多 400 个文件、单文件 45MB、总量 180MB
- 文件树用的是 `recursive=1`，超大仓库 GitHub 会截断，App 会提示
- 没有做 clone 到本地目录（手机上用 zip 下载更实用）

## 许可

除特别注明外，跟堆域其它仓库一致。
