# Charon: ревью и план развития

Дата: 29.12.2026 · Основа: коммит `d0bae82` (main)

## Кратко

Сейчас Charon — рабочий прототип MCP-сервера: протокол на JSON-RPC, файловые инструменты, промпты в YAML,
три режима безопасности. Для проекта, который должен показывать архитектурный уровень, ему не хватает трёх вещей:

1. **Расширяемости.** Добавить инструмент — значит править центральный список в `ToolSchemaService`, отдельно писать
   JSON Schema и реализовать интерфейс с именем `FileTool`. Ресурсы и промпты жёстко завязаны на файловую систему.
2. **Полноты протокола.** Реализовано около трети спецификации, а часть реализованного ей не соответствует:
   формат промптов, ошибки инструментов, сессии. При этом 28 июля 2026 вышла ревизия MCP 2026-07-28 без сессий и без
   `initialize`. Её уже поддерживают официальные SDK и Claude.
3. **Безопасности песочницы.** Проверка на работающем сервере показала, что через символическую ссылку читается файл
   вне песочницы, а белый список расширений не применяется вовсе.

Целевая картина — модульный MCP-движок на Spring: ядро задаёт стандартные интерфейсы (SPI), каждая возможность
(файлы, база данных, почта) — отдельный модуль. Модуль подключается добавлением зависимости и регистрируется через
IoC без правок ядра. Протокол покрыт полностью в двух ревизиях (2025-11-25 и 2026-07-28), контракт описан в OpenAPI,
тесты на трёх уровнях: unit, Cucumber, E2E с настоящими клиентами MCP.

**Статус:** этап 0 — ветка `fix/stage-0-security`; этап 1 — ветка `feat/stage-1-platform`. Отличие от плана в
этапе 1: модули `api` и `core` появятся вместе с SPI на этапе 2, пустые модули заранее не создаются.

Этап 2 разбит на три PR:

1. **SPI и ядро** (готово): модули `charon-mcp-api` и `charon-mcp-core`, реестры, обработчики методов, схемы из
   Java-типов, модель ошибок, пагинация, промпты по спецификации; сервер переведён на SPI.
2. **Протокол и транспорт** (готово): сессии и `DELETE`, `MCP-Protocol-Version`, SSE, progress/cancel, completion, logging,
   `list_changed`; модуль `charon-mcp-transport-http`; Cucumber `features/protocol`.
3. **Безопасность и сборка** (готово): конвейер перехватчиков, scopes на инструменты, постоянный ключ JWT, модули `security`,
   `autoconfigure`/`starter`; E2E с MCP Java SDK и Inspector.

Отличия от раздела 2.3 в первом PR: описания полей задаёт `@JsonPropertyDescription` (в `api` нет зависимости от
Swagger); `requiredScopes` добавлены в третьем PR. Во втором PR не
сделано возобновление потоков по `Last-Event-ID` (в спецификации — MAY); подписки на ресурсы и их `list_changed`
появятся на этапе 3 вместе с `WatchService`.

Отличия в третьем PR: наблюдаемость и аудит стоят в конвейере до проверки scopes, чтобы были видны и отклонённые
вызовы; проверка аргументов и результата — внутренний шаг `ToolInvoker`. Подтверждения придут на этапе 5, трассировка
через `traceparent` в `_meta` пока не сделана. `charon-e2e` запускает готовый jar отдельным процессом; контейнер и
Testcontainers появятся вместе с Docker-образом на этапе 7.

Этап 3 (готов): первым PR закрыт `/actuator` (отдельный порт на `127.0.0.1`), вторым добавлен модуль `charon-capability-fs`.
Отличия от раздела 3: тип файла определяется по расширению, а текст или `blob` — по содержимому; промпты
`fs.summarize_file` и `fs.first_lines` остались в `docs/prompts`, их загружает сервер; подтверждение для `fs.delete`
придёт на этапе 5. Настройки промптов переименованы: `mcp.sandbox.prompts` → `mcp.prompts`.

Этап 4 разбит на два PR:

1. **Доступ и защита** (готово): модуль `charon-capability-db`, проверка запросов, маскирование, демо-база, шаги
   обогащения 1 (структура) и 3 (YAML); инструменты `db.list_schemas`, `db.list_tables`, `db.describe_table`, `db.query`,
   `db.explain`, `db.sample_rows`.
2. **Обогащение** (готово): шаги 2, 4 и 5 — статистика, связи, примеры, `db.search_catalog`, ресурсы `db://`, промпты, E2E.

Отличия от раздела 4: персональные данные маскируются не в результате, а до выполнения запроса (таблица заменяется
подзапросом), иначе их можно вынести через выражение или псевдоним; `db.execute` появится вместе с подтверждениями на
этапе 5; без Docker тесты на PostgreSQL пропускаются. Каталог обновляется при изменении структуры базы и раз в час.
Шаг 6 (черновики описаний от LLM) в плане отмечен «по желанию» и не сделан.

