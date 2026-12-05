@echo off
setlocal enabledelayedexpansion
cd /d "%~dp0"

echo === CalDAV Calendar: сборка debug-APK ===
echo.

where java >nul 2>nul
if errorlevel 1 (
    echo [!] Java не найдена. Установите JDK 17:
    echo       winget install EclipseAdoptium.Temurin.17.JDK
    echo     После установки закройте и снова откройте консоль.
    exit /b 1
)

if not exist "local.properties" (
    set "SDK=%LOCALAPPDATA%\Android\Sdk"
    if exist "!SDK!" (
        echo [*] Найден Android SDK: !SDK!
        echo sdk.dir=!SDK!> local.properties
    ) else (
        echo [!] Android SDK не найден.
        echo     Установите Android Studio:
        echo       winget install Google.AndroidStudio
        echo     В ней через SDK Manager установите Android 14 ^(API 34^).
        exit /b 1
    )
)

if not exist "gradle\wrapper\gradle-wrapper.jar" (
    echo [*] Gradle wrapper отсутствует — создаю через локальный Gradle...
    where gradle >nul 2>nul
    if errorlevel 1 (
        echo [!] Gradle не найден. Установите:
        echo       winget install Gradle.Gradle
        exit /b 1
    )
    call gradle wrapper --gradle-version 8.7
    if errorlevel 1 (
        echo [!] Не удалось создать wrapper.
        exit /b 1
    )
)

echo [*] Собираю...
call gradlew assembleDebug
if errorlevel 1 (
    echo.
    echo [!] Сборка завершилась с ошибкой. Смотрите сообщения выше.
    exit /b 1
)

echo.
echo [OK] APK готов:
echo      app\build\outputs\apk\debug\app-debug.apk
echo.
echo Установить на телефон по USB:
echo      adb install -r "app\build\outputs\apk\debug\app-debug.apk"