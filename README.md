# НИК для Android

Инженерный калькулятор: 115 расчётов по отоплению, вентиляции, водоснабжению и математике, выражения любой длины, списки связанных формул, справочник и энциклопедия. Работает без интернета, Android 6.0 и новее.

Описание и готовый APK: **[prosto-site.pro/apps/nik](https://prosto-site.pro/apps/nik/)**. Считать можно и в браузере: [prosto-site.pro/calc/nik](https://prosto-site.pro/calc/nik/).

*NIK is an engineering calculator for Android with 115 ready-made HVAC, plumbing and maths calculations. The app interface is in Russian; an English version runs in the browser: [prosto-site.pro/en/calc/nik](https://prosto-site.pro/en/calc/nik/).*

## Сборка

Нужны JDK 17 или новее, Android SDK 36 и Gradle 9.

```bash
gradle :app:assembleDebug
```

Для подписанной сборки создайте в корне файл `keystore.properties` и выполните `gradle :app:assembleRelease`. Без этого файла release собирается неподписанным. Ключ в хранилище не добавляйте.

```properties
storeFile=/путь/к/ключу.jks
storePassword=…
keyAlias=…
keyPassword=…
```

## Авторы

Оригинальную программу НИК для Windows написал Владислав Волков. Эта версия вдохновлена его работой, сделана независимо и не является официальным выпуском автора. Формулы, картинки, руководство и справочники опубликованы с его согласия.

Лицензия MIT относится к коду версии для Android, см. [LICENSE](LICENSE).
