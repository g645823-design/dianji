# 自动点击器（支持 GitHub Actions 云端自动编译 APK）

全流程可在手机浏览器中操作 GitHub 仓库完成自动打包：

1. 将本压缩包解压后，把里面的文件直接上传到 GitHub 仓库根目录（注意 `.github/workflows/android.yml` 也要一起上传，不要漏掉隐藏的 `.github` 文件夹）。
2. 上传完成后，进入仓库顶部的 **Actions** 标签页，会看到 **Build Android APK** 工作流自动运行（也可以点 **Run workflow** 手动触发）。
3. 等待构建完成后（绿色对勾），点进该次构建记录，在底部的 **Artifacts** 中下载 `auto-clicker-debug-apk`，解压即可得到 `app-debug.apk` 进行安装。
