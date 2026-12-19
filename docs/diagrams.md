\# Diagrams



\## ER diagram



```mermaid

erDiagram

&#x20;   customer ||--o{ account : owns

&#x20;   bank\_transaction ||--o{ transaction\_audit : "audited by"

&#x20;   bank\_transaction ||--o{ failed\_transaction : "failure detail"

&#x20;   account |o..o{ bank\_transaction : "source or destination (logical link, no FK)"



&#x20;   customer {

&#x20;       varchar customer\_id PK

&#x20;       varchar name

&#x20;       varchar contact

&#x20;       timestamp created\_at

&#x20;   }

&#x20;   account {

&#x20;       varchar account\_id PK

&#x20;       varchar customer\_id FK

&#x20;       decimal balance

&#x20;       enum status

&#x20;   }

&#x20;   bank\_transaction {

&#x20;       bigint id PK

&#x20;       varchar transaction\_id UK

&#x20;       enum type

&#x20;       varchar source\_account

&#x20;       varchar destination\_account

&#x20;       decimal amount

&#x20;       enum status

&#x20;       varchar reason

&#x20;       varchar error\_category

&#x20;       timestamp created\_at

&#x20;   }

&#x20;   transaction\_audit {

&#x20;       bigint audit\_id PK

&#x20;       varchar transaction\_id FK

&#x20;       timestamp event\_time

&#x20;       varchar thread\_name

&#x20;       varchar operation

&#x20;       varchar result

&#x20;       int duration\_ms

&#x20;   }

&#x20;   failed\_transaction {

&#x20;       bigint id PK

&#x20;       varchar transaction\_id FK

&#x20;       varchar error\_category

&#x20;       varchar reason

&#x20;       timestamp created\_at

&#x20;   }

```



\## Architecture diagram



```mermaid

flowchart TD

&#x20;   UI\["Browser UI<br/>frontend/index.html"] -->|HTTP JSON| C

&#x20;   TOOLS\["curl and JUnit tests"] -->|HTTP or direct calls| C



&#x20;   subgraph App\["Spring Boot application (port 8080)"]

&#x20;       C\["Controllers<br/>Account, Transaction, Report, Benchmark, Test"]

&#x20;       S\["Services<br/>TransactionService, AccountService, BenchmarkService"]

&#x20;       R\["Repositories (JdbcTemplate)<br/>Account, Transaction, Report"]

&#x20;       POOL\["HikariCP connection pool (max 20)"]

&#x20;       EH\["GlobalExceptionHandler<br/>JSON error responses"]

&#x20;       LOG\["SLF4J + Logback<br/>txnId in every log line, file logs/banktx.log"]

&#x20;   end



&#x20;   DB\[("MySQL 8 database banktx")]



&#x20;   C --> S --> R --> POOL --> DB

&#x20;   C -.-> EH

&#x20;   S -.-> LOG

```

