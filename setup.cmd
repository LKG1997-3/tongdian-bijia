@echo off
rem 重新拉取编译工具链（JDK 21 + Gradle 8.9）到 .toolchain\
rem 需要 Node.js 18+；网络要是坏了就多跑几次。
setlocal
cd /d "%~dp0"
where node >nul 2>nul
if errorlevel 1 (
  echo [x] 没找到 node，请先装 Node.js 18+ 再运行本脚本。
  exit /b 1
)
node tools\download.mjs
if errorlevel 1 (
  echo [x] 下载失败，检查网络后重试。
  exit /b 1
)
echo [ok] 工具链就绪，可以运行 build.cmd assembleDebug
endlocal
