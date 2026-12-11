# Анализ прототипа

Оригинал сохранен в original/ReviewClassifier.java без исправлений. Он не включен в сборку.

| ID | Фрагмент | Проблема | Изменение |
| --- | --- | --- | --- |
| P1 | MODEL_PATH, LOG_PATH | Абсолютные Windows-пути препятствуют переносу | Config + MODEL_PATH/AUDIT_PATH |
| P2 | classify | Расчет, debug и файловый аудит смешаны в одном методе | WeightedModel, ClassificationService, FileAuditStore |
| P3 | new FileWriter / write / close | IOException не обработан: исходный фрагмент не компилируется; закрытие не гарантировано | try-with-resources; контролируемый 500 |
| P4 | System.out.println и fw.write(reviewText...) | Текст с телефоном раскрывается в консоли и файле | В результате и журнале нет поля text |
| P5 | ObjectInputStream.readObject | Небезопасный формат загрузки и непроверенное приведение Map | Проверяемый TSV; интерфейс модели для замены |
| P6 | classify(String reviewText) | Нет рейтинга, ID, контракта, валидации и уведомления | UUID + rating; REST и QualityNotifier |
| P7 | reviewText.split(" ") | Регистр и пунктуация мешают сопоставлению слов | NFC, lowercase ROOT, Unicode-токены; изменение поведения документировано |
| P8 | Общий файл и mutable Map | Нет явно заданных правил параллельности, метрик и проверки состояния | Map.copyOf; synchronized append; Metrics; health |

Изменения регистронезависимого разбора и нового формата модели являются изменениями поведения, а не только механическим рефакторингом. Исходная бинарная модель и контрольные данные отсутствуют, поэтому эквивалентность на реальной выборке не заявляется.
