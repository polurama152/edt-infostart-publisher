## ADDED Requirements

### Requirement: Одна поставка для 1C:EDT 2026.1.3 и 2026.2.2

Плагин Infostart Publisher SHALL устанавливаться из одного update site в 1C:EDT 2026.1.3 и в 1C:EDT 2026.2.2. Поставка SHALL быть собрана против 1C:EDT 2026.1.3 с `Bundle-RequiredExecutionEnvironment: JavaSE-17`.

#### Scenario: Установка в EDT 2026.1.3

- **WHEN** пользователь ставит update site `1.0.0.202612252038` в 1C:EDT 2026.1.3, где уже есть `1.0.0.202612232226`
- **THEN** p2 разрешает зависимости и обновляет feature `ru.rsv.edt.infostart.publisher.feature.feature.group`

#### Scenario: Зависимости в EDT 2026.2.2

- **WHEN** та же поставка проверяется против установленных бандлов 1C:EDT 2026.2.2
- **THEN** `com._1c.g5.v8.dt.core` 28.0.0 входит в диапазон плагина
- **AND** `com._1c.g5.v8.dt.platform.services.core` 24.0.0 входит в диапазон плагина

### Requirement: Диапазоны Require-Bundle покрывают обе версии EDT

`Require-Bundle` плагина SHALL допускать бандлы 2026.1.3 и 2026.2.2: `com._1c.g5.v8.dt.core` в диапазоне `[27.0.0,29.0.0)`, `com._1c.g5.v8.dt.platform.services.core` в диапазоне `[23.0.0,25.0.0)`. Остальные объявленные диапазоны SHALL покрывать версии бандлов обеих установок.

#### Scenario: Старая поставка отвергается в 2026.2.2

- **WHEN** в 1C:EDT 2026.2.2 ставится сборка с `dt.core` `[27.0.0,28.0.0)`
- **THEN** установка завершается ошибкой missing requirement `com._1c.g5.v8.dt.core`

#### Scenario: Новая поставка принимает dt.core 27.0.2 и 28.0.0

- **WHEN** читается манифест сборки `1.0.0.202612252038`
- **THEN** `com._1c.g5.v8.dt.core` объявлен как `[27.0.0,29.0.0)`
- **AND** `com._1c.g5.v8.dt.platform.services.core` объявлен как `[23.0.0,25.0.0)`

### Requirement: Поведение публикации на обеих EDT сохраняется

На 1C:EDT 2026.1.3 и 2026.2.2 плагин SHALL сохранить текущий сценарий: команда «Опубликовать на Infostart…» только у проекта расширения, синхронизация ИБ, сборка `.cfe` через `IThickClientLauncher.exportCfFromInfobase`, запуск YAxUnit тонким клиентом, хранение API-ссылки в Eclipse Secure Storage. Плагин SHALL NOT вызывать методы `RuntimeExecutionArguments`, которые есть только в 2026.2.

#### Scenario: Команда видна у проекта расширения

- **WHEN** в поддерживаемой EDT открыт проект расширения
- **THEN** в контекстном меню проекта есть «Опубликовать на Infostart…»
- **AND** у обычного проекта конфигурации этой команды нет

#### Scenario: Сборка не использует API только 2026.2

- **WHEN** плагин готовит `RuntimeExecutionArguments` для экспорта `.cfe` или запуска клиента
- **THEN** используются `setAccess`, `setUsername`, `setPassword`, `setStartupOption` и `setDisableStartupMessages`
- **AND** не вызываются `setInterfaceVariant`, `setInterfaceTheme` и `setAdditionalInfobaseParameters`
