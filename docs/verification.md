# Журнал проверок Infostart Publisher

Дата: 2026-12-19. Окружение: Windows 11 x86_64, `D:\dev`.

> **Обновление 23.12.2026 (после замечаний модератора).** Запуск YAxUnit переведён на собственный
> механизм без `edt-test-runner` (`YaxUnitSelfRunner`): обновление ИБ из проекта, `xUnitParams.json`,
> запуск тонкого клиента 1С с `RunUnitTests`, чтение `junit.xml`. Fragment
> `ru.rsv.edt.infostart.publisher.junit`, его feature и каталог `releng/test-runner-repository/`
> удалены; в настройках проекта вместо «Конфигурация запуска YAxUnit» — «Расширение + тестовый модуль».
> Сборка: 101 unit-тест ядра + 9 OSGi smoke = 110, BUILD SUCCESS. Ниже — исторический журнал проверок.

## Окружение (проверено до начала реализации)

| Что | Результат |
|---|---|
| OpenSpec CLI | `openspec 1.14.1`; `openspec validate add-edt-infostart-publisher --strict` → `Change 'add-edt-infostart-publisher' is valid`, exit 0 |
| 1C:EDT | установлена `C:\Program Files\1C\1CE\components\1c-edt-2026.1.3+25-x86_64` (2026.1.3+25); также присутствуют 2025.2.6 и 2026.1.2 |
| JDK 17 | `C:\Program Files\Microsoft\jdk-17.0.18.8-hotspot`, `openjdk 17.0.18` |
| Maven | Apache Maven 3.9.9 |
| Git | 2.56.0 |
| Maven/Tycho | Tycho 4.0.10 разрешён и скачан из Maven Central; в списке локального репозитория появился `tycho-maven-plugin 4.0.10` |
| edt-test-runner в установленной EDT | **не установлен** (среди 1555 bundle установки нет `ru.biatech.edt.junit`/`ru.biatech.edt.xtest.feature`, точки расширения нет) |
| Откуда взят тест-раннер | официальный релиз GitHub `bia-technologies/edt-test-runner` tag `25.01` → `edt-test-runner.25.01.zip` → `repository.zip`; распакован и без изменений положен в `releng/test-runner-repository/` (bundle `ru.biatech.edt.junit 25.1.0.v20250204-1044`, feature `ru.biatech.edt.xtest.feature.feature.group 25.1.0.v20250204-1044`) |
| Особенность окружения | системный `JAVA_HOME` указывал на JDK 11, поэтому все сборки запускались с `JAVA_HOME=C:\Program Files\Microsoft\jdk-17.0.18.8-hotspot`; локальный репозиторий Maven вынесен в `D:\dev\.mvn-repository` через `-s .mvn\settings.xml` (`.mvn/` и `.mvn-repository/` в `.gitignore`) |
| TLS/сеть | Maven Central доступен Maven'у; GitHub — `git`/Java; системный `curl` в этом окружении падал с `SEC_E_NO_CREDENTIALS` (не использовался для вывода об окружении) |
| API-ссылка Инфостарта | владельцем не предоставлена; в репозитории и логах отсутствует; для тестов используются только фиктивные `https://api.example.test/...` и локальный `HttpServer` |

Команды сборки выполнялись из `D:\dev`:

```powershell
$env:JAVA_HOME='C:\Program Files\Microsoft\jdk-17.0.18.8-hotspot'
mvn -B -s D:\dev\.mvn\settings.xml clean verify
mvn -B -s D:\dev\.mvn\settings.xml -Pcore-only clean verify
```

## Группа 1. Каркас и сборка

- **1.1** ✅ `mvn clean verify` → BUILD SUCCESS. Получены `features/ru.rsv.edt.infostart.publisher.feature_1.0.0.<qualifier>.jar`,
  `features/ru.rsv.edt.infostart.publisher.junit.feature_1.0.0.<qualifier>.jar`,
  `releng/.../target/repository/{content.jar,artifacts.jar,features/,plugins/,p2.index}` и две feature в `content.jar`.
  Первая сборка: 20 с; повторные — 15–20 с.
