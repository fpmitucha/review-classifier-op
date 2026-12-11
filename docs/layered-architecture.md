# Слои сервиса классификации отзывов

```mermaid
flowchart LR
    Client["Клиент интернет-магазина"] --> HTTP["Вход: HttpApi / REST Controller — P6"]
    HTTP --> UC["Application: ClassificationService — P2"]
    UC --> Validation["RequestValidator"]
    UC --> ModelPort["Порт SentimentModel"]
    UC --> AuditPort["Порт AuditStore"]
    UC --> NotifyPort["Порт QualityNotifier"]
    HTTP --> MetricsPort["Порт Metrics"]
    ModelPort --> Model["Domain: WeightedModel, неизменяемые веса — P7, P8"]
    AuditPort --> File["FileAuditStore: append, ресурсы, без текста — P3, P4, P8"]
    NotifyPort --> Remote["HttpQualityNotifier: тайм-аут, проверка HTTP-кода — P6"]
    MetricsPort --> Counters["InMemoryMetrics: атомарные счетчики — P8"]
    Config["Infrastructure: Config + Main — P1"] --> HTTP
    Config --> Loader["FileModelLoader: TSV, проверка весов — P5"]
    Loader --> Model
    Config --> File
    Config --> Remote
```

Слой входа знает HTTP и JSON, сценарий — порядок действий, ядро — алгоритм классификации. Конкретные файловые и сетевые операции находятся в адаптерах. Main связывает объекты через конструкторы.

| Недостаток прототипа | Где устранен |
|---|---|
| P1. Windows-пути и настройки в коде | Config: properties и переменные окружения |
| P2. Классификация смешана с записью и выводом | WeightedModel, ClassificationService, FileAuditStore и HttpApi разделены |
| P3. IOException не обработан, ресурс может остаться открытым | FileAuditStore использует try-with-resources; HttpApi возвращает 500 |
| P4. Полный текст и телефон попадают в debug/audit | AuditRecord содержит только результат и время; журнал ошибок — только тип сбоя |
| P5. Небезопасное чтение Java serialization и непроверенные веса | FileModelLoader читает ограниченный по формату TSV и проверяет числа |
| P6. Нет входного контракта, рейтинга и передачи в службу качества | RequestValidator, OpenAPI и QualityNotifier |
| P7. Регистр и пунктуация ломают поиск слов | NFC, Locale.ROOT и выделение Unicode-слов в WeightedModel |
| P8. Нет гарантий при параллельной работе и наблюдаемости | Неизменяемая модель, synchronized append, атомарные Metrics |

Стрелки показывают вызовы во время обработки и сборку зависимостей. Исходный Domain не импортирует HTTP, Jackson, файловую систему или адаптеры. Реализации портов выбираются в Infrastructure.
