# Tasks

## 1. Спецификация

- [x] 1.1 Создать OpenSpec change `compat-infostart-publisher-edt-2026-2`.
- [x] 1.2 Добавить capability `infostart-publisher-edt-compat` с требованиями к одной поставке для 2026.1.3 и 2026.2.2.

## 2. Совместимость сборки

- [x] 2.1 Расширить в `MANIFEST.MF` диапазон `com._1c.g5.v8.dt.core` до `[27.0.0,29.0.0)`.
- [x] 2.2 Расширить диапазон `com._1c.g5.v8.dt.platform.services.core` до `[23.0.0,25.0.0)`.
- [x] 2.3 Оставить target platform EDT 2026.1.3 и `Bundle-RequiredExecutionEnvironment: JavaSE-17`.
- [x] 2.4 Обновить README, CHANGELOG, feature.xml, pom.xml и статью: поддержка 2026.1.3 и 2026.2.2.

## 3. Сборка и проверка

- [x] 3.1 `mvn clean verify` на JDK 17: 99 unit-тестов и 7 smoke-тестов, `BUILD SUCCESS`.
- [x] 3.2 Проверить собранный манифест `1.0.0.202612252038`: новые диапазоны, `Require-Capability` JavaSE 17, class-file major 61.
- [x] 3.3 p2 director `-verifyOnly` на 2026.1.3: обновление с `1.0.0.202612232226` на `1.0.0.202612252038` проходит.
- [x] 3.4 Сверить `Require-Bundle` новой сборки с `bundles.info` EDT 2026.2.2: `dt.core` 28.0.0 и `platform.services.core` 24.0.0 входят в диапазоны.
- [x] 3.5 Положить update site в `dist/ru.rsv.edt.infostart.publisher.site-1.0.0-202612252038.zip`.
- [ ] 3.6 Установить сборку в живую 1C:EDT 2026.2.2 и проверить команду «Опубликовать на Infostart…» у проекта расширения.
- [ ] 3.7 На 2026.2.2 проверить синхронизацию ИБ и сборку `.cfe` из диалога публикации.

## 4. Завершение

- [x] 4.1 `openspec validate compat-infostart-publisher-edt-2026-2`.
