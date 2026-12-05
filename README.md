# CalDAV Calendar

Android-приложение для работы с календарём по протоколу **CalDAV** (RFC 4791) поверх **WebDAV** (RFC 4918), формат данных — **iCalendar** (RFC 5545).

Логика синхронизации взята из 1С-обработки «ЗагрузкаРаботПерспективаИТ».

## Что умеет

- PROPFIND / REPORT (calendar-query, sync-collection) / PUT / DELETE / MKCALENDAR
- Инкрементальная синхронизация по `ctag` + `sync-token`, полная — при устаревании токена
- Локальное хранилище Room (SQLite): офлайн-доступ к событиям
- Экраны: месяц, день, список; аккаунты; выбор видимых календарей галочками; создание/редактирование события; настройки
- Фоновая синхронизация через WorkManager + перезапуск после перезагрузки
- Тёмная/светлая тема Material 3

## Сборка APK

Требуется: **JDK 17**, **Android SDK (API 34)**, **Gradle 8.7**.

### Вариант 1 — одной командой

```cmd
winget install EclipseAdoptium.Temurin.17.JDK
winget install Google.AndroidStudio
winget install Gradle.Gradle
```

Затем в папке проекта:

```cmd
build.bat
```

Скрипт сам создаст `local.properties`, при отсутствии wrapper-а сгенерирует его и соберёт
`app\build\outputs\apk\debug\app-debug.apk`.

### Вариант 2 — вручную

```cmd
gradle wrapper --gradle-version 8.7
gradlew assembleDebug
```

### Вариант 3 — Android Studio

Открыть папку проекта, дождаться Gradle Sync, `Build → Build Bundle(s) / APK(s) → Build APK(s)`.

## Установка на телефон

```cmd
adb install -r "app\build\outputs\apk\debug\app-debug.apk"
```

Либо скопировать APK на телефон и открыть (нужно разрешить установку из этого источника).

## Release-подпись (для публикации)

1. Создать ключ:
   ```cmd
   keytool -genkeypair -v -keystore release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias caldav
   ```
2. Положить `release.jks` в `keystore/` (папка в `.gitignore`).
3. Создать `key.properties` в корне:
   ```properties
   storeFile=keystore/release.jks
   storePassword=ПАРОЛЬ
   keyAlias=caldav
   keyPassword=ПАРОЛЬ
   ```
4. Добавить в `app/build.gradle.kts` блок `signingConfigs` и подключить его в `release`.
5. `gradlew assembleRelease` → `app\build\outputs\apk\release\app-release.apk`.

## Сборка в GitHub Actions

В репозитории уже лежит `.github/workflows/build-apk.yml`. Секреты и ключи **не нужны** — собирается debug-APK, который скачивается артефактом.

```cmd
git init
git add .
git commit -m "CalDAV Calendar: initial"
git branch -M main
git remote add origin https://github.com/<ВАШ_ЛОГИН>/caldav-calendar.git
git push -u origin main
```

Дальше:

1. Вкладка **Actions** → workflow «Build APK» → зелёная галочка.
2. Открыть запуск → **Artifacts** → `caldav-calendar-debug-apk` → скачать `app-debug.apk`.
3. Тег `v1.0.0` (`git tag v1.0.0 && git push origin v1.0.0`) дополнительно создаст GitHub Release с APK.

Ручной запуск без коммита: **Actions → Build APK → Run workflow**.

## Структура

```
app/src/main/java/com/example/caldavcalendar/
├── model/Models.kt              Room-сущности: Account, Calendar, Event
├── data/CalDavDatabase.kt       Room + DAO
├── caldav/CalDavClient.kt       HTTP-клиент (OkHttp, Basic Auth)
├── caldav/CalDavXml.kt          тела запросов PROPFIND/REPORT/PUT
├── caldav/CalDavParser.kt       разбор XML и iCalendar, генерация VEVENT
├── sync/CalDavSync.kt           WorkManager-воркер, планировщик, BootReceiver
├── ui/Components.kt             общие элементы (TopBar, EmptyState, StatusChip)
├── ui/AppViewModel.kt           единая ViewModel
├── ui/CalendarScreen.kt         месяц / день / список
├── ui/AccountsScreen.kt         аккаунты + выбор календарей галочками
├── ui/AccountSetupScreen.kt     добавление аккаунта с проверкой соединения
├── ui/EventScreens.kt           просмотр и редактирование события
├── ui/SettingsScreen.kt         настройки
├── ui/theme/Theme.kt            Material 3
└── ui/MainActivity.kt           навигация по экранам
```

## Поддерживаемые серверы

Nextcloud, ownCloud, Baïkal, Radicale, Apple Calendar, Google Calendar (CalDAV), Microsoft Exchange (CalDAV), SabreDAV, DAViCal — любой RFC 4791-совместимый.

## Ограничения

- Часовые пояса: `TZID` в iCalendar не разрешается в IANA-базу, время трактуется как UTC. Для большинства серверов этого достаточно, но для событий с плавающим временем возможен сдвиг.
- Повторяющиеся события (`RRULE`) хранятся как есть, развёртки в отдельные вхождения нет.
- `VTODO` (задачи) парсится, но в UI не отображается.
- Нет OAuth2 — только Basic Auth (HTTPS обязателен).