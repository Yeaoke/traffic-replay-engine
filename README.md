# Traffic Replay Engine

HTTP-прокси на Java 21 для записи запросов и проверки API после изменений. Движок сохраняет запрос вместе с ответом, повторяет запрос на выбранном сервере и показывает, как изменились HTTP-статус и тело ответа.

Например, при записи `GET /price.txt` вернул `200` и `100`. После обновления тот же запрос вернул `200` и `150`. Компаратор сообщит о расхождении в поле `body` и сохранит оба значения. Решение о том, является ли изменение ошибкой, остаётся за разработчиком.

**Что запускается по умолчанию.** [TrafficReplayApplication](src/main/java/com/example/app/TrafficReplayApplication.java) запускает прокси и запись последних 10 взаимодействий в память. Воспроизведение и сравнение доступны через Java API. Для них ниже приведён [пример с локальным сервером](#replay-demo).

## Быстрый запуск

Понадобятся JDK 21 и Maven. Команды рассчитаны на PowerShell. Для демонстрации используется Python 3, но подойдёт и собственный HTTP-сервис на порту 8081. База данных и Docker для запуска не требуются.

### 1. Соберите проект

```powershell
git clone --branch develop https://github.com/Yeaoke/traffic-replay-engine.git
cd traffic-replay-engine
mvn -v
mvn clean package
```

Проверьте, что Maven использует Java 21. Команда `package` запускает тесты и собирает JAR.

### 2. Запустите локальный сервер

В отдельном терминале создайте временный каталог с одним текстовым файлом. Оставьте сервер работать до конца демонстрации.

```powershell
$demo = Join-Path $env:TEMP "traffic-replay-demo"
New-Item -ItemType Directory -Force -Path $demo | Out-Null
Set-Content -Path "$demo/price.txt" -Value "100" -Encoding ascii -NoNewline
python -m http.server 8081 --bind 127.0.0.1 --directory $demo
```

Если Python установлен через Windows Launcher, замените `python` на `py -3`.

### 3. Запустите прокси

В терминале из корня проекта выполните команду ниже. В IDE можно запустить метод `TrafficReplayApplication.main()` напрямую.

```powershell
java -jar target/traffic-replay-engine-0.1.0-SNAPSHOT.jar
```

### 4. Отправьте запрос через прокси

В третьем терминале выполните запрос на порт **8080**.

```powershell
curl.exe -i "http://127.0.0.1:8080/price.txt?room=42"
```

Ожидаемый статус — `200 OK`, тело — `100`. В журнале Python появится запрос к `/price.txt?room=42`. Обращение напрямую к порту 8081 обходит прокси и не попадает в хранилище.

Если прокси вернул `502`, проверьте доступность сервера командой `curl.exe -i http://127.0.0.1:8081/price.txt`. Для остановки процессов используйте Ctrl+C. При остановке JVM история удаляется.

<a id="replay-demo"></a>
## Как воспроизвести запрос и увидеть разницу

Для демонстрации используйте одну JVM и общее хранилище. **Перед запуском прокси** добавьте в `TrafficReplayApplication` два импорта.

```java
import com.example.app.comparison.ResponseComparator;
import com.example.app.replay.ReplayEngine;
```

Во внутреннем блоке `try` сразу **перед** строкой `serverChannel.closeFuture().sync();` вставьте следующий фрагмент. Он добавит однократный запуск воспроизведения по Enter. В исходной точке входа этой команды нет.

```java
var replayEngine = new ReplayEngine(storage, upstreamClient);
var comparator = new ResponseComparator();

System.out.println("После записи и изменения файла нажмите Enter");
new java.util.Scanner(System.in).nextLine();

replayEngine.replayAll()
    .map(comparator::compare)
    .doOnNext(System.out::println)
    .blockLast(java.time.Duration.ofSeconds(60));
```

Ожидание ввода и `blockLast()` выполняются в главном потоке демонстрации. Потоки Netty в это время продолжают обслуживать прокси.

1. Пересоберите JAR и запустите изменённое приложение либо запустите его из IDE.
2. Выполните запрос из шага 4 и убедитесь, что получили `100`.
3. В терминале с `curl.exe` измените файл на диске, оставив оба сервера запущенными.

   ```powershell
   Set-Content -Path "$env:TEMP/traffic-replay-demo/price.txt" -Value "150" -Encoding ascii -NoNewline
   ```

4. Нажмите Enter в терминале Java. Движок повторит сохранённый запрос напрямую к серверу на порту 8081.

Ожидаемый вывод для одной записи с подставленным вместо UUID обозначением `<id>`:

```text
ComparisonResult[recordId=<id>, status=DIFFERENT, differences=[Difference[type=BODY, field=body, expected=100, actual=150]], errorMessage=null]
```

Если оставить файл без изменений, ожидается `MATCH`. Для проверки другой версии API можно передать в `ReplayEngine` отдельный клиент, сохранив тот же объект `storage`.

```java
var testClient = new UpstreamClient(new EngineProperties("127.0.0.1", 8082));
var replayEngine = new ReplayEngine(storage, testClient);
```

Сервер на порту 8082 нужно запустить отдельно. Для повтора одной записи используйте `replayEngine.replay(id)`, где `id` — UUID сохранённого взаимодействия.

> Воспроизведение выполняет реальные HTTP-запросы. Повторный POST может создать дубликат, а DELETE — удалить данные. Для таких сценариев используйте изолированный тестовый стенд и тестовые данные.

## Как устроен движок

```mermaid
flowchart TD
    C["HTTP-клиент"] --> P["Прокси Netty"]
    P --> U["UpstreamClient"]
    U --> S["Исходный сервер"]
    S -->|Ответ| P
    P -->|Ответ| C
    P --> R["TrafficRecorder"]
    R --> H[("InMemoryTrafficStorage")]
    H --> E["ReplayEngine"]
    E --> T["UpstreamClient тестового стенда"]
    T -->|Новый ответ| E
    E -->|ReplayResult| D["ResponseComparator"]
    D --> F["ComparisonResult"]
```

| Пакет в `com.example.app` | Назначение |
|---|---|
| `config` | `EngineProperties` хранит адрес и порт. `ServerInitializer` настраивает HTTP-обработчики Netty. |
| `proxy` | `ProxyServer` принимает подключения. `ProxyHandler` передаёт запрос клиенту Reactor Netty, записывает результат и отвечает отправителю. |
| `upstream` | `UpstreamClient.forward()` отправляет запрос и возвращает `Mono<ProxyResponse>`. |
| `dto` | `ProxyRequest` и `ProxyResponse` содержат данные HTTP-сообщений. |
| `recorder` | `TrafficRecorder` создаёт `TrafficRecord` с UUID v7, временем начала, запросом, ответом, длительностью и описанием ошибки. |
| `storage` | `InMemoryTrafficStorage` хранит записи по UUID и вытесняет самую раннюю при превышении лимита. |
| `replay` | `replay(UUID)` возвращает `Mono<ReplayResult>`. `replayAll()` возвращает `Flux<ReplayResult>` и выполняет запросы последовательно через `concatMap()`. |
| `comparison` | `ResponseComparator` сравнивает два ответа и формирует список `Difference` с ожидаемыми и фактическими значениями. |

### Как читать результат

| Ситуация | Результат |
|---|---|
| Статус и текст тела совпали | `MATCH`, список расхождений пуст |
| Изменился статус, тело или оба поля | `DIFFERENT`, отдельная запись для каждого изменённого поля |
| Повтор завершился сетевой ошибкой или один из ответов отсутствует | `ERROR` с описанием причины |
| Переданный в `replay(id)` UUID отсутствует в хранилище | При подписке возникает `IllegalArgumentException`, запрос не отправляется |

Например, переход с HTTP 200 на HTTP 500 даёт `DIFFERENT`. При таймауте во время повтора движок возвращает результат с описанием ошибки и переходит к следующей записи.

## Настройки и ограничения

| Параметр | Значение по умолчанию | Где изменить |
|---|---|---|
| Адрес прокси | `127.0.0.1:8080` | `TrafficReplayApplication` |
| Целевой сервер | `127.0.0.1:8081` | `TrafficReplayApplication` |
| Вместимость хранилища | 10 записей | `new InMemoryTrafficStorage(10)` |
| Максимальный размер входящего тела | 64 КиБ | `ServerInitializer` |
| Таймаут подключения | 3 секунды | `UpstreamClient` |
| Таймаут чтения ответа | 5 секунд | `UpstreamClient` |
| Общий таймаут одной операции | 5 секунд | `ProxyHandler` и `ReplayEngine` |

- Тела обрабатываются как строки UTF-8. Бинарные и потоковые ответы не поддерживаются.
- Прокси пересылает выбранные заголовки запроса (`Content-Type`, `Accept`, `Accept-Language`, `User-Agent`) и ответа (`Content-Type`, `Content-Language`, `Cache-Control`, `Location`).
- В памяти могут оставаться исходные заголовки, параметры URI и тела с конфиденциальными данными. Используйте обезличенные примеры.
- `replayAll()` получает снимок хранилища при подписке. Порядок сохранения параллельных запросов зависит от времени получения ответов. Интервалы между исходными запросами не воспроизводятся.
- Сравнение тела посимвольное. Различия в пробелах и порядке полей JSON влияют на результат. Заголовки и длительность в оценку совпадения не входят.

## Тестирование

Запускайте команды из каталога с `pom.xml`.

```powershell
mvn test
mvn "-Dtest=ProxyServerTest" test
mvn "-Dtest=ReplayEngineTest,ResponseComparatorTest" test
```

Для тестов используются JUnit 5, Mockito, Netty EmbeddedChannel и локальный HTTP-сервер из JDK. Тесты прокси и клиента проверяют передачу HTTP-сообщений и обработку сетевых ошибок. Отдельные тесты проверяют FIFO-вытеснение, порядок воспроизведения и обнаружение расхождений.

## Дальнейшее развитие

- Сравнение JSON по структуре с настройкой игнорируемых полей.
- Маскирование чувствительных данных до записи в хранилище.
- Сохранение и загрузка сессий между запусками.
- Управление записью и воспроизведением через API.