- **1.2** ✅ `mvn -Pcore-only clean verify` → BUILD SUCCESS (только ядро, без `ru.biatech.edt.junit` в target platform и в reactor).
  В `MANIFEST.MF` ядра нет `Require-Bundle` на тест-раннер (проверено OSGi-тестом `coreManifestHasNoHardRequirementOnTestRunner`).
  Интеграция — отдельный fragment `ru.rsv.edt.infostart.publisher.junit`
  (`Fragment-Host: ru.biatech.edt.junit;bundle-version="[25.1.0,26.0.0)"`) в отдельной feature.
  Причина fragment'а: опубликованный `ru.biatech.edt.junit 25.1.0` не содержит `Export-Package`, и обычный bundle
  не смог бы загрузить `TestRunListener`/`ITestRunSession` (проверено пробником: access restriction при компиляции и
  `NoClassDefFoundError` в OSGi-рантайме); fragment делит загрузчик классов хоста.
- **1.3** ✅ JUnit 4 подключён в Tycho-модулях (plain `maven-surefire-plugin` для unit-тестов внутри eclipse-plugin,
  `tycho-surefire-plugin` для OSGi smoke-тестов). Итог: **100 + 23 + 10 = 133 теста, 0 падений** (после перевода интеграции на `SessionBridge`, ужесточения проверок `.cfe` и добавления сборки/тестирования из диалога).
  Чувствительность проверена временным `DeliberateFailureProbeTest`: `mvn -Pcore-only verify` →
  `Tests run: 95, Failures: 1` → **BUILD FAILURE**; зонд удалён, после удаления снова BUILD SUCCESS.
- **1.4** ⚠️/✅ Статически: OSGi-тесты подтверждают регистрацию команды `ru.rsv.edt.infostart.publisher.publish`,
  handler'а `PublishHandler`, пункта меню и `visibleWhen`: `selection → iterate → adapt IProject → test
  org.eclipse.core.resources.projectNature = com._1c.g5.v8.dt.core.V8ExtensionNature`. Дополнительно тот же
  `enabledWhen` стоит на handler'ах. **Визуальная проверка в работающей EDT не выполнена** — Windows-сессия
  заблокирована (`cua.getCapabilities()` → `sessionLocked: true`, `SESSION_LOCKED`).
- **1.5** ✅ OSGi smoke-прогон Tycho Surefire: 9 тестов зелёные; в `tests/.../target/work/data/.metadata/.log`
  ошибок нет (файл не создан — ошибок не записано); `coreLoadsWithoutEdtTestRunnerInstalled` подтверждает, что
  в smoke-рантайме нет bundle/EP тест-раннера, а ядро загружается; `activatorStartsAndPluginInstanceAvailable`
  поднимает активатор.

### Проверка установки/удаления в копии EDT (headless, без GUI)

Установленная EDT скопирована в `D:\dev\.tools\edt-acceptance\1c-edt-2026.1.3` (вне git; dropin MCP:RSV удалён в копии).
Из-за того, что `configuration/config.ini` продукта задаёт `eclipse.application=org.eclipse.ui.ide.workbench`, для
headless-вызова на время убиралась только эта строка в копии; запускался
`org.eclipse.equinox.p2.director` через Equinox launcher на JDK 17.

1. Попытка установить feature, включавшую fragment, **без** edt-test-runner — p2 не смог разрешить fragment без хоста
   (`not satisfy dependency … ru.rsv.edt.infostart.publisher.junit`). Поэтому fragment вынесен в отдельную feature
   `ru.rsv.edt.infostart.publisher.junit.feature`, а основная feature содержит только ядро и ставится без раннера.
2. Установка `-repository file:/D:/dev/releng/test-runner-repository -repository <наш site> -installIU
   ru.biatech.edt.xtest.feature.feature.group -installIU ru.rsv.edt.infostart.publisher.feature.feature.group
   -installIU ru.rsv.edt.infostart.publisher.junit.feature.feature.group` → `Operation completed in 9126 ms`.
   В копии EDT появились `features/ru.biatech.edt.xtest.feature_25.1.0...`,
   `features/ru.rsv.edt.infostart.publisher.feature_1.0.0.202612191637`,
   `features/ru.rsv.edt.infostart.publisher.junit.feature_1.0.0.202612191637`, jar'ы в `plugins/`, а в
   `configuration/org.eclipse.equinox.simpleconfigurator/bundles.info` — строки для
   `ru.biatech.edt.junit`, `ru.rsv.edt.infostart.publisher`, `ru.rsv.edt.infostart.publisher.junit`.
3. Удаление: `-uninstallIU …feature.feature.group -uninstallIU …junit.feature.feature.group` →
   `Operation completed in 3649 ms`; обе feature и оба bundle исчезли из `features/` и `bundles.info`
   (неиспользуемые jar в `plugins/` p2 оставляет как артефакты). edt-test-runner при этом остался установлен.
   Команда «исчезла» в GUI не проверялась по причине блокировки сессии; отсутствие bundle в `bundles.info`
   означает, что плагин не загружается.

## Группа 2. Настройки проекта и Secure Storage

- **2.1** ✅ `PublisherSettingsServiceTest` (11 тестов): сохранение/чтение целей, активной цели, `.cfe`, имени
  конфигурации, последней версии; «перезапуск» сервиса над тем же workspace-store восстанавливает значения;
  API-ссылка в preferences отсутствует. Preferences-хранилище — `InstanceScope` узел `ru.rsv.edt.infostart.publisher`
  (workspace `.metadata`, не файлы проекта); UI-страница свойств проекта реализована.
  ⚠️ Реальный перезапуск EDT с проверкой значений на диске и UI-полем не выполнялся (сессия заблокирована).
- **2.2** ✅ тесты: `http://…` отклоняется; при недоступном хранилище `addTarget` бросает
  `SecretStorageException` и ничего не сохраняет; preferences/файлы/лог не содержат секретных фрагментов;
  `ApiUrl.toString()` маскирует. Хранилище — Equinox `SecurePreferencesFactory.getDefault()`/`ISecurePreferences`
  (в EDT 2026.1.3 старый `SecureStorage` удалён из `org.eclipse.equinox.security 1.4.100`).
