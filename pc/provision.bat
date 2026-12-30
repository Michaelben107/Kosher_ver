@echo off
setlocal
cd /d "%~dp0"
set "ADB=adb"
if exist "%~dp0platform-tools\adb.exe" set "ADB=%~dp0platform-tools\adb.exe"
set "PKG=com.qin.gardien"
rem Passe a 1 si une etape echoue : la fenetre reste alors ouverte a la fin
set ERR=0

echo === Installeur du telephone cachere ===
echo Le telephone doit etre reinitialise (sans compte) et le debogage USB autorise.
echo.
:askpin
set "PIN="
set /p "PIN=Choisis un code PIN (4 a 12 chiffres): "
echo %PIN%| findstr /r "^[0-9][0-9][0-9][0-9][0-9]*$" >nul || (echo PIN invalide. & goto askpin)

echo.
echo [1/8] Attente du telephone...
"%ADB%" wait-for-device
echo [2/8] Installation de l'application...
"%ADB%" install -r -t "%~dp0kosher.apk" || (echo [ERREUR] Echec de l'installation. & pause & exit 1)
echo [3/8] Le telephone devient proprietaire de l'appareil...
set UPDATE=0
"%ADB%" shell dumpsys device_policy | findstr /C:"%PKG%" >nul && set UPDATE=1
if "%UPDATE%"=="1" goto already_owner
"%ADB%" shell dpm set-device-owner %PKG%/.AdminReceiver
"%ADB%" shell dumpsys device_policy | findstr /C:"%PKG%" >nul && goto owner_done
echo.
echo [ERREUR] Le telephone n'a pas accepte. Reinitialise-le, sans ajouter de compte, puis recommence.
pause
exit 1
:already_owner
echo       Deja fait : c'est une mise a jour, tout est garde.
:owner_done
echo [4/8] Enregistrement du code PIN...
"%ADB%" shell am broadcast -n %PKG%/.CommandReceiver -a %PKG%.CMD --es cmd SET_PIN --es arg "%PIN%" | findstr /C:"result=1" >nul && goto pin_done
echo [ERREUR] Code PIN non enregistre. Mise a jour : entre d'abord le code sur le telephone, puis relance.
set ERR=1
:pin_done
echo [5/8] Activation des filtres et services...
"%ADB%" shell settings put secure enabled_accessibility_services %PKG%/%PKG%.ContentGuardService:%PKG%/%PKG%.CallKeysService
"%ADB%" shell settings put secure accessibility_enabled 1
"%ADB%" shell settings put secure enabled_notification_listeners %PKG%/%PKG%.NotifHider
"%ADB%" shell cmd notification allow_listener %PKG%/%PKG%.NotifHider >nul
"%ADB%" shell pm grant %PKG% android.permission.POST_NOTIFICATIONS
echo [6/8] Ecran toujours vertical (pas de rotation)...
"%ADB%" shell appops set %PKG% WRITE_SETTINGS allow
"%ADB%" shell appops set %PKG% MANAGE_ONGOING_CALLS allow >nul 2>&1
"%ADB%" shell cmd notification allow_dnd %PKG% >nul 2>&1
"%ADB%" shell pm grant %PKG% android.permission.WRITE_SECURE_SETTINGS >nul 2>&1
"%ADB%" shell pm grant %PKG% android.permission.CALL_PHONE >nul 2>&1
"%ADB%" shell pm grant %PKG% android.permission.READ_CALL_LOG >nul 2>&1
"%ADB%" shell pm grant %PKG% android.permission.WRITE_CALL_LOG >nul 2>&1
"%ADB%" shell pm grant %PKG% android.permission.READ_CONTACTS >nul 2>&1
"%ADB%" shell pm grant %PKG% android.permission.READ_PHONE_STATE >nul 2>&1
"%ADB%" shell pm grant %PKG% android.permission.WRITE_CONTACTS >nul 2>&1
"%ADB%" shell pm grant %PKG% android.permission.READ_EXTERNAL_STORAGE >nul 2>&1
"%ADB%" shell pm grant %PKG% android.permission.RECORD_AUDIO >nul 2>&1
"%ADB%" shell pm grant %PKG% android.permission.CAMERA >nul 2>&1
"%ADB%" shell pm grant %PKG% android.permission.READ_MEDIA_IMAGES >nul 2>&1
"%ADB%" shell cmd role add-role-holder android.app.role.DIALER %PKG% >nul 2>&1
"%ADB%" shell telecom set-default-dialer %PKG% >nul 2>&1
"%ADB%" shell settings put secure icon_blacklist rotate,headset,wifi,vpn,airplane,ethernet,data_saver,hotspot,zen
rem Touche rouge (marche/arret sur le Qin) : coupe l'appel au lieu d'eteindre l'ecran
"%ADB%" shell settings put secure incall_power_button_behavior 2
rem Touche du cote, appui long : bloque / debloque le tactile (raccourci du Qin)
"%ADB%" shell "settings put system duoqin_qs_app '[\"Verrou\",\"%PKG%\",\"%PKG%.TouchLockActivity\"]'"
"%ADB%" shell settings put system accelerometer_rotation 0
"%ADB%" shell settings put system user_rotation 0
if not exist "%~dp0fonds\" goto fonds_done
echo       Fonds d ecran (dossier fonds) vers le telephone...
"%ADB%" shell mkdir -p /sdcard/Pictures/Fonds >nul 2>&1
for %%F in ("%~dp0fonds\*.jpg" "%~dp0fonds\*.png") do "%ADB%" push "%%~fF" /sdcard/Pictures/Fonds/ >nul 2>&1
"%ADB%" shell content call --uri content://media --method scan_volume --arg external_primary >nul 2>&1
for %%F in ("%~dp0fonds\*.jpg" "%~dp0fonds\*.png") do "%ADB%" shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/Fonds/%%~nxF >nul 2>&1
:fonds_done
echo [7/8] Applis du dossier apps (ex. Waze)...
set EXTRA=0
if not exist "%~dp0apps\" goto apps_done
for %%F in ("%~dp0apps\*.apk") do call :one_apk "%%~fF"
for %%F in ("%~dp0apps\*.apkm" "%~dp0apps\*.xapk" "%~dp0apps\*.apks") do call :bundle "%%~fF"
for /d %%D in ("%~dp0apps\*") do call :folder "%%~fD"
if "%EXTRA%"=="1" "%ADB%" shell am broadcast -n %PKG%/.CommandReceiver -a %PKG%.CMD --es cmd ALLOW_RECENT >nul
:apps_done
rem Fiche technique du telephone (reglages, touches) pour le depannage : diag_telephone.txt
(
echo === system ===
"%ADB%" shell settings list system
echo === secure ===
"%ADB%" shell settings list secure
echo === global ===
"%ADB%" shell settings list global
echo === touches ===
"%ADB%" shell getevent -pl
echo === ecran ===
"%ADB%" shell wm size
"%ADB%" shell wm density
"%ADB%" shell getprop ro.sf.lcd_density
echo === dialer ===
"%ADB%" shell cmd package resolve-activity --brief -a android.intent.action.DIAL
) > "%~dp0diag_telephone.txt" 2>&1
echo [8/8] Fermeture de tout ce qui est reste ouvert sur le telephone...
call :close_all || set ERR=1
if "%UPDATE%"=="1" goto update_done
echo       Ouverture de l'ecran de configuration sur le telephone...
"%ADB%" shell am start -n %PKG%/.SetupActivity >nul || set ERR=1
echo.
if "%ERR%"=="1" goto failed
echo [OK] Pret. Sur le telephone: choisis les applis et le Wi-Fi/4G, puis "Terminer".
goto finish
:update_done
echo.
if "%ERR%"=="1" goto failed
echo [OK] Mise a jour terminee. Le telephone se reverrouille tout seul a la fin des 10 minutes.
:finish
echo Cette fenetre se ferme toute seule...
ping -n 6 127.0.0.1 >nul
exit 0
:failed
echo [ATTENTION] Une etape a echoue : lis les messages au-dessus. La fenetre reste ouverte.
pause
exit 1

rem Ferme les ecrans restes ouverts (Parametres, Gmail...), comme en les balayant : les applis
rem ne sont pas "arretees de force", elles recoivent toujours leurs messages. Meme commande que provision.py.
:close_all
"%ADB%" shell "cmd statusbar collapse; input keyevent HOME; sleep 1; for t in $(dumpsys activity recents | grep 'Recent #' | grep -v type=home | sed -n 's/.*Task{[^#]*#\([0-9]*\) .*/\1/p'); do am stack remove $t; done; input keyevent HOME" >nul 2>&1
exit /b %ERRORLEVEL%

:one_apk
if /i not "%~x1"==".apk" goto :eof
echo       Installation de %~nx1 ...
"%ADB%" install -r "%~1" && set EXTRA=1 || set ERR=1
goto :eof

:folder
echo       Installation de %~nx1 ...
set "LIST="
for %%A in ("%~1\*.apk") do call set LIST=%%LIST%% "%%~fA"
if defined LIST "%ADB%" install-multiple -r %LIST% && set EXTRA=1 || set ERR=1
goto :eof

:bundle
if not exist "%~1" goto :eof
echo       Installation de %~nx1 ...
set "TMPD=%TEMP%\kosher_bundle"
if exist "%TMPD%" rmdir /s /q "%TMPD%"
mkdir "%TMPD%"
tar -xf "%~1" -C "%TMPD%" >nul 2>&1
set "LIST="
for /r "%TMPD%" %%A in (*.apk) do call set LIST=%%LIST%% "%%A"
if not defined LIST set ERR=1& echo       Fichier illisible : prends plutot la version .apk ou .xapk.
if defined LIST "%ADB%" install-multiple -r %LIST% && set EXTRA=1 || set ERR=1
rmdir /s /q "%TMPD%"
goto :eof