Этап 5 разбит на три PR:

1. **Протокол 2026-07-28** (готово): `server/discover`, запросы без сессий, `_meta`, проверка заголовков `Mcp-Method` и
   `Mcp-Name`, `resultType`, `ttlMs`/`cacheScope`, `subscriptions/listen`, отмена через закрытие соединения; проверка по
   `schema.json` 2026-07-28 и E2E с новым клиентом MCP Java SDK.
2. **Подтверждения** (готово): MRTR и `elicitation/create` для опасных инструментов (`mcp.tools.approval`), `db.execute` с
   отдельной ролью и scope `db:write`. `requestState` — случайный одноразовый ключ к записи в памяти сервера, а не
   подписанные данные: одноразовость всё равно требует памяти на сервере.
3. **Авторизация** (готово): `iss` (RFC 9207), Client ID Metadata Documents для доверенных хостов
   (`mcp.auth.oauth.trusted-client-hosts`, по умолчанию пусто), своя страница согласия.

Отличия от раздела 2.4: отдельного интерфейса `ProtocolProfile` нет, различия держат `Era`, `ModernRequests` и
`McpDispatcher`. `cacheScope` всегда `private`.

План — восемь этапов. Этап 0 (уязвимости) стоит сделать сразу на текущем коде, остальные — по порядку.

---

## 1. Ревью текущего состояния

### 1.1 Что сделано хорошо

- Протокол написан без SDK: это и было целью, и хорошая база для разговора на собеседовании.
- Песочница проверяет абсолютные пути и `..`, запись атомарная (временный файл и `ATOMIC_MOVE`).
- Политика инструментов (allow/deny) и уровни риска уже заложены, хоть и не используются до конца.
- Аргументы промптов проверяются по JSON Schema (networknt), шаблоны отрисовываются, есть тесты на граничные случаи.
- Собственный OAuth-сервер с PKCE и discovery; ключи API сравниваются за постоянное время.
- Наблюдаемость с первого дня: Micrometer, OpenTelemetry, JSON-логи.
- 38 тестов, включая BDD-сценарии на Cucumber и регрессионный тест безопасности.

### 1.2 Критические проблемы (безопасность)

Все пункты проверены на запущенном сервере, кроме последнего, исправленного в `d0bae82`.

| # | Проблема | Проверка | Где |
|---|---|---|---|
| S1 | **Выход из песочницы через символическую ссылку.** `normalize()` не раскрывает ссылки: `data/sandbox/link → /tmp/outside` позволяет прочитать `link/secret.txt`. | `tools/call fs.read_file {"path":"link/secret.txt"}` вернул содержимое внешнего файла | `SandboxPathResolver` |
| S2 | **Белый список расширений не применяется.** `allowed-extensions` читается в настройки, но нигде не проверяется. | `fs.create_file {"path":"x.exe"}` создал файл | `SandboxServiceImpl` |
| S3 | **Утечка внутренних данных в ошибках.** В ответ клиенту уходит абсолютный путь сервера и текст исключения. | `fs.read_file {"path":"nope.txt"}` вернул `Path is not a file: /home/.../data/sandbox/nope.txt` | `McpRpcController`, `SandboxServiceImpl` |
| S4 | **Содержимое файлов и тела запросов в логах на уровне INFO.** Логируются полные JSON-RPC-запросы и ответы с прочитанными данными. | содержимое файлов найдено в логе | `McpRpcController` |
| S5 | Ключ подписи JWT создаётся в памяти при старте, издатель жёстко `http://localhost:8080`. | код | `AuthorizationServerConfig` |
| S6 | Аргументы инструментов не проверяются по схеме: лишние поля и неверные типы проходят дальше. | `{"path":123,"bogus":true}` принят | `ToolInvokeService` |
| — | Режимы `api-key` и `oauth` не защищали `/mcp` — **исправлено** в `d0bae82`, есть регрессионный тест. | | |

### 1.3 Соответствие протоколу MCP

Сервер объявляет `protocolVersion: 2025-11-25`, поэтому проверка ниже идёт по этой ревизии.

