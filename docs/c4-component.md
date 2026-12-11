# C4: компоненты API Service

```mermaid
C4Component
    title Компоненты API Service
    Container_Ext(client, "Клиент магазина", "HTTP client", "Отправляет отзыв")
    Container_Ext(quality, "Служба качества", "HTTP service", "Принимает критические события")
    ContainerDb_Ext(file, "Журнал", "JSONL", "Без исходного текста")
    Container_Boundary(api, "API Service") {
        Component(controller, "HttpApi", "REST Controller", "Маршрутизация, JSON, HTTP-коды")
        Component(usecase, "ClassificationService", "Use Case", "Порядок обработки")
        Component(validator, "RequestValidator", "Java", "UUID, длина текста, рейтинг")
        Component(model, "WeightedModel", "SentimentModel", "Неизменяемый словарь и порог")
        Component(notifier, "HttpQualityNotifier", "QualityNotifier", "Сетевой тайм-аут и проверка ответа")
        Component(audit, "FileAuditStore", "AuditStore", "Синхронизированное добавление")
        Component(metrics, "InMemoryMetrics", "Metrics", "Потокобезопасные счетчики")
    }
    Rel(client, controller, "1. POST /reviews/classify", "JSON")
    Rel(controller, usecase, "2. classify", "Java")
    Rel(usecase, validator, "3. validate", "Java")
    Rel(usecase, model, "4. classify", "SentimentModel")
    Rel(usecase, notifier, "5. send, если rating <= 2", "QualityNotifier")
    Rel(notifier, quality, "5a. событие с reviewId", "HTTP(S)/JSON")
    Rel(usecase, audit, "6. append", "AuditStore")
    Rel(audit, file, "6a. запись и force", "FileChannel")
    Rel(controller, client, "7. JSON-результат или ошибка", "HTTP")
    Rel(controller, metrics, "8. учет результата", "Metrics")
```

Если вход невалиден, процесс заканчивается после шага 3 с кодом 400. Если уведомление или аудит завершились ошибкой, успешный ответ не возвращается. При сбое аудита после доставки уведомления возможен повтор события: получатель обязан устранять дубли по Idempotency-Key. Данная версия не обещает exactly-once.