- **2.3** ✅ тесты переименования цели (секрет/активная цель/последняя версия переносятся), удаления цели
  (секрет и lastPublished удаляются, активной становится первая оставшаяся), переключения активной цели,
  отклонения дубликата и удалённой цели; `PublishFlowTest.activeTargetIsUsedAndRemovedTargetIsUnavailable`.
- **2.4** ✅ `ApiUrlAndRedactorTest` (6) + `PublishFlowTest.secretIsRedactedFromApiErrorMessageShownToUser` /
  `successfulFlowLeavesNoSecretInPreferencesOrMessages`; `InfostartApiClientTest.serverMessageEchoingSecretIsRedacted`:
  секрет не попадает в сообщение/итог/`PublishOutcome.getApiResult()`/preferences.

## Группа 3. Проект, версия и `.cfe`

- **3.1** ✅/⚠️ `ExtensionProjectService.read`: проверка nature `com._1c.g5.v8.dt.core.V8ExtensionNature`,
  `ServiceAccess.get(IV8ProjectManager.class)` → `IExtensionProject.getConfiguration()` →
  `Configuration.getVersion()`/`getName()`; пустая версия/недоступная модель → `ExtensionProjectException` с
  сообщением о версии. `ExtensionProjectInfoTest` (5). В реальном файле
  `D:\edt_project_ut\УТ11.RSV_OzonКонтент\src\Configuration\Configuration.mdo` (только чтение) есть
  `<name>RSV_Маркетплейсы</name>` и `<version>1.0.13.0</version>`, `.project` содержит
  `com._1c.g5.v8.dt.core.V8ExtensionNature`. **Живой вызов `Configuration.getVersion()` на модели этого
  проекта в EDT не выполнялся** (нет GUI-сессии/workspace) — код использует ровно этот API; компиляция против
  `com._1c.g5.v8.dt.metadata 19.0.0` подтверждена. Исходники проекта не изменялись.
- **3.2** ✅ `CfeFileValidatorTest` (9): валидный, отсутствующий, пустой, не `.cfe`, каталог, путь-строка/`null`,
  контрольный SHA-256 (`abc` → `ba7816bf…0015ad`), различие SHA, регистр `.CFE`, lastModified.
- **3.3** ✅ `PublishFlowTest.successfulPathPostsSelectedFileOnceAndStoresVersion`: выбранный путь передан в шлюз
  ровно один раз, SHA-256 и содержимое `.cfe` не изменились, снимок файлов проекта до/после совпал; в коде нет
  вызовов сборки/экспорта в пути публикации (кнопка «Опубликовать» только отправляет выбранный файл),
  в зависимостях нет `edt.cf_builder`. Сборка .cfe теперь есть отдельно — по явной кнопке в диалоге (см. ниже).
