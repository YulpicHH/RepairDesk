# Мастерская по ремонту устройств

РГР по Java. REST API регистрирует заявки, назначает мастеров, сохраняет результат ремонта и оформляет выдачу. Очередь доступна по `GET /tickets`, статистика по статусам и просрочке — по `GET /reports/workload`. Модуль на выбор — файловая выгрузка отчёта в CSV.

## Сборка и запуск

Нужны JDK 25 и Maven 3.6.3 или новее. Для команд с `jq` установите его или возьмите значения `id` и времени из ответов вручную.

Если JDK 25 установлен через Homebrew и в системе есть другие версии Java, выберите JDK для текущего терминала:

```bash
export JAVA_HOME="$(brew --prefix openjdk@25)/libexec/openjdk.jdk/Contents/Home"
export PATH="$JAVA_HOME/bin:$PATH"
```

```bash
java -version
mvn -version
mvn verify
java -jar target/repair-workshop-1.0.0.jar
```

Команда `mvn verify` собирает JAR и запускает все обязательные проверки. Приложение по умолчанию слушает порт 8080. Для запуска из исходников можно использовать `mvn spring-boot:run`.

| Зависимость или плагин | Назначение |
| --- | --- |
| `spring-boot-starter-parent` 4.0.10 | Фиксирует версию Spring Boot и управляет версиями зависимостей и плагинов. |
| `spring-boot-starter-webmvc` | Spring MVC для REST, Jackson для JSON и встроенный Tomcat. |
| `spring-boot-starter-validation` | Jakarta Bean Validation и Hibernate Validator для проверки входных DTO. |
| `spring-boot-starter-webmvc-test` | Тестовые библиотеки, включая JUnit Jupiter, MockMvc, Mockito и JsonPath. |
| `spring-boot-maven-plugin` | Упаковывает приложение и его зависимости в исполняемый JAR. |
| `maven-failsafe-plugin` | Запускает интеграционные тесты `*IT` в цикле `mvn verify`. |

Для CSV используется стандартная библиотека Java `java.nio.file`.

## Демонстрационные данные

При запуске Spring автоматически создаёт мастеров №1 (Анна Волкова) и №2 (Илья Соколов), а также три заявки.

| ID | Устройство | Приоритет | Статус |
| --- | --- | --- | --- |
| 1 | Ноутбук | URGENT | RECEIVED, просрочена и доступна для назначения |
| 2 | Телефон | NORMAL | IN_PROGRESS, мастер №1 |
| 3 | Планшет | NORMAL | READY, мастер №2 |

Чтобы запустить с пустым хранилищем заявок и мастеров, задайте `--repair.demo.enabled=false`. Заявки и мастера хранятся в памяти. При перезапуске приложения хранилища создаются заново, а опубликованный CSV остаётся в каталоге выгрузки.

## HTTP API

| Метод и путь | Успешный ответ |
| --- | --- |
| `POST /tickets` | 201, DTO и заголовок `Location` с адресом заявки. |
| `GET /tickets/{id}` | 200 и DTO заявки. Выданная заявка остаётся доступной. |
| `GET /tickets?status=RECEIVED&priority=URGENT` | 200 и массив заявок. Оба фильтра необязательны, при совместном использовании действуют одновременно. |
| `PATCH /tickets/{id}/status` | 200 и обновлённый DTO. |
| `GET /reports/workload` | 200 и объект с `byStatus` для всех четырёх статусов и `overdueCount`. |

В DTO возвращаются `id`, `deviceName`, `issueDescription`, `priority`, `status`, `receivedAt`, `dueAt`, `technicianId` и `resolution`. Время сериализуется в ISO 8601 в UTC. Место заявки в очереди определяется приоритетом (URGENT первым), временем приёма от раннего к позднему и ID по возрастанию.

### От приёма до выдачи

Выполните команды после запуска приложения с демоданными. Они используют ID созданной заявки.

```bash
base=http://localhost:8080

ticket=$(curl -fsS -X POST "$base/tickets" \
  -H 'Content-Type: application/json' \
  -d '{"deviceName":"Ноутбук Acer","issueDescription":"Не заряжается","priority":"URGENT"}')
printf '%s\n' "$ticket"
id=$(printf '%s' "$ticket" | jq -r .id)

curl -fsS "$base/tickets/$id"
curl -fsS "$base/tickets?status=RECEIVED&priority=URGENT"

# Попытка выдать устройство до ремонта даёт 409 INVALID_TRANSITION.
curl -i -sS -X PATCH "$base/tickets/$id/status" \
  -H 'Content-Type: application/json' \
  -d '{"status":"ISSUED"}'

curl -fsS -X PATCH "$base/tickets/$id/status" \
  -H 'Content-Type: application/json' \
  -d '{"status":"IN_PROGRESS","technicianId":1}'

curl -fsS -X PATCH "$base/tickets/$id/status" \
  -H 'Content-Type: application/json' \
  -d '{"status":"READY","resolution":"Заменён разъём питания"}'

curl -fsS -X PATCH "$base/tickets/$id/status" \
  -H 'Content-Type: application/json' \
  -d '{"status":"ISSUED"}'

curl -fsS "$base/tickets/$id"
curl -fsS "$base/reports/workload"
```

Имена статусов и приоритетов передаются в верхнем регистре. При создании без приоритета используется NORMAL. При назначении обязателен ID мастера, а при завершении ремонта — непустой текст `resolution`.

