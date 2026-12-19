# Diagrams

## ER diagram

```mermaid
erDiagram
    customer ||--o{ account : owns
    bank_transaction ||--o{ transaction_audit : "audited by"
    bank_transaction ||--o{ failed_transaction : "failure detail"
    account |o..o{ bank_transaction : "source or destination (logical link, no FK)"

    customer {
        varchar customer_id PK
        varchar name
        varchar contact
        timestamp created_at
    }
    account {
        varchar account_id PK
        varchar customer_id FK
        decimal balance
        enum status
    }
    bank_transaction {
        bigint id PK
        varchar transaction_id UK
        enum type
        varchar source_account
        varchar destination_account
        decimal amount
        enum status
        varchar reason
        varchar error_category
        timestamp created_at
    }
    transaction_audit {
        bigint audit_id PK
        varchar transaction_id FK
        timestamp event_time
        varchar thread_name
        varchar operation
        varchar result
        int duration_ms
    }
    failed_transaction {
        bigint id PK
        varchar transaction_id FK
        varchar error_category
        varchar reason
        timestamp created_at
    }
```

## Architecture diagram

```mermaid
flowchart TD
    UI["Browser UI<br/>frontend/index.html"] -->|HTTP JSON| C
    TOOLS["curl and JUnit tests"] -->|HTTP or direct calls| C

    subgraph App["Spring Boot application (port 8080)"]
        C["Controllers<br/>Account, Transaction, Report, Benchmark, Test"]
        S["Services<br/>TransactionService, AccountService, BenchmarkService"]
        R["Repositories (JdbcTemplate)<br/>Account, Transaction, Report"]
        POOL["HikariCP connection pool (max 20)"]
        EH["GlobalExceptionHandler<br/>JSON error responses"]
        LOG["SLF4J + Logback<br/>txnId in every log line, file logs/banktx.log"]
    end

    DB[("MySQL 8 database banktx")]

    C --> S --> R --> POOL --> DB
    C -.-> EH
    S -.-> LOG
```