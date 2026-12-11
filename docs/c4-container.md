# C4: контейнеры

```mermaid
C4Container
    title Сервис обработки отзывов
    Person(marketer, "Маркетолог", "Работает с отзывами в системе магазина")
    System_Ext(shop, "Интернет-магазин", "Хранит исходный текст и рейтинг, повторяет неуспешные запросы")
    System_Ext(quality, "Служба качества", "Получает критические события и устраняет дубли по reviewId")
    System_Ext(monitoring, "Мониторинг", "Собирает счетчики и проверяет доступность")
    System_Boundary(system, "Review Classifier") {
        Container(api, "API Service", "Java 21, HttpServer, Jackson", "REST Controller, Use Case, Model Adapter и порты в одном процессе")
        ContainerDb(model, "Model File", "TSV, read-only", "Учебные веса; загружаются один раз")
        ContainerDb(logs, "Log Storage", "JSON Lines", "Результаты без исходных текстов")
    }
    Rel(marketer, shop, "Разбирает отзывы", "HTTPS")
    Rel(shop, api, "POST /reviews/classify", "HTTPS/JSON через шлюз; HTTP локально")
    Rel(api, quality, "Критическое событие, Idempotency-Key", "HTTP(S)/JSON")
    Rel(api, model, "Загрузка при старте", "Файловая система, UTF-8")
    Rel(api, logs, "Добавление результата", "Файловая система, append")
    Rel(monitoring, api, "GET /metrics, GET /health", "HTTP/JSON")
```

Use Case и Model Adapter присутствуют внутри API Service, а не являются отдельными развертываемыми контейнерами: в текущей реализации это классы одного процесса. Такое уточнение сохраняет все названные в задании элементы, не превращая каждый класс в микросервис. Декомпозиция показана в диаграмме компонентов.

Log Storage — локальный файл одного экземпляра сервиса. Внешний централизованный сборщик логов можно подключить к этому файлу, но он не входит в текущую реализацию. TLS, аутентификация и ограничение входящего потока относятся к внешнему шлюзу. Локальная поставка привязана к 127.0.0.1.