| HTTP | Поле `code` в `application/problem+json` | Когда возвращается |
| --- | --- | --- |
| 400 | `INVALID_REQUEST` | Некорректный JSON или параметр, неизвестный статус/приоритет, отсутствующие обязательные данные. |
| 404 | `TICKET_NOT_FOUND` | Заявки с указанным ID нет. |
| 404 | `TECHNICIAN_NOT_FOUND` | Для допустимого назначения указан неизвестный мастер. |
| 409 | `INVALID_TRANSITION` | Пропущен или повторён переход, запрошен обратный переход, назначение проиграло конкурентному запросу. |

## SLA и переопределение YAML

В [application.yml](src/main/resources/application.yml) заданы `repair.sla.normal: 48h` и `repair.sla.urgent: 8h`. Spring связывает их с `Duration` через `@ConfigurationProperties`. При старте проверяется наличие обеих длительностей, их положительность и условие `urgent < normal`.

Остановите приложение и запустите тот же JAR с новым SLA:

```bash
java -jar target/repair-workshop-1.0.0.jar --repair.sla.urgent=4h
```

В другом терминале создайте две заявки и проверьте разницу между временем приёма и сроком ремонта. Должны получиться `URGENT 4` и `NORMAL 48`. Команда убирает дробную часть секунды в обоих полях перед вычислением для совместимости с функцией `fromdateiso8601` в jq.

```bash
for priority in URGENT NORMAL; do
  curl -fsS -X POST http://localhost:8080/tickets \
    -H 'Content-Type: application/json' \
    -d "{\"deviceName\":\"Тест SLA\",\"issueDescription\":\"Проверка\",\"priority\":\"$priority\"}" |
    jq -r 'def epoch: sub("\\.[0-9]+Z$"; "Z") | fromdateiso8601;
      [.priority, (((.dueAt | epoch) - (.receivedAt | epoch)) / 3600)] | @tsv'
done
```

Пример запуска, который завершится с ошибкой конфигурации:

```bash
java -jar target/repair-workshop-1.0.0.jar --repair.sla.urgent=48h
```

Срок рассчитывается один раз из внедрённого `Clock` и сохраняется в заявке. Просрочка начинается строго после срока и учитывается в статусах RECEIVED и IN_PROGRESS.

## Модуль «Файлы»

Параметр `repair.export.directory` задаёт каталог в YAML. По умолчанию используется `./reports` относительно рабочего каталога. Его можно переопределить при запуске:

```bash
java -jar target/repair-workshop-1.0.0.jar --repair.export.directory=./reports
```

```bash
curl -i -sS -X POST http://localhost:8080/reports/workload/csv
curl -fsS http://localhost:8080/reports/workload/csv
cat ./reports/workload.csv
```

`POST` рассчитывает отчёт и при успешной публикации отвечает 204. `GET` возвращает последний опубликованный файл с типом `text/csv;charset=UTF-8`. До первой выгрузки `GET` отвечает 404 с кодом `REPORT_NOT_PUBLISHED`. Формат — UTF-8 без BOM, запятая в качестве разделителя, окончания строк CRLF, заголовок `metric,count`, четыре строки статусов и строка `OVERDUE`. Пример для только что запущенного приложения:

```csv
metric,count
RECEIVED,1
IN_PROGRESS,1
READY,1
ISSUED,0
OVERDUE,1
```

`CsvWorkloadExporter` сначала записывает весь отчёт во временный файл в каталоге назначения, затем публикует его атомарным перемещением. При отказе записи или перемещения предыдущий файл доступен для скачивания. Если файловая система не поддерживает атомарное перемещение, `POST` отвечает 500 с кодом `REPORT_IO_ERROR`.

## Архитектура и тесты

- `domain` содержит модель заявки. В `Ticket` сосредоточены расчёт срока, правило просрочки и таблица допустимых переходов.
- `application` содержит сервисы и интерфейсы репозиториев. `WorkloadService` агрегирует данные через Stream API и дополняет отчёт нулевыми значениями.
- `adapter.web` принимает запросы и проверяет DTO. `TicketMapper` преобразует заявки в общий HTTP DTO, `ProblemHandler` формирует Problem Details. `adapter.memory` и `adapter.csv` реализуют хранение и публикацию.
- `config` связывает YAML и создаёт бины `Clock`, сервисов и CSV-адаптера. Зависимости передаются через конструкторы и параметры методов `@Bean`.

Путь запроса назначения проходит через `TicketController` → `TicketService` → `TicketRepository.update`. Сервис проверяет входные данные до вызова репозитория. Внутри `ConcurrentHashMap.computeIfPresent` используется текущее состояние заявки, проверяется переход и существование мастера и только затем сохраняется новое состояние. При исключении прежняя заявка остаётся в хранилище. Конкурентный запрос увидит уже изменённый статус и получит 409.

| Тест | Что проверяет |
| --- | --- |
| `TicketServiceTest` | Фиксированный Clock, оба SLA, границу просрочки, жизненный цикл, порядок ошибок, фильтры, сортировку и пустой отчёт. Запускается без Spring. |
| `TicketControllerTest` | 201 и Location, успешный PATCH и ответы 400, 404, 409 с полем `code`. |
| `SlaConfigurationTest` | Отказ старта контекста при отсутствующих и некорректных значениях SLA. |
| `WorkshopHttpIT` | Запросы к запущенному серверу через контроллер, сервис и хранилище, переопределение SLA, конкурентные PATCH и HTTP-публикацию CSV. |
| `CsvWorkloadExporterTest` | Реальную атомарную публикацию и замену файла, а при имитации отказа перемещения — доступность старого отчёта и удаление временного файла. |

Описание используемых Spring Boot стартеров и их назначения есть в [официальной документации Spring Boot 4.0](https://docs.spring.io/spring-boot/4.0/reference/using/build-systems.html).
