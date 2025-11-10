# Order Service

Order and ticket management microservice for the Event Ticketing System.

## Overview

The Order Service orchestrates the complete ticket booking workflow. It coordinates between Catalog, Seating, and Payment services to create orders, reserve seats, process payments, and generate tickets. Supports idempotent operations and distributed transaction handling.

## Tech Stack

### Core Framework

- **Java**: 17
- **Spring Boot**: 3.2.0
- **Build Tool**: Maven 3.9

### Database

- **MySQL Connector** - Database connectivity
- **Hibernate** - ORM with DDL auto-update

### Communication

- **Spring WebFlux** - Reactive HTTP client for inter-service communication

### Security & Documentation

- **JWT (jjwt)**: 0.12.3 - Token validation and forwarding
- **SpringDoc OpenAPI**: 2.2.0 - API documentation (Swagger UI)

## Build & Run

### Prerequisites

- Java 17 or higher
- Maven 3.9+
- MySQL database (local or remote)
- Running instances of: User Service, Catalog Service, Seating Service, Payment Service

### 1. Build with Maven

```bash
# Clean and build
mvn clean package

# Skip tests (if needed)
mvn clean package -DskipTests
```

The JAR file will be created at: `target/order-service-1.0.0.jar`

### 2. Run Locally

```bash
# Run with Java
java -jar target/order-service-1.0.0.jar

# Or use Maven
mvn spring-boot:run
```

### 3. Build & Run with Docker

```bash
# Build Docker image
docker build -t order-service:1.0.0 .

# Run container
docker run -d \
  -p 8084:8084 \
  -e DB_URL="jdbc:mysql://your-db-host:3306/order_service_db" \
  -e DB_USERNAME="your-username" \
  -e DB_PASSWORD="your-password" \
  -e JWT_SECRET="your-secret-key-at-least-32-characters-long" \
  -e CATALOG_SERVICE_URL="http://catalog-service:8082" \
  -e SEATING_SERVICE_URL="http://seating-service:8083" \
  -e PAYMENT_SERVICE_URL="http://payment-service:8085" \
  --name order-service \
  order-service:1.0.0
```

### 4. Run with Docker Compose

```bash
# From project root
docker-compose up order-service
```

## Configuration

### Environment Variables

| Variable                | Description                   | Default                        |
| ----------------------- | ----------------------------- | ------------------------------ |
| `DB_URL`                | MySQL database connection URL | See application.yml            |
| `DB_USERNAME`           | Database username             | `avnadmin`                     |
| `DB_PASSWORD`           | Database password             | -                              |
| `JWT_SECRET`            | Secret key for JWT validation | Required                       |
| `CATALOG_SERVICE_URL`   | Catalog service base URL      | `http://localhost:8082`        |
| `SEATING_SERVICE_URL`   | Seating service base URL      | `http://localhost:8083`        |
| `PAYMENT_SERVICE_URL`   | Payment service base URL      | `http://localhost:8085`        |
| `SERVER_PORT`           | Application port              | `8084`                         |

### application.yml

```yaml
spring:
  application:
    name: order-service
  datasource:
    url: ${DB_URL}
    username: ${DB_USERNAME}
    password: ${DB_PASSWORD}
server:
  port: 8084
jwt:
  secret: ${JWT_SECRET}
services:
  catalog:
    url: ${CATALOG_SERVICE_URL:http://localhost:8082}
  seating:
    url: ${SEATING_SERVICE_URL:http://localhost:8083}
  payment:
    url: ${PAYMENT_SERVICE_URL:http://localhost:8085}
```

## Exposed APIs

### Base URL

- **Local**: `http://localhost:8084`
- **Container**: `http://order-service:8084`

### Authentication

All endpoints require JWT authentication via `Authorization: Bearer <token>` header.

---

### 1. **Create Order**

```http
POST /api/v1/orders
```

**Headers:**

- `Authorization: Bearer <JWT_TOKEN>`
- `Content-Type: application/json`
- `Idempotency-Key: <unique-key>` (Required)

**Request Body:**

```json
{
  "eventId": 1,
  "seatIds": [1, 2, 3]
}
```

**Response (200 OK):**

