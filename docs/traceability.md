# Матрица трассировки

Критерий проверки полностью задан в requirements.md. Здесь зафиксированы связи с архитектурой, задачей и исполняемой проверкой.

| Требование | Критерий проверки | Компонент / задача | Автоматизированная проверка |
| --- | --- | --- | --- |
| FR01 | При валидном объекте обработка продолжается. Неполные, лишние, дублирующиеся поля и неверные типы дают 400 без побочных эффектов | HttpApi + RequestValidator / B06 | DomainTest.invalidText, invalidId, invalidRating, missingRating, unicodeLength; HttpIntegrationTest.malformedRequests |
| FR02 | Для весов хороший=2, брак=-3: «ХОРОШИЙ!!!» → 2/positive, «неизвестно» → 0/negative | WeightedModel / B05 | DomainTest.classification, thresholdBoundary |
| FR03 | Для положительного текста при rating=2 critical=true; при rating=3 false | ClassificationService / B07 | DomainTest.criticalByRating |
| FR04 | При 2xx получателя продолжить; при 5xx/тайм-ауте вернуть 500. Для rating≥3 вызова нет | HttpQualityNotifier / B07 | HttpIntegrationTest.criticalRequestReachesQualityService, dependencyFailureAndRecovery, qualityTimeout, successfulRequest |
| FR05 | После n успешных запросов присутствуют n новых целых строк; старые записи не стираются | FileAuditStore / B07 | AdapterTest.concurrentAppendAndRestart, auditFailure; HttpIntegrationTest.successfulRequest |
| FR06 | Неверный запрос дает 400, сбой зависимости — 500; ответ не содержит текста или stack trace | HttpApi / B06 | HttpIntegrationTest.malformedRequests, dependencyFailureAndRecovery, noRawTextInAuditOrErrorsOrLogs |
| FR07 | Неизвестный/пустой/некорректный файл останавливает запуск; SERVER_PORT из ENV имеет приоритет | Config + FileModelLoader + Main / B04 | AdapterTest.loadModel, missingModel, invalidModel, configurationOverride, configurationRejectsBadValues |
| FR08 | health=up; после 80 завершенных запросов счетчик requests=80, serverErrors=0 | HttpApi + InMemoryMetrics / B09 | HttpIntegrationTest.routingAndContentType, concurrentRequestsAndMetrics |
| FR09 | Другой Content-Type → 415; превышение лимита → 413; лишний JSON после первого → 400 | HttpApi / B06 | HttpIntegrationTest.routingAndContentType, rejectsLongTextAndLargeBody, rejectsTrailingJson |
| NFR01 | 10 запросов/с, 0 ошибок; измерить p50/p95/max и указать среду | HttpApi + FileAuditStore / B09 | scripts/smoke.py --load |
| NFR02 | 500 при отказе, 200 после восстановления без перезапуска; стандартный тайм-аут 2000 мс | HttpQualityNotifier + HttpApi / B08 | HttpIntegrationTest.dependencyFailureAndRecovery, qualityTimeout |
| NFR03 | Контрольная строка отсутствует в журнале, ошибке, событии и логе при успехе и отказе | AuditRecord + HttpApi + HttpQualityNotifier / B07 | HttpIntegrationTest.noRawTextInAuditOrErrorsOrLogs |
| NFR04 | 100 вызовов →100 уникальных JSON-строк; повторное открытие добавляет строку без стирания | FileAuditStore / B08 | AdapterTest.concurrentAppendAndRestart; HttpIntegrationTest.concurrentRequestsAndMetrics |
| NFR05 | Сборка чистой копии по README, сверка SHA-256 зависимостей, ENV override | scripts/build.sh + Config / B04, B10 | scripts/test.sh; AdapterTest.configurationOverride |
| NFR06 | Unit-тесты без HTTP/файлов; компиляция -Xlint:all -Werror | Domain + Application / B05 | DomainTest; javac -Xlint:all -Werror |
| NFR07 | modelVersion=test-v1 на фикстуре; изменение исходной Map не изменяет модель; NaN/дубли отклоняются | WeightedModel + FileModelLoader / B04, B05 | DomainTest.classification, modelIsImmutable; AdapterTest.invalidModel |
| NFR08 | health и счетчики доступны; снимок метрик не содержит reviewId или text | InMemoryMetrics / B09 | HttpIntegrationTest.concurrentRequestsAndMetrics, routingAndContentType |
