# Proposal

## Why

Сборка Infostart Publisher `1.0.0.202612232226` не устанавливается в 1C:EDT 2026.2.2. Установщик p2 останавливается с ошибкой: плагин требует `com._1c.g5.v8.dt.core` в диапазоне `[27.0.0,28.0.0)`, а в 2026.2.2 стоит `dt.core` 28.0.0. Следом не проходит и `com._1c.g5.v8.dt.platform.services.core`: плагин допускает только `[23.0.0,24.0.0)`, в 2026.2.2 стоит 24.0.0. Плагин собран и документирован только под 2026.1.3, поэтому пользователь 2026.2.2 не может поставить ту же поставку.

## What Changes

- Расширить `Require-Bundle` плагина: `com._1c.g5.v8.dt.core` до `[27.0.0,29.0.0)`, `com._1c.g5.v8.dt.platform.services.core` до `[23.0.0,25.0.0)`.
- Сохранить сборку против 1C:EDT 2026.1.3 на Java 17, чтобы один артефакт ставился и в 2026.1.3, и в 2026.2.2.
- Не вызывать API, которые появились только в 2026.2 (`RuntimeExecutionArguments` — вариант интерфейса, тема, дополнительные параметры ИБ).
- Обновить README, CHANGELOG, описание feature и статью: поддерживаются 2026.1.3 и 2026.2.2.
- Собрать update site `1.0.0.202612252038`.

## Capabilities

### New Capabilities

- `infostart-publisher-edt-compat` — одна поставка плагина Infostart Publisher для 1C:EDT 2026.1.3 и 2026.2.2.

### Modified Capabilities

Нет.

## Impact

- Манифест: `bundles/ru.rsv.edt.infostart.publisher/META-INF/MANIFEST.MF`.
- Документация: `README.md`, `CHANGELOG.md`, `docs/article-infostart.md`, `features/ru.rsv.edt.infostart.publisher.feature/feature.xml`, `pom.xml`.
- Поставка: `dist/ru.rsv.edt.infostart.publisher.site-1.0.0-202612252038.zip`.
- Поведение публикации, YAxUnit и сборки `.cfe` не меняется.
- Вне объёма: отдельная сборка только под 2026.2 / Java 25; поддержка EDT старше 2026.1.3 и новее 2026.2.2.