- **3.4** ✅ (изначально было только предупреждение; ужесточено после ручной проверки — см. ниже).
  `PublishFlowTest.staleCfeBlocksPublicationUntilRebuiltAfterSources`: `.cfe` старше самого свежего
  исходника → `staleCfeWarning` не пуст и содержит «старше», `ready=false`, publish → `BLOCKED`,
  обращений к API 0; `.cfe` новее → предупреждения нет, публикация разрешена. Каталог `docs`
  исключён из отпечатка и проверки свежести (документация не является исходниками/метаданными).
  `PublishFlowTest.oldVersionInCfeFileNameBlocksPublicationEvenIfFileIsFreshByMtime`: имя
  `RSV_Маркетплейсы_1.0.9.0.cfe` при версии проекта 1.0.13.0 → блокировка с обоими номерами в
  сообщении, API не вызывается; `currentVersionInCfeFileNameIsAccepted` и
  `versionFromCfeFileNameIsExtractedOnlyForVersionLikeNames` — совпадающая версия принимается,
  имя без версии не проверяется по версии.

## Группа 4. YAxUnit-гейт

- **4.1** ✅ (после переработки по итогам живой проверки) В edt-test-runner **25.1.0** объявленный
  extension point `ru.biatech.edt.junit.testRunListeners` (`TestRunListener`) нигде не вызывается
  (`Core.getNewTestRunListeners()` только собирает слушателей; вызовов `sessionFinished` и т. п.
  нет) — первая версия `EdtTestRunListener` поэтому не получала событий (в workspace preferences
  не появилась запись о прогоне). Реализован `SessionBridge` (fragment): `ISessionListener.sessionAdded(Session)`
  из `SessionsManager` даёт завершённую сессию с деревом результатов; `LifecycleListener` из
  `LifecycleMonitor` даёт `START/FINISHED/FINISHED_WITH_ERROR/CANCELED` (отмена/ошибка без отчёта
  закрывают гейт); запись только для запусков, начатых в этом workbench (импорт старых отчётов
  гейт не открывает). Подписка ставится при старте workbench: `org.eclipse.ui.startup`
  (`InfostartStartup`) → `JUnitBridgeInstaller` → `JUnitIntegration.install()` через загрузчик
  fragment'а; при отсутствии раннера/моста `EclipseRunnerAvailability` = false (гейт закрыт).
  `SessionBridgeTest` (14) — успех/провал/ошибка/ноль/все пропущены, `CANCELED` → терминация,
  `FINISHED_WITH_ERROR` без сессии, `FINISHED` без отчёта, игнор сессии без `START`, повторное
  событие `FINISHED` не затирает счётчики, имя конфигурации из `Session.getLaunch()`
  (в 25.1.0 `ITestRunSession.getName()` возвращает «Test session»), смена исходников. Без
  тест-раннера ядро не падает и гейт закрыт (`TestGateServiceTest.missingTestRunnerClosesGateEvenAfterSuccessfulRun`,
  `-Pcore-only`, smoke-тест).
- **4.2** ✅ `SessionResultAnalyzerTest` (9) + `TestGateServiceTest` (22): дерево `ITestCaseElement`/`ITestElementContainer`,
  все `TestResult` (OK/FAILURE/ERROR/SKIPPED/UNDEFINED), пустые/вложенные/нулевые дети, session-level FAILURE/ERROR;
  успех только при completed && !terminated && failures==0 && errors==0 && passed>0;
  отмена/ошибка (`CANCELED`, `FINISHED_WITH_ERROR`) всегда закрывает (`recordTerminated`/неуспешная
  запись перезаписывают последний результат); повторное событие `FINISHED` после записи сессии
  счётчики не затирает.
- **4.3** ✅ `SourceFingerprintTest` (8): SHA-256 по содержимому/относительным путям/размеру, стабильность,
  независимость от порядка, изменение/переименование/изменение метаданных меняет отпечаток; исключения —
  `.project`, `.classpath`, `.settings`, `.git`, `bin`, `target`, `build`, `out`, `output`, `*.cfe`; тест «успешный
  прогон → изменить файл» закрывает гейт (`SOURCES_CHANGED`), без изменения — открыт.
- **4.4** ✅ `TestRunRepository`/`TestRunRecorder`/`TestGateService`: хранение последнего результата по проекту и
  имени конфигурации в workspace preferences; неизменность при повторе оценки; чтение после «перезапуска»
  (`stateIsReReadAfterRestart`); разные конфигурации изолированы; повреждённый JSON не роняет; перезапись только
  нужной пары; отсутствие записи → `NO_RUN`.
