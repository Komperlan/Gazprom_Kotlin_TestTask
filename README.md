# Subscription Service

Сервис хранит подписки пользователей на сервисы и тарифы.

## Запуск

```bash
./gradlew bootRun
```

По умолчанию используется H2. Для PostgreSQL:

```bash
docker compose up -d
SPRING_PROFILES_ACTIVE=postgres ./gradlew bootRun
```

Swagger UI доступен по адресу:

```text
http://localhost:8080/swagger-ui.html
```

## Основные endpoint'ы

- `POST /api/v1/subscriptions` создать подписку
- `PATCH /api/v1/subscriptions/{id}/status` изменить статус
- `PATCH /api/v1/subscriptions/{id}/pause` приостановить
- `PATCH /api/v1/subscriptions/{id}/cancel` отменить
- `PATCH /api/v1/subscriptions/{id}/renew` продлить и активировать
- `GET /api/v1/subscriptions/{id}` получить подписку
- `GET /api/v1/subscriptions` список с фильтрами, пагинацией и сортировкой
- `GET /api/v1/subscriptions/users/{userId}/active` активные подписки пользователя
- `GET /api/v1/subscriptions/{id}/history` история статусов
- `GET /api/v1/subscriptions/stats` статистика по статусам
- `GET /api/v1/subscriptions/export.csv` CSV-экспорт

## Проверка

```bash
./gradlew test
```