| Возможность | Состояние | Замечание |
|---|---|---|
| `initialize` | частично | Версия не согласуется (всегда 2025-11-25), `capabilities` без `listChanged`/`subscribe`, нет `instructions`. |
| Сессии (`Mcp-Session-Id`) | не по спецификации | Id создаётся заново на каждый запрос и нигде не хранится; неизвестная сессия не даёт 404. |
| Заголовок `MCP-Protocol-Version` | нет | Не проверяется: запрос с версией `1999-01-01` прошёл. |
| `ping` | есть | |
| `tools/list` | частично | Нет `title`, `annotations` (`readOnlyHint`, `destructiveHint`…), `outputSchema`, `icons`, пагинации. Метка `readOnly` нестандартная, у `fs.read_file` она ещё и неверная (`false`). |
| `tools/call` | частично | Ошибки инструмента приходят как ошибка JSON-RPC (`-32000`), а должны — как результат с `isError: true`. Нет `structuredContent`, всё превращается в текст. |
| `resources/list` | частично | Нестандартный параметр `path`, нет курсора; `mimeType` всегда `text/plain`. |
| `resources/read` | частично | Двоичные файлы (PDF в списке разрешённых) не отдаются как `blob`; домен `db` отвечает строкой `STUB`. |
| `resources/templates/list` | есть | Шаблоны берутся из конфигурации, а не от модулей. |
| `resources/subscribe`, уведомления об изменениях | нет | |
| `prompts/list` | не по спецификации | Отдаёт `inputSchema`, а спецификация требует `arguments: [{name, description, required}]`. |
| `prompts/get` | не по спецификации | Роль `system` (в MCP только `user`/`assistant`), `content` — строка вместо объекта `{type:"text", text}`. |
| `completion/complete` | нет | `Method not found`. |
| `logging/setLevel`, `notifications/message` | нет | |
| Прогресс, отмена (`notifications/progress`, `notifications/cancelled`) | нет | |
| Пагинация (`cursor`/`nextCursor`) | нет | |
| Ошибки JSON-RPC | частично | Неверный JSON даёт HTTP 400 от Spring вместо `-32700`; для неверных параметров используется `-32000`, а не `-32602`. |
| `GET /mcp` (SSE) | заглушка | Одно событие `ready`, поток не закрывается; `ScheduledExecutorService` создаётся, но не используется. |
| Авторизация (OAuth 2.1, RFC 9728) | есть | Нет индикаторов ресурса (RFC 8707), нет scopes на инструменты. |