- **4.5** ✅ тексты и статусы всех причин: `LAUNCH_CONFIG_NOT_SET`, `RUNNER_MISSING`, `NO_RUN`, `RUN_TERMINATED`,
  `RUN_INCOMPLETE`, `TESTS_FAILED`, `NO_EXECUTED_TESTS`, `SOURCES_CHANGED`, `FINGERPRINT_ERROR`, `OPEN` — покрыты
  тестами и выводятся в `PublishPreparation.blockers`/диалоге (Label «Статус YAxUnit», цвет). Визуальная
  проверка диалога в EDT не выполнялась.

## Группа 5. Публикация и API

- **5.1** ✅ `InfostartApiClientTest` (14) против локального `com.sun.net.httpserver.HttpServer`: метод POST,
  `Content-Type: multipart/form-data; boundary=…`, часть `file` (имя + байты), поле `v`, не-ASCII имя (RFC 5987
  `filename*`); production-клиент отклоняет http без отправки; таймаут-параметр, коннект, отсутствие повтора
  (`requestCount==1` после 500/200-SUCCESS=false/таймаута); экранирование имени; дефолтный таймаут 120 с.
- **5.2** ✅ `PublishResult`/разбор: `SUCCESS:true` только булево true; `"true"`, `1`, `success:true`, `null`,
  отсутствие → ошибка; HTTP≥300 (даже с `SUCCESS:true`); не-JSON; JSON-массив/пустро/`null`; сетевая ошибка;
  `HttpTimeoutException` → понятное сообщение; серверный текст с секретом → редакция.
- **5.3** ✅ `PublishPreparation` (поля проекта/расширения/версии/цели/файла/размера/SHA/имени конфигурации/гейта,
  `ready`, `blockers`, `staleCfeWarning`, `repeatVersion`, `apiUrlMasked`); `PublishDialog` показывает их и
  включает кнопку «Опубликовать» только при `preparation.ready`; при закрытом гейте/невалидном файле кнопка
  выключена и видны причины; отмена закрывает диалог без вызова API (логика `PublishCommand` проверена тестом).
  ⚠️ Визуальный UI-тест/скриншот диалога не выполнялся (сессия Windows заблокирована). Состояние «кнопка
  доступна/недоступна» эквивалентно `ready` и покрыто `PublishFlowTest` (ready=true только при открытом гейте и
  валидном файле).
- **5.4** ✅ `PublishFlowTest.repeatVersionRequiresSeparateConfirmation`, `newVersionDoesNotRequireRepeatConfirmation`,
  `directPublishWithoutRepeatConfirmationDoesNotSend`, `failureAfterEarlierSuccessKeepsPreviousLastVersion`,
  `serverErrorShowsFailureAndDoesNotStoreVersion`: отдельное подтверждение повтора; новая версия — без него; при
  ошибке/отмене lastPublished не меняется; время/версия сохраняются только при истинном SUCCESS.
- **5.5** ✅ `PublishFlowTest` (19) с mock API (`PublicationGateway`): успешный путь (один POST, версия,
  lastPublished), отмена на первом/повторном подтверждении, закрытый гейт (нет прогона/раннера/устаревшие
  исходники), нет цели/API-ссылки, неверный файл (удалён/не `.cfe`), ошибка сервера/`SUCCESS=false`, повтор
  версии, смена активной цели/удаление цели, предупреждение о старом `.cfe`.
- **5.6** ✅ в `PublishFlowTest` проверяется: нет секрета в сообщениях/итоге/preferences; снимок файлов проекта
  (все файлы + SHA-256) до/после успешной публикации совпадает; `.cfe` не изменён; в коде нет записи в проект.

## Группа 6. Документация и поставка

- **6.1** ✅ `README.md`: prerequisites (EDT 2026.1.3/JDK 17/Maven/edt-test-runner 25.1.0), сборка, установка
  update site, настройка цели/API-ссылки/пути/конфигурации YAxUnit, порядок «тесты → сборка `.cfe` → публикация»,
  ограничения (Vanessa, текст публикации, ротация хеша). Проверка «по инструкции с нуля установить feature и
  увидеть команду»: установка feature через p2 в копию EDT подтверждена (см. выше), визуальное «увидеть команду»
  не проверено из-за блокировки Windows-сессии.