```json
{
  "id": 1,
  "orderId": "ORD-abc123-def456",
  "userId": 5,
  "eventId": 1,
  "subtotal": 7125.00,
  "tax": 356.25,
  "total": 7481.25,
  "status": "CONFIRMED",
  "createdAt": "2025-11-09T10:30:00",
  "tickets": [
    {
      "id": 1,
      "ticketNumber": "TKT-xyz789",
      "eventId": 1,
      "seatId": 1,
      "seatNumber": "A-12",
      "price": 2500.00,
      "createdAt": "2025-11-09T10:30:00"
    },
    {
      "id": 2,
      "ticketNumber": "TKT-xyz790",
      "eventId": 1,
      "seatId": 2,
      "seatNumber": "A-13",
      "price": 2500.00,
      "createdAt": "2025-11-09T10:30:00"
    }
  ]
}
```

**cURL Example:**

```bash
curl -X POST http://localhost:8084/api/v1/orders \
  -H "Authorization: Bearer YOUR_JWT_TOKEN" \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: ORDER-$(date +%s)" \
  -d '{
    "eventId": 1,
    "seatIds": [1, 2, 3]
  }'
```

**Order Creation Workflow:**

1. Validate event is ON_SALE (catalog service)
2. Reserve seats (seating service)
3. Process payment (payment service)
4. If payment succeeds:
   - Allocate seats (seating service)
   - Create order record
   - Generate tickets
   - Return order with tickets
5. If payment fails:
   - Release seats (seating service)
   - Return error

---

### 2. **Get Order by ID**

```http
GET /api/v1/orders/{id}
```

**Headers:**

- `Authorization: Bearer <JWT_TOKEN>`

**Response (200 OK):**

```json
{
  "id": 1,
  "orderId": "ORD-abc123-def456",
  "userId": 5,
  "eventId": 1,
  "subtotal": 7125.00,
  "tax": 356.25,
  "total": 7481.25,
  "status": "CONFIRMED",
  "createdAt": "2025-11-09T10:30:00",
  "tickets": [...]
}
```

**cURL Example:**

```bash
curl -X GET http://localhost:8084/api/v1/orders/1 \
  -H "Authorization: Bearer YOUR_JWT_TOKEN"
```

---

### 3. **Get Order by Order ID**

```http
GET /api/v1/orders/order/{orderId}
```

**Headers:**

- `Authorization: Bearer <JWT_TOKEN>`

**Response (200 OK):**

```json
{
  "id": 1,
  "orderId": "ORD-abc123-def456",
  "userId": 5,
  "eventId": 1,
  "subtotal": 7125.00,
  "tax": 356.25,
  "total": 7481.25,
  "status": "CONFIRMED",
  "createdAt": "2025-11-09T10:30:00",
  "tickets": [...]
}
```

**cURL Example:**

```bash
curl -X GET http://localhost:8084/api/v1/orders/order/ORD-abc123-def456 \
  -H "Authorization: Bearer YOUR_JWT_TOKEN"
```

---

### 4. **Cancel Order**

```http
PUT /api/v1/orders/{id}/cancel
```

**Headers:**

- `Authorization: Bearer <JWT_TOKEN>`

**Response (200 OK):**

```json
{
  "id": 1,
  "orderId": "ORD-abc123-def456",
  "userId": 5,
  "eventId": 1,
  "subtotal": 7125.00,
  "tax": 356.25,
  "total": 7481.25,
  "status": "CANCELLED",
  "createdAt": "2025-11-09T10:30:00",
  "tickets": [...]
}
```

**cURL Example:**

```bash
curl -X PUT http://localhost:8084/api/v1/orders/1/cancel \
  -H "Authorization: Bearer YOUR_JWT_TOKEN"
```

**Cancel Workflow:**

1. Validate order exists and is CONFIRMED
2. Refund payment (payment service)
3. Release seats (seating service)
4. Update order status to CANCELLED
5. Return updated order

---

### 5. **Health Check** (No Auth Required)

```http
GET /actuator/health
```

**Response (200 OK):**

```json
{
  "status": "UP",
  "components": {
    "db": {
      "status": "UP"
    }
  }
}
```

**cURL Example:**

```bash
curl http://localhost:8084/actuator/health
```

---

## Order Status

| Status      | Description                           |
| ----------- | ------------------------------------- |
| `PENDING`   | Order initiated, payment in progress  |
| `CONFIRMED` | Payment successful, tickets issued    |
| `FAILED`    | Payment failed                        |
| `CANCELLED` | Order cancelled, refund processed     |

## Idempotency

The Order Service supports idempotent operations using the `Idempotency-Key` header:

- Same key + same request = returns existing order (no duplicate)
- Prevents accidental double bookings
- Keys should be unique per order attempt

**Example:**

