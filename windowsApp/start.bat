@echo off
setlocal
cd /d "%~dp0"
if not exist "node_modules\electron\dist\electron.exe" (
  echo [Whaleness] 正在安装依赖...
  call npm install
  if errorlevel 1 (
    echo [Whaleness] 依赖安装失败，请检查网络后重试。
    pause
    exit /b 1
  )
)
start "" "node_modules\electron\dist\electron.exe" .
endlocal