- **6.2** ✅ `LICENSE`/`LICENSE.txt` (EPL-2.0, полный текст), `NOTICE`/`NOTICE.txt`, `licenses/Apache-2.0.txt`,
  `licenses/edt-test-runner-LICENSE.txt`; проверено `jar tf` для feature jar и core jar: `LICENSE.txt`, `NOTICE.txt`
  внутри; в `NOTICE` — атрибуция EPL-2.0/Apache-2.0/Gson/edt-test-runner.
- **6.3** ✅/⚠️ update site собран Tycho (`eclipse-repository`); установка через p2 director в копию EDT 2026.1.3
  прошла (`Operation completed in 9126 ms`), удаление — `Operation completed in 3649 ms`. Мастер GUI «Справка →
  Установить новое ПО» не нажимался (сессия заблокирована) — используется тот же p2-движок, но это не заменяет
  визуальную приёмку.
- **6.4** ✅ README явно ограничивает API: обновляется только прикреплённый файл и версия `v`; заголовок, текст,
  анонс, ключевые слова, состав файлов не меняются; строки также в диалоге подтверждения и NOTICE.

## Группа 7. Интеграционная приёмка (не выполнена в полном объёме)

- **7.1** ❌ Не выполнено: реальная публикация на тестовую публикацию Инфостарта и живой прогон YAxUnit в 1С-базе
  не выполнялись. Причины: секретная тестовая API-ссылка не предоставлена (намеренно не входит в handoff/репозиторий);
  Windows-сессия заблокирована (нет GUI-доступа к EDT); не выполнялся YAxUnit-прогон на тестовом extension-проекте.
  Подготовлено: копия EDT 2026.1.3 с установленным edt-test-runner 25.01 и обеими feature (см. группу 6).
- **7.2** ❌/⚠️ Негативные сценарии покрыты автоматическими тестами (см. группы 4–5) с mock API/тестовой сессией, но
  не проверены в живой EDT.
- **7.3** ⚠️ Удаление feature из копии EDT через p2 прошло: bundle записи исчезли из `bundles.info`; исходники
  `УТ11.RSV_OzonКонтент` и база/Synchrozon не изменялись (к проекту не было обращений на запись; только чтение
  `Configuration.mdo`/`.project`). Проверка «команда исчезла» визуально не выполнялась.
- **7.4** ⚠️ В README и диалоге/свойствах есть явное пояснение, что Vanessa Automation не входит в автоматический
  гейт; автоматические тесты подтверждают, что гейт зависит только от YAxUnit-сессии и отпечатка. Живая проверка
  «зелёный YAxUnit без Vanessa → публикация возможна» не выполнялась.

## Ограничения проверок

- Визуальная часть UI (контекстное меню, диалог, страница свойств) не проверялась на экране: `cua.getCapabilities()`
  вернул `sessionLocked: true`, `listApps()` — `SESSION_LOCKED`. По инструкции computer-use UI-действия остановлены.
- Реальная API-ссылка и секретный тестовый стенд недоступны, поэтому все сетевые проверки — только локальный HTTP
  mock/`HttpServer`; HTTPS-политика покрыта тестом отклонения http и кодом (`ApiUrl.parse`, проверка схемы в клиенте).
