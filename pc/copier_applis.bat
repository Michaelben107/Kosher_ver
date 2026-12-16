@echo off
setlocal
cd /d "%~dp0"
set "ADB=adb"
if exist "%~dp0platform-tools\adb.exe" set "ADB=%~dp0platform-tools\adb.exe"
echo === Copier des applis depuis TON telephone Android (pas le Qin) ===
echo 1. Sur ton telephone : installe Clalit, Leumi, max, Waze, Tefilon, ChatGPT, Moovit, Kavim depuis le Play Store.
echo 2. Active le debogage USB sur ton telephone et branche-le (le Qin debranche).
echo.
pause
"%ADB%" wait-for-device
if not exist "%~dp0apps" mkdir "%~dp0apps"
for %%P in (clalit.android com.leumi.leumiwallet com.ideomobile.leumicard com.waze com.openai.chatgpt com.tranzmate) do call :copy %%P
rem Tefilon (siddur) : on le trouve par son nom, quel que soit son nom technique
"%ADB%" exec-out pm list packages -3 > "%TEMP%\kosher_pk.txt"
for /f "tokens=2 delims=:" %%P in ('findstr /i "tefil tfil" "%TEMP%\kosher_pk.txt"') do call :copy %%P
rem Kavim (bus) : trouve par son nom
for /f "tokens=2 delims=:" %%P in ('findstr /i "kavim" "%TEMP%\kosher_pk.txt"') do call :copy %%P
echo.
echo [OK] Fini. Debranche ton telephone, branche le Qin et lance provision.bat.
pause
exit /b 0

:copy
"%ADB%" exec-out pm path %1 | findstr "package:" >nul || (echo       %1 : pas installe sur ce telephone, on passe. & goto :eof)
echo       Copie de %1 ...
if exist "%~dp0apps\%1" rmdir /s /q "%~dp0apps\%1"
mkdir "%~dp0apps\%1"
for /f "tokens=2 delims=:" %%A in ('"%ADB%" exec-out pm path %1') do "%ADB%" pull "%%A" "%~dp0apps\%1" >nul
goto :eof
