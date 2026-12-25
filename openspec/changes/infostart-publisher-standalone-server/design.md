# Design

## Context

Infostart Publisher собирает `.cfe` расширения и запускает YAxUnit. Обе операции исторически требовали
привязанную к родительскому проекту файловую/клиент-серверную ИБ. На целевом стенде такой ИБ нет — только
автономный сервер.

## Находки (доказанные факты)

1. Привязка на стенде — это **приложение** автономного сервера, а не `InfobaseReference`:
   `mcp list_applications` возвращает `ServerApplication.УТ-trz`, `isInfobase:false`,
   `typeName: "WST Server Application"`. Поэтому `IInfobaseAssociationManager.getAssociation(project)`
   пуст, а прежний фильтр `getInfobaseType() != InfobaseType.WEB` отбрасывал остальное.
2. В списке ИБ EDT (`C:\Users\v\AppData\Roaming\1C\1CEStart\ibases.v8i`) запись
   `[УТ-trz] Connect=File="D:\edt_project_ut_1\.diagnostic-db\"`. То есть `УТ-trz` — это **файловая** ИБ,
   указывающая на каталог данных автономного сервера. `ibsrv.exe` держит `…\.diagnostic-db\1Cv8.1CD`
   эксклюзивно.
3. Сборка `.cfe` через `IThickClientLauncher.exportCfFromInfobase` работает на автономном сервере:
   EDT ходит через designer-агент автономного сервера (в логе
   «Saving infobase УТ-trz configuration to …cfe»).
4. Конфигуратор (designer) и тонкий клиент на автономном сервере несовместимы: конфигуратор открывает
   файловую базу эксклюзивно, и тонкий клиент по HTTP получает
   «HTTP: Forbidden /e1cib/login — Ошибка разделенного доступа к 1Cv8.1CD». Конфликт возникает даже при
   уже синхронизированной базе (кнопка «Синхронизировать ИБ» неактивна).
5. Тонкий клиент у нас запускается через `IThinClientLauncher.startClientByInfobaseReference` по файловой
   ссылке. При подготовке запуска EDT сам делает «Preparing application → connecting to designer agent» —
   это конфигураторное соединение и есть источник блокировки.

## Goals / Non-Goals

**Goals:**
- Собирать `.cfe` на стенде с автономным сервером (выполнено).
- Запускать YAxUnit на автономном сервере по HTTP без конфликта с конфигуратором (частично; см. след. шаг).
- Сохранить существующий путь через обычную привязанную ИБ.

**Non-Goals:**
- Не менять исходники расширения `UT_dev_1.RSV_Маркетплейсы` и базу.
- Не переписывать механизм синхронизации/сборки на `ibcmd` (не в этой итерации).
- Не откатывать открытый change `compat-infostart-publisher-edt-2026-2`.

## Decisions

1. **Универсальный резолвер `InfobaseResolver`.** Порядок: ассоциация расширения → ассоциация родителя →
   приложение автономного сервера (WST-модуль `StandaloneServerInfobase` → ИБ по имени в
   `IInfobaseManager`) → единственная ИБ EDT. Любой тип ИБ. Выбранная в настройках ИБ имеет приоритет.
2. **Для автономного сервера сборка `.cfe` остаётся на файловой ссылке** (designer-агент работает).
3. **Для автономного сервера `YaxUnitSelfRunner` не вызывает конфигуратор** перед запуском клиента:
   пропускает `listConfigurationExtensions` и `updateInfobase` (иначе база блокируется).

## Осталось / Следующий шаг

Тонкий клиент YAxUnit должен запускаться по **HTTP-адресу автономного сервера**, а не по файловой ссылке.
Возможные реализации:

- Построить WEB `InfobaseReference` из `IStandaloneServerService.getInfobaseUrl(StandaloneServerInfobase)`
  и UUID ИБ (`InfobaseReferences.newWebInfobaseReference`), передать её в `startClientByInfobaseReference`;
- либо запускать клиента через отладочное ядро EDT по приложению (`ATTR_APPLICATION_ID =
  ServerApplication.УТ-trz`), как это делает MCP `yaxunit_tests`.

Критерий приёмки: тонкий клиент проходит `POST /e1cib/login` без «Ошибка разделенного доступа», а
сборка `.cfe` и синхронизация по-прежнему работают.
