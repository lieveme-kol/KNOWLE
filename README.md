# KNOWLE

Персональная образовательная система для Android. KNOWLE превращает импортированные учебные книги в адаптивные курсы с помощью ИИ-преподавателя Lee.

## Текущий этап

Sprint 01 — Android foundation: базовое приложение, Compose UI, пять разделов навигации и три цветовые темы.

## Технологии

- Kotlin
- Jetpack Compose
- Material 3
- Android Gradle Plugin 8.9.2
- Kotlin 2.1.20
- Android SDK 35
- Minimum Android 8.0 (API 26)

## Сборка

Откройте репозиторий в Android Studio с JDK 17 и Android SDK 35. Локальная сборка: `gradle assembleDebug`.

GitHub Actions автоматически собирает Debug APK при push, pull request и ручном запуске workflow.

## Статус

Это ранняя разработка. Импорт FB2, база данных, AI Gateway, локальные и облачные модели, учебный движок и резервное копирование будут добавляться последующими спринтами.