```bash
# First request - creates order
curl -X POST http://localhost:8084/api/v1/orders \
  -H "Idempotency-Key: UNIQUE-KEY-123" \
  -d '{"eventId":1,"seatIds":[1,2]}'

# Second request with same key - returns existing order
curl -X POST http://localhost:8084/api/v1/orders \
  -H "Idempotency-Key: UNIQUE-KEY-123" \
  -d '{"eventId":1,"seatIds":[1,2]}'
```

## Inter-Service Communication

The Order Service acts as an orchestrator, communicating with:

```
Order Service (Orchestrator)
    ↓
    ├── Catalog Service (validate event)
    ├── Seating Service (reserve/allocate/release seats)
    └── Payment Service (process payment/refund)
```

All inter-service calls use JWT token forwarding for authentication.

## Security Features

- **JWT Authentication**: All endpoints require valid JWT tokens
- **Token Forwarding**: Passes JWT to downstream services
- **Idempotency**: Prevents duplicate orders
- **Validation**: Request body validation using Bean Validation
- **Transaction Rollback**: Automatic seat release on payment failure

## API Documentation

### Swagger UI

Access interactive API documentation at:

```
http://localhost:8084/swagger-ui.html
```

### OpenAPI Specification

Get the OpenAPI JSON specification at:

```
http://localhost:8084/v3/api-docs
```

## Database Schema

### Orders Table

```sql
CREATE TABLE orders (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  order_id VARCHAR(100) NOT NULL UNIQUE,
  idempotency_key VARCHAR(255) UNIQUE,
  user_id BIGINT NOT NULL,
  event_id BIGINT NOT NULL,
  subtotal DECIMAL(10,2) NOT NULL,
  tax DECIMAL(10,2) NOT NULL,
  total DECIMAL(10,2) NOT NULL,
  status ENUM('PENDING','CONFIRMED','FAILED','CANCELLED') NOT NULL,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_user (user_id),
  INDEX idx_event (event_id),
  INDEX idx_status (status)
);
```

### Tickets Table

```sql
CREATE TABLE tickets (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  ticket_number VARCHAR(100) NOT NULL UNIQUE,
  order_id VARCHAR(100) NOT NULL,
  event_id BIGINT NOT NULL,
  seat_id BIGINT NOT NULL,
  seat_number VARCHAR(50) NOT NULL,
  price DECIMAL(10,2) NOT NULL,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY (order_id) REFERENCES orders(order_id) ON DELETE CASCADE,
  INDEX idx_order (order_id),
  INDEX idx_event (event_id)
);
```

## Monitoring

### Health Checks

- **Endpoint**: `/actuator/health`
- **Interval**: 30 seconds (in Docker)
- **Checks**: Database connectivity, disk space, ping

### Logs

Application logs include:

- Order creation events
- Payment processing status
- Seat reservation/allocation events
- Cancellation operations
- Inter-service communication errors

## Quick Start Example

```bash
# 1. Build the service
mvn clean package

# 2. Run the service
java -jar target/order-service-1.0.0.jar

# 3. Get JWT token
TOKEN=$(curl -s -X POST http://localhost:8081/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"user@example.com","password":"password123"}' | jq -r '.token')

# 4. Find available seats
curl -X GET "http://localhost:8083/api/v1/seats?eventId=3&status=AVAILABLE" \
  -H "Authorization: Bearer $TOKEN" | jq '.[0:2] | .[].id'

# 5. Create order
curl -X POST http://localhost:8084/api/v1/orders \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: ORDER-$(date +%s)" \
  -d '{
    "eventId": 3,
    "seatIds": [518, 417]
  }' | jq '.'

# 6. Get order details
curl -X GET http://localhost:8084/api/v1/orders/1 \
  -H "Authorization: Bearer $TOKEN" | jq '.'
```

## Error Handling

### Common Errors

| Error                                | Cause                          | Solution                         |
| ------------------------------------ | ------------------------------ | -------------------------------- |
| `Event is not available for purchase`| Event status is not ON_SALE    | Use event with ON_SALE status    |
| `Seat X is not available`            | Seat already reserved/sold     | Select different seats           |
| `Payment failed`                     | Payment service error          | Retry with new idempotency key   |
| `Order already has a reservation`    | Duplicate reservation attempt  | Check existing order             |

## Related Services

- **User Service** (8081): Provides authentication tokens
- **Catalog Service** (8082): Event validation
- **Seating Service** (8083): Seat management
- **Payment Service** (8085): Payment processing

---

**Version**: 1.0.0  
**Port**: 8084