**Новая ревизия 2026-07-28** меняет основы ([changelog](https://modelcontextprotocol.io/specification/2026-07-28/changelog)):
протокол становится stateless, `initialize` и `Mcp-Session-Id` уходят, версия и возможности клиента приходят в `_meta`
каждого запроса. Появляется обязательный `server/discover`. `subscriptions/listen` заменяет GET-поток и подписки,
шаблон Multi Round-Trip Requests (`resultType: "input_required"`) заменяет запросы сервера к клиенту, списки получают
`ttlMs`/`cacheScope`, а POST — заголовки `Mcp-Method`/`Mcp-Name`. `ping` и `logging/setLevel` удалены, Roots,
Sampling и Logging объявлены устаревшими. Официальный Java SDK поддерживает обе ревизии, Spring AI 2.1 тоже. Для
Spring-движка stateless-модель даже проще: любой запрос обслуживается любым экземпляром.

### 1.4 Архитектура и расширяемость

| # | Проблема | Почему важно |
|---|---|---|
| A1 | Интерфейс инструмента называется `FileTool`, `execute` возвращает `Object`, входы — изменяемые POJO. | Инструмент для БД или почты формально «файловый»; нет типизированного результата. |
| A2 | `ToolSchemaService` держит жёсткий список имён инструментов; схема лежит отдельным JSON и читается с диска при каждом вызове. | Новый инструмент требует правки ядра — противоречит цели «модуль подключается сам». Схема и класс входа могут разойтись. |
| A3 | `McpRpcController` — 300 строк со `switch` по методам, логированием, разбором параметров и сборкой ответов. | Новый метод протокола — правка контроллера; не тестируется отдельно от HTTP. |
| A4 | Ресурсы: `enum Domain { FS, DB, OTHER }` и `switch` в контроллере, два разных нормализатора URI. | Новый источник ресурсов — правка ядра. |
| A5 | `PromptParamResolver` знает только `path`/`uri`/`listPath` и читает файлы. | Промпты для БД или почты не смогут подтягивать свои данные. |
| A6 | Инструменты зависят от `SandboxServiceImpl`, а не от интерфейса `SandboxService`. | Тяжело подменять в тестах, нарушена инверсия зависимостей. |
| A7 | Исключения общие (`IllegalArgumentException`, `RuntimeException`, `SecurityException`), `ResourceService` глотает `IOException` (`printStackTrace`, `return null`). | Нельзя корректно сопоставить ошибку с кодом MCP. |
| A8 | Мёртвый код: `McpController` (REST, отключён), старая цепочка в `SecurityConfig`, `CapabilityService`, `SchemaService`, `ToolPolicyService` без учёта риска, `@Deprecated` валидатор в `PromptService`. | Шум; путаница при чтении. |
| A9 | Логирование тела запроса читает уже прочитанный поток (`getInputStream()` после `@RequestBody`) — тело всегда пустое. | Логирование не работает так, как задумано. |
| A10 | Пакет `de.ibikus.mcpserver`, имя артефакта `mcp-server`. | Не отражает имя проекта; у Hephaestus принята схема `de.ibikus.appa.<проект>`. |

### 1.5 Тесты

- 38 тестов, больше половины — на промпты. Протокол (контроллер, коды ошибок, форматы ответов) не покрыт вообще.
- Cucumber проверяет сервисы, а не поведение сервера через протокол.
- Нет E2E с настоящим клиентом MCP, нет проверки ответов по официальной схеме MCP, нет замера покрытия, нет CI.

### 1.6 Сборка и платформа

- Java 17 и Spring Boot 3.3.5 — эта линия Boot давно вне бесплатной поддержки. У Hephaestus Java 25 и Spring Boot 4.
- Версии JUnit, Cucumber и nimbus-jose-jwt закреплены вручную поверх BOM Spring Boot; networknt 1.0.77 сильно устарел.
- Нет GitHub Actions, нет Docker-образа.

---

## 2. Целевая архитектура

### 2.1 Принципы

1. **Ядро не знает о возможностях.** Файлы, БД и почта — модули, которые реализуют интерфейсы ядра. Подключить
   модуль = добавить зависимость; выключить = свойство `charon.capabilities.<name>.enabled=false`.
2. **Одна точка правды.** Схема входа и выхода инструмента выводится из Java-типа (record + Jakarta Validation),
   ручная схема — только как переопределение.
3. **Протокол отдельно от транспорта и от версии.** Логика методов одна, различия ревизий 2025-11-25 и 2026-07-28 —
   в профилях протокола.
4. **Безопасность по умолчанию.** Всё, что пишет или удаляет, выключено или требует подтверждения; запросы к БД —
   только чтение; данные пользователя не попадают в логи.
5. **Проверяемость.** Каждый ответ сервера проверяется по официальной JSON Schema MCP соответствующей ревизии.

### 2.2 Модули Maven

Пакеты — `de.ibikus.appa.charon.*`, по образцу Hephaestus.

| Модуль | Ответственность | Зависит от |
|---|---|---|
| `charon-mcp-api` | SPI: `McpTool`, `ResourceProvider`, `ResourceTemplateProvider`, `PromptProvider`, `ArgumentResolver`, `CompletionProvider`, модель контента и ошибок, аннотации. Без Spring — только Java и Jackson-аннотации. | — |
| `charon-mcp-core` | Движок: JSON-RPC, реестр обработчиков методов, реестры инструментов, ресурсов и промптов, генерация и проверка схем, пагинация, конвейер перехватчиков, профили протокола. | api |
| `charon-mcp-transport-http` | Streamable HTTP на Spring MVC и виртуальных потоках: POST, SSE для прогресса, заголовки, сессии для 2025-11-25. | core |
| `charon-mcp-security` | Режимы `none`/`api-key`/`oauth`, сервер авторизации (Spring Security 7), scopes на инструменты, политика и подтверждения. | core |
| `charon-mcp-spring-boot-autoconfigure` + `-starter` | Автоконфигурация: собирает бины SPI в реестры, свойства, условия. | core, transport, security |
| `charon-capability-fs` | Файлы: инструменты, ресурсы, шаблоны, промпты, отслеживание изменений. | api (+ autoconfigure) |
| `charon-capability-db` | PostgreSQL: схема как ресурсы, запросы только на чтение, **DB Enrichment**, промпт text-to-SQL. | api (+ autoconfigure) |
| `charon-capability-mail` | Заготовка: интерфейсы и инструменты почты, выключено по умолчанию. | api (+ autoconfigure) |
| `charon-server` | Сборка приложения: стартер и модули, конфигурация, Docker-образ. | всё выше |
| `charon-e2e` | E2E-тесты против запущенного сервера (Testcontainers, клиенты MCP). | server (как образ) |

Правила зависимостей проверяет ArchUnit: модули возможностей видят только `api`, ядро не видит модули возможностей.

### 2.3 SPI: как выглядит инструмент

```java
// charon-mcp-api
public interface McpTool<I, O> {
    ToolDescriptor descriptor();          // name, title, description, annotations, icons, risk, requiredScopes
    Class<I> inputType();                 // record → inputSchema (генерируется)
    Class<O> outputType();                // record → outputSchema; Void → только content
    ToolResult<O> call(I input, ToolContext ctx) throws ToolException;
}

public record ToolDescriptor(String name, String title, String description,
                             ToolAnnotations annotations, RiskLevel risk, Set<String> requiredScopes) {}

public interface ToolContext {            // что инструмент получает от движка
    Principal principal();
    ProgressReporter progress();          // notifications/progress
    CancellationToken cancellation();     // notifications/cancelled
    Optional<InputResponses> inputResponses(); // ответы клиента в MRTR (подтверждение, уточнение)
}
```

Модуль возможностей объявляет инструмент обычным бином:

```java
// charon-capability-fs
@Component
class ReadFileTool implements McpTool<ReadFileTool.Input, ReadFileTool.Output> {
    record Input(@NotBlank @Schema(description = "Path relative to the sandbox root") String path) {}
    record Output(String path, String mimeType, long size, String text) {}
    ...
}
```

Движок собирает все бины `McpTool` из контекста (`ObjectProvider<McpTool<?, ?>>`), проверяет уникальность имён,
генерирует схемы (victools jsonschema-generator, JSON Schema 2020-12) и кладёт инструменты в реестр. Так же работают
`ResourceProvider` (по схеме URI), `PromptProvider` (YAML или Java), `ArgumentResolver` (подстановка данных в промпт —
каждый модуль приносит свои) и `CompletionProvider` (автодополнение аргументов). Как альтернатива для простых случаев —
аннотация `@McpToolMethod` на методе бина, по образцу `@EventListener`.

### 2.4 Движок

- **Обработчики методов.** Каждый метод MCP — бин `McpMethodHandler` (`tools/call`, `resources/read`,
  `server/discover`…). Контроллер только находит обработчик по имени — новый метод не требует правки контроллера.
- **Профили протокола.** `ProtocolProfile` для 2025-11-25 и 2026-07-28: согласование версии, сессии и `initialize`
  или `_meta` и `server/discover`, формат результатов (`resultType`, `ttlMs`/`cacheScope`), коды ошибок, подписки.
  Логика инструментов и ресурсов одна на обе версии.
- **Конвейер перехватчиков** вокруг каждого вызова, в порядке: аутентификация → политика и scopes → проверка
  аргументов по схеме → подтверждение для рискованных действий → наблюдаемость (Micrometer Observation, span на
  вызов, трассировка через `traceparent` в `_meta`) → аудит → вызов → проверка результата по `outputSchema`.
- **Модель ошибок.** Иерархия `McpException` с отображением: ошибки протокола → JSON-RPC (`-32700`, `-32600`,
  `-32601`, `-32602`, `-32603`, коды MCP из диапазона `-32020…-32099`), ошибки инструмента → `isError: true` с
  безопасным для клиента текстом. Подробности — только в лог.
- **Подтверждение человеком.** Для `DESTRUCTIVE` и выбранных `WRITE`-инструментов: в 2026-07-28 — через MRTR
  (`input_required` с запросом подтверждения, клиент повторяет вызов с ответом), в 2025-11-25 — через
  `elicitation/create`. Позже сюда же — подтверждение из Telegram.
- **Уведомления.** Реестры публикуют Spring Events при изменениях. Профиль доставляет их через
  `notifications/*/list_changed` (2025-11-25) или `subscriptions/listen` (2026-07-28).

### 2.5 Технологии

Java 25 · Spring Boot 4.2 · Spring MVC на виртуальных потоках · Spring Security 7 (сервер авторизации, resource
server) · `JdbcClient` · Flyway · PostgreSQL · Spring Mail / Angus Mail · Jackson · victools jsonschema-generator ·
networknt json-schema-validator (2020-12) · JSqlParser · Micrometer Observation · OpenTelemetry · springdoc-openapi ·
JUnit 5 · AssertJ · Mockito · Cucumber · Testcontainers · GreenMail · ArchUnit · JaCoCo · официальный MCP Java SDK
(только как клиент в тестах) · Docker (Jib) · GitHub Actions.

Spring AI 2.1 тоже умеет делать MCP-серверы обеих ревизий, но собственный движок остаётся сутью проекта. Spring AI и
SDK используются как независимые клиенты для проверки совместимости — это сильный аргумент: «мой сервер проверен
официальными клиентами».

---

## 3. Возможность «Файлы» (`charon-capability-fs`)

| Что | Детали |
|---|---|
| Инструменты | `fs.list`, `fs.read`, `fs.stat`, `fs.search` (glob и поиск текста), `fs.create`, `fs.write`, `fs.move`, `fs.delete` (DESTRUCTIVE, подтверждение) |
| Ресурсы | `file:///…` относительно корня песочницы или собственная схема `charon-fs://`; текст — `text`, двоичные — `blob` (base64); `mimeType` по содержимому, `size`, `lastModified` |
| Шаблоны ресурсов | `charon-fs://{path}` с автодополнением путей через `completion/complete` |
| Промпты | `fs.summarize_file`, `fs.first_lines` (перенос из `docs/prompts`, в формате MCP) |
| Изменения | `WatchService` → `resources/updated` и `list_changed` |
| Безопасность | Путь проверяется после `toRealPath()` (ссылки раскрыты) и для существующих, и для родителя новых файлов; `NOFOLLOW_LINKS` при записи; белый список расширений; лимиты размера и числа файлов; несколько корней с правами только чтения или чтения и записи |

## 4. Возможность «База данных» и DB Enrichment (`charon-capability-db`)

### 4.1 Инструменты, ресурсы, промпты

| Что | Детали |
|---|---|
| Инструменты | `db.list_schemas`, `db.list_tables`, `db.describe_table`, `db.search_catalog` (поиск по описаниям и синонимам), `db.query` (только SELECT), `db.explain`, `db.sample_rows`; `db.execute` (запись) — выключен по умолчанию, только с подтверждением |
| Ресурсы | `db://{schema}`, `db://{schema}/{table}` — описание таблицы из обогащённого каталога (JSON и Markdown) |
| Промпты | `db.text_to_sql` (вопрос → SQL с контекстом каталога), `db.explain_table` |
| Защита запросов | Разбор SQL через JSqlParser: только один `SELECT`/`WITH`; транзакция `READ ONLY`; `statement_timeout`; лимит строк и размера ответа; параметры вместо подстановки строк; отдельная роль БД только с правом `SELECT`; маскирование PII-колонок в результатах |

### 4.2 DB Enrichment

**Цель:** дать модели не голый список колонок, а смысл данных — тогда text-to-SQL и ответы о данных точнее и
безопаснее. Обогащение — конвейер из шагов, каждый шаг — бин `EnrichmentStep`, порядок задаётся `@Order`. Новый шаг
добавляется без правок остальных.

| Шаг | Источник | Что добавляет |
|---|---|---|
| 1. Технические метаданные | `information_schema`, `pg_catalog` | Таблицы, колонки, типы, NULL, PK/FK, индексы, `COMMENT ON` |
| 2. Статистика | `pg_stats`, `pg_class` | Примерное число строк, доля NULL, число различных значений; частые значения — только для колонок без PII |
| 3. Бизнес-метаданные | YAML в репозитории (`catalog/*.yaml`) или таблица `charon_catalog` | Описание по-человечески, синонимы («клиент» = `customer`), единицы измерения, допустимые значения, владелец, **классификация PII** |
| 4. Связи | FK + объявленные логические связи | Граф соединений: какие таблицы как соединять (`JOIN`-подсказки) |
| 5. Примеры | `db.sample_rows` с маскированием | Несколько показательных строк |
| 6. Описания от LLM (по желанию) | Отдельный офлайн-шаг через Spring AI и локальную модель (Ollama) | Черновики описаний; попадают в каталог только после проверки человеком |

Результат — обогащённый каталог: кэшируется, инвалидируется по хэшу схемы (или по event trigger на DDL), отдаётся
как ресурсы `db://…`, используется в `db.describe_table`, `db.search_catalog` и промпте `db.text_to_sql`. PII-флаги из
каталога используются при маскировании.

### 4.3 Демонстрационная база

Небольшая схема «Мастерская» (клиенты, заказы, изделия, склад) — общий сюжет с Hephaestus. Миграции Flyway, тестовые
данные, запуск через Docker Compose локально и Testcontainers в тестах, каталог `catalog/workshop.yaml` с описаниями и
PII-разметкой.

## 5. Возможность «Почта» — заготовка (`charon-capability-mail`)

- Интерфейсы `MailboxReader` (поиск, чтение, папки) и `MailSender` (черновик, отправка) с реализацией на Spring Mail
  (IMAP/SMTP).
- Инструменты: `mail.search`, `mail.read`, `mail.create_draft` (WRITE), `mail.send` (DESTRUCTIVE, всегда с
  подтверждением); ресурсы `mail://{folder}/{uid}`; промпт `mail.summarize_thread`.
- Выключено по умолчанию, учётные данные только из окружения.
- Тесты на GreenMail. Объём этапа — интерфейсы, автоконфигурация, `mail.search`/`mail.read` и тесты; отправка —
  каркас с подтверждением.

**Статус (2026-12-29): готово.** Отличия от замысла: вместо Spring Mail — Angus Mail напрямую (Spring Mail умеет только SMTP);
отправка и черновики работают полностью, а не каркасом, каждый со своим выключателем; для `mail.send` нужны ещё список
разрешённых получателей и подтверждение, которое нельзя отключить настройкой.

## 6. Покрытие протокола

| Область | 2025-11-25 | 2026-07-28 | Этап |
|---|---|---|---|
| Согласование версии | `initialize` + `notifications/initialized`, список поддерживаемых версий | `server/discover`, версия и возможности в `_meta`, `UnsupportedProtocolVersion` | 2 / 5 |
| Сессии | `Mcp-Session-Id`: выдача, проверка (404), `DELETE` | нет сессий | 2 / 5 |
| HTTP-заголовки | `MCP-Protocol-Version` | + `Mcp-Method`, `Mcp-Name`, проверка соответствия телу | 2 / 5 |
| `ping` | да | удалён | 2 |
| Tools | `list` (пагинация, `title`, `annotations`, `icons`, `outputSchema`), `call` (`structuredContent`, `isError`), `list_changed` | + `ttlMs`/`cacheScope`, детерминированный порядок | 2 / 5 |
| Resources | `list`, `read` (text/blob), `templates/list`, `subscribe`/`unsubscribe`, `updated`, `list_changed` | + кэш-метаданные, подписки через `subscriptions/listen` | 3 / 5 |
| Prompts | `list` (`arguments`), `get` (роли `user`/`assistant`, контент-объекты, встроенные ресурсы), `list_changed` | + кэш-метаданные | 2 / 5 |
| Completion | `completion/complete` для аргументов промптов и шаблонов ресурсов | то же | 2 |
| Пагинация | `cursor` / `nextCursor` | то же | 2 |
| Прогресс и отмена | `notifications/progress`, `notifications/cancelled` | на потоке ответа запроса | 2 |
| Логирование | `logging/setLevel`, `notifications/message` | устарело: уровень в `_meta`; основной путь — OpenTelemetry | 2 / 5 |
| Подтверждение и уточнения | `elicitation/create` | MRTR (`input_required`, `inputResponses`) | 5 |
| Задачи (долгие запросы к БД) | экспериментальные `tasks` — не делаем | расширение `io.modelcontextprotocol/tasks` — по желанию | 7 |
| Sampling, Roots | не делаем | устарели | — |
| Авторизация | OAuth 2.1, RFC 9728, RFC 8707, scopes на инструменты, OIDC discovery | + `iss` (RFC 9207), Client ID Metadata Documents | 2 / 5 |
| Ошибки | коды JSON-RPC, `isError` для инструментов | + коды MCP `-32020…`, ресурс не найден → `-32602` | 2 / 5 |

## 7. Тестирование

| Уровень | Инструменты | Что проверяет |
|---|---|---|
| Unit | JUnit 5, AssertJ, Mockito | Каждый инструмент, резолвер путей (включая ссылки), парсер SQL, шаги обогащения, генерация схем, отображение ошибок, профили протокола |
| Архитектура | ArchUnit | Границы модулей, отсутствие Spring в `api`, именование |
| Контракт MCP | networknt + официальные `schema.json` 2025-11-25 и 2026-07-28 | Каждый ответ сервера во всех тестах валиден по схеме своей ревизии |
| Контракт HTTP | swagger-request-validator | Запросы и ответы соответствуют `openapi.yaml` |
| BDD | Cucumber, Gherkin по возможностям и протоколу | Поведение через протокол: `features/protocol/*.feature`, `features/fs/*.feature`, `features/db/*.feature`, `features/security/*.feature` — понятно и разработчику, и аналитику |
| Интеграция | Testcontainers (PostgreSQL), GreenMail | Модули БД и почты с настоящей инфраструктурой |
| E2E | `charon-e2e`: сервер в контейнере + Testcontainers; клиенты — MCP Java SDK (обе ревизии) и MCP Inspector CLI | Полный путь: подключение, список инструментов, вызовы, OAuth-вход с PKCE, подтверждение через MRTR |
| Качество | JaCoCo (порог 80 % для `core` и модулей), по желанию PIT | Покрытие и устойчивость тестов |

CI на GitHub Actions: сборка и unit-тесты на каждый PR, интеграционные и E2E — на PR в `main`, отчёты JaCoCo и
Cucumber как артефакты.

## 8. Контракт: OpenAPI и Swagger UI

- **Contract-first:** `docs/api/openapi.yaml` (OpenAPI 3.1) лежит в репозитории и проверяется в CI.
- Что описано: `POST /mcp` — тело как `oneOf` по полю `method` с дискриминатором (каждый метод MCP — своя схема
  параметров и результата, схемы ссылаются на официальную схему MCP), заголовки (`Authorization`,
  `MCP-Protocol-Version`, `Mcp-Method`, `Mcp-Name`, `Mcp-Session-Id` для 2025-11-25), коды ответов; `GET /mcp`
  для SSE (2025-11-25); `/.well-known/oauth-protected-resource`, `/.well-known/oauth-authorization-server`;
  эндпоинты Actuator.
- **Живая документация:** springdoc-openapi отдаёт спецификацию и Swagger UI (`/swagger-ui.html`). `OpenApiCustomizer`
  добавляет в компоненты схемы аргументов и результатов всех зарегистрированных инструментов — каталог инструментов
  в Swagger UI обновляется сам при подключении модуля.
- Тест сравнивает спецификацию springdoc с `openapi.yaml`: расхождение валит сборку.
- Дополнительно (по желанию): `docs/api/openrpc.json` — формат OpenRPC естественнее описывает JSON-RPC.

---

**Статус (2026-12-29): готово.** Отличия от замысла: без springdoc. Контроллер `/mcp` читает сырые байты, поэтому
сгенерированная спецификация была бы пустой; сервер отдаёт сам контракт
(`charon-server/src/main/resources/api-docs/openapi.yaml`) со схемами своих инструментов. Вместо сравнения двух
спецификаций тесты сверяют с контрактом настоящие запросы и ответы. Страница выключена по умолчанию.

## 9. План по этапам

Каждый этап — отдельная ветка и PR (или несколько), в духе Hephaestus: спецификация → план → реализация →
ревью → squash-merge. Документация (`docs/`) обновляется в том же PR.

| Этап | Содержание | Результат (Definition of Done) |
|---|---|---|
| **0. Срочно: безопасность** (на текущем коде) | S1 ссылки (`toRealPath`), S2 белый список расширений, S3 безопасные ошибки (`isError`, без путей), S4 логи без данных (тела — только на DEBUG и усечённые), S6 проверка аргументов по существующим схемам. Тесты на каждый пункт. | Все проверки из раздела 1.2 дают отказ; тесты зелёные |
| **1. Платформа** | Java 25, Spring Boot 4.2, Maven multi-module (пока `api`, `core`, `server`), пакет `de.ibikus.appa.charon`, удаление мёртвого кода, CI (GitHub Actions), JaCoCo, ArchUnit, тестовая обвязка проверки ответов по `schema.json` MCP | Сборка в CI зелёная, поведение не изменилось |
| **2. Ядро и SPI, профиль 2025-11-25 полностью** | SPI, реестры, обработчики методов, генерация и проверка схем, модель ошибок, конвейер перехватчиков, сессии, версии, пагинация, completion, progress/cancel, logging, `list_changed`, исправленные промпты; модули `transport-http`, `security`, `autoconfigure`/`starter`; scopes на инструменты, постоянный ключ JWT | Все методы 2025-11-25 из раздела 6; Cucumber `features/protocol`; E2E с MCP Java SDK (legacy) и Inspector |
| **3. Файлы как модуль** | Перенос в `charon-capability-fs` на SPI, ресурсы text/blob, `fs.search`, `fs.move`, несколько корней, WatchService | Модуль подключается и отключается свойством; Cucumber `features/fs` |
| **4. База данных и DB Enrichment** | `charon-capability-db`, демо-схема «Мастерская», защита запросов, конвейер обогащения (шаги 1–5), каталог YAML, ресурсы `db://`, промпт text-to-SQL | Cucumber `features/db`; интеграционные тесты на Testcontainers; E2E: вопрос → SQL → результат с маскированием |
| **5. Профиль 2026-07-28 и подтверждения** | `server/discover`, stateless-режим, `_meta`, заголовки `Mcp-Method`/`Mcp-Name`, `subscriptions/listen`, `resultType`, кэш-метаданные, MRTR; подтверждение для DESTRUCTIVE в обеих ревизиях | E2E с MCP Java SDK (modern) и проверка ответов по `schema.json` 2026-07-28 |
| **6. Почта (заготовка)** | `charon-capability-mail`: интерфейсы, `mail.search`, `mail.read`, каркас `mail.create_draft`/`mail.send` с подтверждением | Тесты на GreenMail; выключено по умолчанию |
| **7. Контракт, упаковка, выпуск** | `openapi.yaml`, springdoc + Swagger UI, тест соответствия; Docker-образ (Jib), Compose (сервер + PostgreSQL + GreenMail); по желанию — расширение tasks для долгих запросов; README, архитектура (C4), ADR по ключевым решениям | Выпуск `v1.0.0` с образом и полной документацией |

**Статус (2026-12-29):** этапы 0–7 реализованы. Осталось опубликовать `v1.0.0` (`docs/release.md`). Не сделано из
необязательного: расширение tasks, `openrpc.json`.

OpenAPI-контракт стоит начать уже на этапе 2 и расширять на каждом этапе. Этап 7 — финальная сверка и Swagger UI.

## 10. Решения, которые нужно подтвердить

Я выбрал варианты по умолчанию; поменяем, если ты решишь иначе.

1. **Java 25 + Spring Boot 4.2** (как в Hephaestus), а не Java 21 / Boot 3.5.
2. **Собственный движок**, Spring AI и MCP Java SDK — только как клиенты в тестах.
3. **Обе ревизии протокола**: сначала полностью 2025-11-25 (её понимают все текущие клиенты), затем 2026-07-28.
4. **Переименование пакета** в `de.ibikus.appa.charon` и артефактов в `charon-*`.
5. **Схемы URI:** `charon-fs://`, `db://`, `mail://` вместо `mcp://fs/…` (схема `mcp://` выглядит как часть протокола).
6. **БД:** сначала только PostgreSQL; запись в БД выключена по умолчанию.
7. **Язык документации:** английский в репозитории (README, docs, ADR); русский — этот план и, если нужно, глава для
   книги.

## 11. Риски

- **Объём.** Восемь этапов — это много PR; этап 0 даёт пользу сразу, этапы 1–2 — самые большие.
- **Две ревизии протокола** усложняют ядро; профили держат различия в одном месте, а проверка по `schema.json`
  обеих ревизий ловит регрессии.
- **Клиенты отстают от спецификации:** Inspector и Claude переходят на 2026-07-28 постепенно — поэтому 2025-11-25 идёт
  первой.
- **Text-to-SQL ошибается:** защита на уровне БД (роль только SELECT, read-only, таймауты), а не только на уровне
  парсера.
