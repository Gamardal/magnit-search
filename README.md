# Магнит Поиск (Android + iOS)

Мобильное приложение для поиска товаров в магазинах **«Магнит»** сразу по нескольким точкам, сравнения цен, отслеживания наличия и совместных семейных покупок в реальном времени через **Firebase Cloud Firestore**.

## Возможности
- **Поиск цен по магазинам:** параллельный опрос выбранных магазинов «Магнит» и сортировка предложений от самой низкой цены к высокой.
- **Фильтр по городу / улице и форматам:** «Магнит у дома», «Магнит Семейный», «Магнит Экстра», «Магнит Косметик».
- **Корзина с группировкой по магазинам:** можно отмечать купленные товары и назначать, кто из семьи в какой магазин идёт.
- **Уведомления о наличии:** проверка остатков в фоне (`WorkManager` на Android) и вручную (`UNUserNotificationCenter` на iOS / Android-уведомления).
- **Семейная синхронизация (Firebase Live):** комнаты вида `FAM-XXXX` работают одновременно на Android и iOS.

## Структура проекта
- `app/` — Android-приложение (Kotlin, Jetpack Compose, Material 3, OkHttp, Coil, WorkManager, Firebase Firestore + Auth).
- `ios/` — iOS-приложение (SwiftUI, async/await `URLSession`, Firebase iOS SDK, `project.yml` для XcodeGen).
- `.github/workflows/build.yml` — GitHub Actions сборка для Android и iOS.

## Сборка Android
1. Положите ваш `google-services.json` (пакет `com.magnit.pricefinder`) в `app/google-services.json`.
2. Соберите APK:
   ```bash
   ./gradlew assembleDebug
   ```
   Готовый файл: `app/build/outputs/apk/debug/app-debug.apk`.

## Сборка iOS (на macOS)
1. Положите ваш `GoogleService-Info.plist` (из того же проекта Firebase) в `ios/MagnitPriceFinder/GoogleService-Info.plist`.
2. Установите [XcodeGen](https://github.com/yonaskolb/XcodeGen) и сгенерируйте `.xcodeproj`:
   ```bash
   cd ios
   brew install xcodegen
   xcodegen generate
   open MagnitPriceFinder.xcodeproj
   ```
