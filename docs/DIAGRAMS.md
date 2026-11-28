# Diagrams

How the app fits together, drawn in [Mermaid](https://mermaid.js.org/) so GitHub shows them as pictures. In VS Code, the "Markdown Preview Mermaid Support" extension does the same.

Keep these in step with the code (see CLAUDE.md). Each section names what it is drawn from:

| Diagram | Update it when you change |
|---|---|
| [System overview](#system-overview) | the app's parts: a new client, job or outside service |
| [Backend classes](#backend-classes) | a controller or service, or which service another one uses |
| [Domain model](#domain-model) | an entity (`@Entity` class) or an enum in `common/Enums` |
| [A caddie's day](#a-caddies-day) | `QueueStatus`, or what moves a caddie between statuses |
| [Calling a caddie](#calling-a-caddie) | `AssignmentService` call / send out / no reply / back in |
| [Database](#database) | a Flyway migration that adds or changes a table or column |

## System overview

*UML component diagram.* One Expo codebase runs on the caddies' phones and in the admin's browser. Every request carries a login token (JWT), passes through `JwtAuthFilter`, then goes controller → service → repository → MySQL. Two scheduled jobs run without anyone pressing a button.

```mermaid
flowchart LR
  subgraph clients["Expo app (mobile/)"]
    phone["Caddie's phone<br/>Today, Club list, Not coming in,<br/>Report issue, History"]
    browser["Admin's PC or tablet (web build)<br/>Board, Caddies, Inbox,<br/>Attendance, Admins"]
  end
  client["api/client.ts<br/>adds the login token"]
  subgraph backend["Spring Boot backend (backend/)"]
    filter["JwtAuthFilter<br/>who is asking?"]
    ctrl["Controllers<br/>URLs and request checks"]
    svc["Services<br/>the rules"]
    repo["Repositories and JdbcTemplate<br/>SQL"]
    jobs["Scheduled jobs<br/>4pm club list update<br/>3:30am data retention"]
  end
  db[("MySQL 8<br/>in Docker")]
  push["Expo push service"]

  phone --> client
  browser --> client
  client -->|"HTTPS + JWT, refreshes every 10 s"| filter
  filter --> ctrl --> svc --> repo --> db
  jobs --> svc
  svc -->|"You're up!"| push
  push -.-> phone
```

## Backend classes

*UML class diagram, dependencies.* Arrows mean "uses". All ordering rules live in `QueueService`, which touches no database and no clock, so it is easy to test. Everything an admin changes goes through `AuditLog`.

```mermaid
classDiagram
  direction LR
  class BoardController {
    <<RestController>>
    /api/admin/board, /api/admin/loops
  }
  class AvailabilityController {
    <<RestController>>
    /api/availability
  }
  class QueueController {
    <<RestController>>
    /api/queue, /api/admin/board
  }
  class CaddieAdminController {
    <<RestController>>
    /api/admin/caddies
  }
  class AuthController {
    <<RestController>>
    /api/auth
  }
  class AbsenceController {
    <<RestController>>
    /api/absences
  }
  class AssignmentService {
    +call()
    +sendOut()
    +noReply()
    +backIn()
    +moveInLine()
    +addBag()
    +changeBagType()
    +markDoubleLoop()
  }
  class AvailabilityService {
    +checkIn()
    +changeStatus()
    +checkOut()
    +acceptCall()
    +backIn()
  }
  class QueueQueryService {
    +myDay()
    +clubList()
    +board()
  }
  class QueueService {
    <<pure rules>>
    +ordered()
    +applyManualMoves()
    +withOutOnCourse()
    +lineNumbers()
    +newCaddiePosition()
  }
  class ClubListRecalculation {
    <<4pm job>>
    +recalculate(day)
  }
  class CaddieService {
    +create()
    +edit()
    +moveInClubList()
    +markLeft()
    +bringBack()
  }
  class AuthService {
    +login()
    +setPassword()
    +renew()
  }
  class AbsenceService {
    +request()
    +cancel()
    +decide()
  }
  class BagCounts {
    <<SQL>>
    +perCaddie()
    +perCaddiePerDay()
    +total()
  }
  class AuditLog {
    +record()
  }
  class NotificationService {
    +caddieCalled()
  }
  class JwtService {
    +createToken()
    +parse()
  }
  class GeoFence {
    +check(lat, lon)
  }

  BoardController --> AssignmentService
  BoardController --> QueueQueryService
  AvailabilityController --> AvailabilityService
  AvailabilityController --> QueueQueryService
  QueueController --> QueueQueryService
  QueueController --> ClubListRecalculation
  CaddieAdminController --> CaddieService
  AuthController --> AuthService
  AbsenceController --> AbsenceService
  AvailabilityService --> AssignmentService : backIn
  AvailabilityService --> GeoFence
  QueueQueryService --> QueueService
  QueueQueryService --> BagCounts
  ClubListRecalculation --> QueueService
  ClubListRecalculation --> BagCounts
  CaddieService --> QueueService
  CaddieService --> AuditLog
  AssignmentService --> AuditLog
  AssignmentService --> NotificationService
  AbsenceService --> AuditLog
  AuthService --> JwtService
```

Not shown, to keep it readable: `IssueController` → `IssueReports`, `AttendanceController` → `AttendanceReport`, `HistoryController` → `HistoryService`, `AdminAccountController` → `AdminAccounts`, and the nightly `DataRetention` job.

## Domain model

*UML class diagram, JPA entities.* A `User` is a login; a `Caddie` adds grade, priority and club list place to it. Changes go through methods like `call()` or `sendOut()` rather than setters, so each state change happens in one place.

```mermaid
classDiagram
  class User {
    Long id
    String name
    String phone
    Role role
    boolean active
    boolean mustChangePassword
    int tokenVersion
    +markLeft()
    +markReturned()
    +changePassword(hash)
    +resetToSetupCode(hash, expires)
  }
  class Caddie {
    Long id
    Grade grade
    boolean priority
    int listPosition
    +changeGrade(grade, priority)
  }
  class QueueEntry {
    LocalDate date
    QueueStatus status
    Integer manualPosition
    BagType calledBagType
    int missedCalls
    +call(bag, at)
    +sendOut()
    +missCall()
    +backIn()
    +moveTo(lineNumber)
  }
  class Loop {
    LocalDate date
    BagType bagType
    boolean doubleLoop
    LocalDateTime sentOutAt
    LocalDateTime returnedAt
    +bags() int
    +changeBagType(bag)
    +markDoubleLoop(on)
    +markReturned(at)
  }
  class Absence {
    LocalDate date
    String reason
    Boolean approved
    +decide(approve, admin, at)
  }
  class Role {
    <<enumeration>>
    CADDIE
    ADMIN
  }
  class Grade {
    <<enumeration>>
    SINGLE
    DOUBLE
    JUNIOR
  }
  class QueueStatus {
    <<enumeration>>
    OFF
    AVAILABLE
    FOOD
    BACK_LATER
    CALLED
    OUT
  }
  class BagType {
    <<enumeration>>
    SINGLE
    DOUBLE
  }

  Caddie "1" --> "1" User : user
  QueueEntry "*" --> "1" Caddie : one per day
  Loop "*" --> "1" Caddie : carried by
  Loop "*" --> "1" User : assignedBy
  Absence "*" --> "1" Caddie : asked by
  Absence "*" --> "0..1" User : decidedBy
  User ..> Role
  Caddie ..> Grade
  QueueEntry ..> QueueStatus
  Loop ..> BagType
```

## A caddie's day

*UML state diagram of `queue_entries.status`.* Available, getting food and will be back all keep the caddie's place in line: they switch between them freely, and the admin can call them from any of the three.

```mermaid
stateDiagram-v2
  direction LR
  [*] --> Waiting : I'm here (GPS check)
  state Waiting {
    AVAILABLE --> FOOD : Getting food
    FOOD --> AVAILABLE : Available
    AVAILABLE --> BACK_LATER : Will be back (time estimate)
    BACK_LATER --> AVAILABLE : Available
  }
  Waiting --> CALLED : Admin calls, single or double (push sent)
  CALLED --> CALLED : Caddie taps On my way
  CALLED --> OUT : Admin taps Sent out (bag is counted now)
  CALLED --> Waiting : Admin taps No reply (missed calls + 1)
  OUT --> Waiting : Back in (caddie or admin)
  Waiting --> OFF : Finished for today
  OFF --> Waiting : I'm here again
  OFF --> [*]
```

## Calling a caddie

*UML sequence diagram.* From the admin tapping Call to the caddie coming back. The row lock (`SELECT ... FOR UPDATE`) makes a second admin wait instead of calling the same caddie twice.

```mermaid
sequenceDiagram
  autonumber
  actor Admin as Admin (board)
  participant BC as BoardController
  participant AS as AssignmentService
  participant DB as MySQL
  participant Push as Expo push
  actor Caddie as Caddie app

  Admin->>BC: POST /admin/board/{id}/call (bagType)
  BC->>AS: call(adminId, caddieId, bagType)
  AS->>DB: lock today's queue_entries row (FOR UPDATE)
  AS->>DB: status = CALLED, write audit_log CALL
  AS--)Push: "You're up!" (background thread)
  BC-->>Admin: updated board
  Push--)Caddie: notification (installed app only)
  Caddie->>Caddie: checks /queue/me every 10 s, shows You're up!
  Caddie->>DB: POST /availability/on-my-way (call accepted)

  alt Caddie turns up
    Admin->>BC: POST .../send-out
    BC->>AS: sendOut()
    AS->>DB: insert loops row (the bag counts from now), status = OUT
    Note over Caddie,DB: later
    Caddie->>DB: POST /availability/back-in
    DB-->>Caddie: status = AVAILABLE, loop.returned_at set
  else No reply
    Admin->>BC: POST .../no-reply
    BC->>AS: noReply()
    AS->>DB: status = AVAILABLE, missed_calls + 1 (keeps their place)
  end
```

## Database

*Entity relationship diagram (ERD)* of the MySQL tables after all Flyway migrations (up to V11). PK is the primary key, FK points at another table, UK must be unique; crow's feet mean "many".

- `queue_entries` and `attendance` have one row per caddie per day (unique on caddie and date).
- Bag totals are never stored. They are always summed from `loops`, so they can't drift out of step.
- `club_list_snapshots` links to nothing. It records which loops the 4pm update counted, through `max_loop_id`.

```mermaid
erDiagram
  users ||--o| caddies : "caddie login"
  caddies ||--o{ queue_entries : "today's status"
  caddies ||--o{ attendance : "days worked"
  caddies ||--o{ loops : carries
  users ||--o{ loops : "assigned by"
  caddies ||--o{ absences : requests
  users |o--o{ absences : "decided by"
  caddies ||--o{ issue_reports : reports
  users |o--o{ issue_reports : "resolved by"
  users ||--o{ audit_log : "admin action"

  users {
    bigint id PK
    varchar name
    varchar phone UK "login name"
    varchar role "CADDIE or ADMIN"
    boolean active
    varchar password_hash
    boolean must_change_password
    int token_version
    datetime setup_code_expires_at
    varchar push_token
    varchar push_provider
    datetime created_at
    datetime left_at
  }
  caddies {
    bigint id PK
    bigint user_id FK "unique"
    varchar grade "SINGLE DOUBLE JUNIOR"
    boolean is_priority
    int list_position "1 = top"
  }
  queue_entries {
    bigint id PK
    date date
    bigint caddie_id FK
    varchar status
    int manual_position
    datetime checked_in_at
    datetime back_at
    varchar called_bag_type
    datetime called_at
    datetime call_accepted_at
    int missed_calls
    datetime updated_at
  }
  attendance {
    bigint id PK
    bigint caddie_id FK
    date date
    datetime checked_in_at
    datetime checked_out_at
  }
  loops {
    bigint id PK
    bigint caddie_id FK
    date date
    varchar bag_type "SINGLE or DOUBLE"
    boolean double_loop
    time tee_time
    datetime called_at
    datetime accepted_at "sent out at"
    datetime returned_at
    bigint assigned_by FK
  }
  absences {
    bigint id PK
    bigint caddie_id FK
    date date
    varchar reason
    datetime submitted_at
    boolean approved "null = waiting"
    bigint decided_by FK
    datetime decided_at
  }
  issue_reports {
    bigint id PK
    bigint caddie_id FK
    varchar type
    int hole
    varchar message
    varchar status "OPEN or RESOLVED"
    bigint resolved_by FK
    datetime resolved_at
    datetime created_at
  }
  audit_log {
    bigint id PK
    bigint admin_id FK
    varchar action
    json before_state
    json after_state
    datetime created_at
  }
  club_list_snapshots {
    bigint id PK
    datetime taken_at
    date counts_up_to
    bigint max_loop_id
  }
```
