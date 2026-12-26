# Proposal

## Why

На стенде `UT_dev_1` (workspace `D:\edt_project_ut_1`, 1C:EDT 2026.2.2) к родительскому проекту привязан
только автономный сервер `УТ-trz` (`ServerApplication.УТ-trz`, WST Server Application, `isInfobase:false`).
Прежняя реализация искала ИБ через `IInfobaseAssociationManager.getAssociation(parentProject)` и
дополнительно отбрасывала `InfobaseType.WEB`, поэтому кнопки «Собрать .cfe» и «Прогнать YAxUnit» падали с
«К родительскому проекту «UT_dev_1» не привязана файловая/клиент-серверная информационная база».

Требуется собирать `.cfe` и запускать YAxUnit там, где обычной (файловой/клиент-серверной) ИБ нет, а есть
только приложение автономного сервера.

## What Changes

- Общий резолвер `InfobaseResolver`: привязка расширения → привязка родителя → приложение автономного
  сервера (WST-модуль → ИБ по имени) → единственная зарегистрированная ИБ EDT. Тип ИБ не ограничивается
  (FILE, SERVER, WEB).
- Явный выбор «Информационная база» в свойствах проекта (переопределение автоопределения).
- В `MANIFEST.MF`: зависимости `org.eclipse.wst.server.core`,
  `com.e1c.g5.v8.dt.platform.standaloneserver.wst.core` `[4.0.0,5.0.0)`,
  `com.e1c.g5.dt.applications` `[7.0.0,8.0.0)` и `com.e1c.g5.dt.applications.wst` `[1.1.0,2.0.0)`.
- Сборка `.cfe` на автономном сервере через `IThickClientLauncher.exportCfFromInfobase` (designer-агент).
- Для ИБ автономного сервера `YaxUnitSelfRunner` не вызывает конфигураторные операции перед запуском
  клиента: пропускает `listConfigurationExtensions` (проверка YAXUNIT) и `updateInfobase` (синхронизация).
- Тонкий клиент YAxUnit на автономном сервере запускается через уже существующее приложение EDT
  `ServerApplication.*` (`IApplicationManager.start`). Пользователь не публикует HTTP, не меняет
  настройки сервера и не готовит WEB-ИБ. Обычные файловые и клиент-серверные ИБ по-прежнему
  запускаются по исходной ссылке.

## Осталось (не выполнено)

- Живая проверка, что тонкий клиент, запущенный через приложение автономного сервера, проходит
  `POST /e1cib/login` без «HTTP: Forbidden /e1cib/login — Ошибка разделенного доступа к 1Cv8.1CD»
  (задача 4.4).

## Capabilities

### New Capabilities

- `infostart-publisher-standalone-server` — работа Infostart Publisher на стенде, где к родительскому
  проекту привязан только автономный сервер (WST Server Application).

### Modified Capabilities

Нет.

## Impact

- `bundles/ru.rsv.edt.infostart.publisher/src/ru/rsv/edt/infostart/publisher/core/InfobaseResolver.java`
  (новый, универсальный поиск ИБ).
- `.../core/YaxUnitSelfRunner.java`, `.../core/CfeProjectBuilder.java`, `.../core/EdtInfobaseSyncService.java`,
  `.../core/InfobaseSyncService.java`, `.../core/PublishCoordinator.java`, `.../core/ProjectSettings.java`,
  `.../core/PublisherSettingsService.java` — прокидывание выбранной ИБ и обход конфигуратора для автономного сервера.
- `.../ui/ProjectSettingsPage.java`, `.../ui/PublishDialog.java` — выбор ИБ в настройках.
- `bundles/ru.rsv.edt.infostart.publisher/META-INF/MANIFEST.MF` — новые зависимости.
- Поставки: `dist/ru.rsv.edt.infostart.publisher.site-1.0.0-202612252300.zip` (текущая).