- Временные артефакты проверки (копия EDT ~5 ГБ, probe, исходники edt-test-runner для изучения API, скачанный
  релиз, логи) лежат в `D:\dev\.tools\`, исключены из git и не являются поставкой.

## Ручная приёмка в боевой EDT (выявлено и исправлено по ходу)

- Первый запуск диалога публикации в боевой EDT выявил NPE: `PublishDialog.refresh()` вызывал `getDialogArea().layout()`,
  когда `TitleAreaDialog` ещё не установил `dialogArea`. Исправлено в коммите `34cad08` (сохраняется собственный
  `contentArea`, layout только при не-null/не-disposed). Сборка `1.0.0.202612192110` открыла диалог успешно.
- При нажатии «Настройки…» из диалога выявлен NPE уже в Eclipse:
  `LegacyResourceSupport.isResourceMappingType(null)` из `RegistryPageContributor.getAdaptedElement` —
  у страницы свойств было `adaptable="true"` без `objectClass`. Исправлено: добавлен
  `objectClass="org.eclipse.core.resources.IProject"`; получение проекта в `ProjectSettingsPage` устойчиво
  и к прямому `IProject`, и к `getAdapter(IProject.class)`. Smoke-тест проверяет наличие `objectClass`.
  Сборка `1.0.0.202612192128`, 122 теста — BUILD SUCCESS.
- Первый реальный YAxUnit-прогон в боевой EDT: отчёт был сформирован и импортирован
  test-раннером (в `SessionsManager.appendSession`), но собственный NPE раннера 25.1.0 в
  `ReportSettings.restoreLayoutState` (`memento` is null) не дал показать представление
  результатов; при этом наша запись результата не появилась. Анализ исходников раннера показал,
  что extension point `testRunListeners` в 25.1.0 не вызывается. Интеграция переведена на
  `ISessionListener`/`LifecycleListener` + `org.eclipse.ui.startup` (см. 4.1), сборка после
  переработки — 126 тестов BUILD SUCCESS. Нужен ещё один реальный прогон после обновления feature.
- Проверка UI после этих исправлений выполняется владельцем в боевой EDT; результаты дополняются по мере поступления.


### Продолжение ручной приёмки (20.12.2026)

- Обновление через тот же путь zip (`…site-1.0.0.zip`) в боевой EDT упало на фазе Collect
  (`No repository found containing … 1.0.0.202612192152`): p2 держал закешированные артефакты
  старого архива по тому же URI. После неудачного обновления feature снялись. Обход: выдавать
  update site zip с уникальным именем на каждую сборку (`dist/…-<qualifier>.zip`).
- После установки `1.0.0.202612192152` YAxUnit-прогон в боевой EDT прошёл зелёным (22/22), но
  наш гейт показывал RUNNER_MISSING и записи о прогоне в preferences не было. Причина:
  `JUnitBridgeInstaller` вызывал `integration.loadClass(JUnitIntegration)` для fragment'а;
  Equinox `EquinoxBundle.loadClass` для fragment'а всегда бросает
  `ClassNotFoundException: Can not load a class from a fragment bundle` (проверено javap
  `org.eclipse.osgi 3.18`), исключение молча глоталось. Исправлено: класс моста грузится
  загрузчиком хоста `ru.biatech.edt.junit.loadClass(...)`; добавлена диагностическая запись в
  `.metadata/.log` при успехе/ошибке и ленивая повторная попытка из
  `EclipseRunnerAvailability.isAvailable()`. Сборка `1.0.0.202612192221`, 127 тестов BUILD SUCCESS.
- Замечание о том, что `.cfe` старше исходников (в диалоге), — не ошибка: после сборки `.cfe`
  (19.12.2026 00:42) изменён `docs/статья_infostart_обновление_контента_ozon.md` (19.12.2026 01:15),
  входящий в отпечаток. Это только предупреждение (advisory) и не блокирует публикацию.

### Ужесточение проверки выбранного .cfe (20.12.2026)

- Владелец успешно опубликовал файл, затем специально выбрал старый `RSV_Маркетплейсы_1.0.9.0.cfe`:
  гейт остался зелёным (он проверяет исходники проекта, а не выбранный файл), версия в диалоге
  показывалась 1.0.13.0 (из `Configuration.mdo`), и плагин лишь показывал жёлтое предупреждение о
  свежести. Это позволяло отправить старый файл под текущей версией после подтверждения повтора.
- Исправлено: (1) `.cfe` старше последних исходников/метаданных теперь **блокирует** публикацию
  (`blockers`), а не только предупреждает; (2) если в имени файла есть версия (2–4 компоненты
  через точку) и она не равна версии проекта, публикация блокируется с сообщением, где указаны
  обе версии — до любого обращения к API; (3) каталог `docs` исключён из состава исходников и
  проверки свежести. Сборка `1.0.0.202612192241`, **97 + 23 + 10 = 130 тестов**, BUILD SUCCESS.
  Это изменение поведения относительно первоначальной задачи 3.4 (где требовалось только
  предупреждение) — более строгая защита от публикации неподходящего артефакта.

### Автоматизация сборки и тестирования из диалога (запрос владельца, 20.12.2026)

- Владелец попросил добавить сборку .cfe и тестирование прямо из формы публикации. Это расширение
  первоначального объёма (раньше сборка была non-goal). Реализовано:
  - `CfeProjectBuilder` (ядро): экспорт .cfe штатным API EDT — `IThickClientLauncher.exportCfFromInfobase`
    для толстого клиента 1С (как в `edt.cf_builder`). Перед экспортом: проверяет расширение `.cfe`,
    находит родительский проект, привязанную к нему файловую/клиент-серверную ИБ
    (`IInfobaseAssociationManager`), проверяет `InfobaseEqualityState.EQUAL`
    (`IInfobaseSynchronizationManager`), находит версию платформы и толстый клиент
    (`IRuntimeVersionSupport`, `IResolvableRuntimeInstallationManager`, `IRuntimeComponentManager`),
    получает параметры доступа (`IInfobaseAccessManager`), вызывает экспорт расширения по имени
    `Configuration.getName()`. Работает в фоновом `Job`, по успеху обновляет путь .cfe в настройках.
  - `YaxUnitLauncher` (ядро): находит сохранённую launch-конфигурацию типа `ru.biatech.edt.junit.*`
    по имени из настроек и вызывает `ILaunchConfiguration.launch("run", monitor)` — тот же механизм,
    что у штатного Run (EDT обновляет ИБ из проекта, test-runner запускает тесты, наш fragment получает
    сессию). Диалог опрашивает `TestRunRepository` (новый `finishedAtEpochMillis`), после успеха
    обновляет статус; при ошибке/отмене показывает причину; таймаут 20 минут; повторные нажатия заблокированы.
  - В `PublishDialog` добавлены кнопки: «Прогнать YAxUnit», «Собрать .cfe» (доступна только при
    открытом гейте) и «Собрать .cfe и проверить» (прогон → экспорт из синхронизированной ИБ → выбрать файл).
    Имя по умолчанию — `<Расширение>_<версия>.cfe` (`CfeProjectBuilder.suggestedFileName`).
  - В манифест ядра добавлены зависимости EDT: `org.eclipse.debug.core`, `org.eclipse.core.jobs`,
    `com._1c.g5.v8.dt.platform`, `.platform.services.core`, `.platform.services.model`.
- Тесты: `CfeProjectBuilderTest` (3) — имя файла/санитизация, отказ без проекта/пути/расширения .cfe.
  Сборка `1.0.0.202612192302`: **100 + 23 + 10 = 133 теста**, BUILD SUCCESS. Живой экспорт .cfe и
  запуск YAxUnit из диалога требуют проверки в боевой EDT (в unit-тестах нет workbench/ИБ/1С).
- Ожидаемые предусловия живой проверки: проект расширения открыт, к родительскому проекту `УТ11`
  привязана ИБ `УТ`, после YAxUnit-запуска её состояние равно `EQUAL`; установлен толстый клиент 1С
  версии проекта. Если состояние ИБ не EQUAL, сборка сообщает об этом и просит сначала выполнить YAxUnit.

### Удалена дублирующая команда «Настройки Infostart Publisher…» (20.12.2026)

- Решение владельца: отдельная команда контекстного меню не нужна, потому что те же настройки открываются
  кнопкой «Настройки…» в диалоге публикации. Удалены command/handler/menuContribution
  `ru.rsv.edt.infostart.publisher.settings` и класс `ProjectSettingsHandler`.
- Страница свойств `Properties → Infostart Publisher` (`ProjectSettingsPage`) и кнопка «Настройки…»
  в диалоге сохранены. Smoke-тест `BundlesSmokeTest.propertyPageRegisteredAndSeparateSettingsCommandRemoved`
  проверяет отсутствие удалённых command/handler/menuContribution и наличие страницы свойств.
- Следующая сборка должна иметь новый qualifier и отдельный zip (запускается этой же командой).

### Итоговая приёмка (20.12.2026)

- Владелец сообщил: «приемка прошла». Подтверждены живая установка в боевой EDT 2026.1.3, зелёный
  YAxUnit-гейт, публикация на тестовую публикацию Инфостарта, негативные проверки (устаревший .cfe
  и чужая версия в имени файла блокируют отправку до API) и работа кнопок сборки/тестирования из
  диалога. Принятая сборка — `1.0.0.202612192324` (zip `ru.rsv.edt.infostart.publisher.site-1.0.0-202612192324.zip`).
  Задачи 7.1–7.4 в `openspec/changes/add-edt-infostart-publisher/tasks.md` отмечены выполненными.
- Vanessa Automation в автоматический гейт не входит; для её включения потребуется отдельный
  источник результатов/конфигурация запуска (обсуждено с владельцем).
