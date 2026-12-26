# Tasks

## 1. Спецификация

- [x] 1.1 Создать OpenSpec change `infostart-publisher-standalone-server`.
- [x] 1.2 Добавить capability `infostart-publisher-standalone-server` с требованиями к автономному серверу.

## 2. Универсальный поиск ИБ

- [x] 2.1 Реализовать `InfobaseResolver`: расширение → родитель → автономный сервер → единственная ИБ, любой тип.
- [x] 2.2 Убрать фильтр `InfobaseType.WEB` из `CfeProjectBuilder`, `YaxUnitSelfRunner`, `EdtInfobaseSyncService`.
- [x] 2.3 Добавить явный выбор «Информационная база» в свойствах проекта и сохранить в настройках.
- [x] 2.4 Добавить в `MANIFEST.MF` `org.eclipse.wst.server.core` и `com.e1c.g5.v8.dt.platform.standaloneserver.wst.core`.

## 3. Сборка .cfe

- [x] 3.1 Проверить, что «Собрать .cfe» собирает `.cfe` на автономном сервере (лог «Saving infobase УТ-trz configuration to …cfe»).

## 4. Прогон YAxUnit

- [x] 4.1 Для ИБ автономного сервера не вызывать `listConfigurationExtensions` перед запуском клиента.
- [x] 4.2 Для ИБ автономного сервера не вызывать `updateInfobase` перед запуском клиента.
- [x] 4.3 Запускать тонкий клиент через уже существующее приложение автономного сервера EDT (`ServerApplication.*`), без публикации HTTP и без подготовки WEB-ИБ пользователем.
- [ ] 4.4 Проверить, что тонкий клиент проходит `POST /e1cib/login` без «Ошибка разделенного доступа».

## 5. Завершение

- [x] 5.1 `openspec validate infostart-publisher-standalone-server`.
