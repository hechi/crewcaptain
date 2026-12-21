# Architecture Guide — Hexagonal DDD

This document describes the **target package structure** for the CrewCaptain API backend and guides future refactoring of domain aggregates into sub-packages.

## Current Package Layout (After Phase 0+1)

```
com.peoplemanager/
├── domain/                              ← Pure domain models (no Spring/JPA)
│   ├── *.kt                             ← Entities, VOs, Enums, Data classes
│   └── service/                         ← Domain services (pure logic)
│       ├── CsvParser.kt
│       ├── MarkdownExportFormatter.kt
│       └── ReviewPacketFormatter.kt
│
├── application/                         ← Use-case orchestration
│   ├── *Service.kt                      ← Application services (use cases)
│   ├── commands/                        ← Command objects (write operations)
│   ├── queries/                         ← Query objects (read operations)
│   └── port/
│       ├── input/                       ← Input Ports (CommandPort, QueryPort interfaces)
│       └── output/                      ← Output Ports (Repository interfaces, AI, Encryption)
│
└── adapters/                            ← Infrastructure implementations
    ├── ai/                              ← LLM/AI external service adapter
    ├── auth/                            ← Security config, JWT, user provisioning
    ├── encryption/                      ← AES-GCM encryption adapter
    ├── metrics/                         ← Prometheus metrics adapter
    ├── persistence/                     ← JPA entities + repository adapters
    ├── scheduler/                       ← Notification scheduler
    └── web/                             ← REST controllers
        └── dto/                         ← Request/Response DTOs
```

## Target Sub-Package Structure (Future Phases)

Once domain aggregates are migrated to sub-packages:

```
com.peoplemanager/
├── domain/
│   ├── model/
│   │   ├── shared/                      ← ValueObjects.kt (IDs, shared enums)
│   │   ├── person/                      ← Person, PinnedRememberItem, StickyNoteColor
│   │   ├── oneonone/                    ← OneOnOneSeries, OneOnOneEntry, AgendaItem
│   │   ├── actionitem/                  ← ActionItem
│   │   ├── pdp/                         ← PdpGoal, PdpUpdate
│   │   ├── kudos/                       ← Kudos
│   │   ├── quicknote/                   ← QuickNote
│   │   ├── notification/                ← Notification
│   │   ├── workspace/                   ← Workspace
│   │   ├── strategy/                    ← StrategyGoal, StrategyGoalPdpGoalLink
│   │   ├── user/                        ← User, UserSettings
│   │   └── gamification/                ← GamificationStats, DashboardData
│   ├── service/                         ← Domain services
│   └── event/                           ← Domain events (future)
│
├── application/
│   ├── port/
│   │   ├── input/                       ← Input Ports (use case interfaces)
│   │   └── output/                      ← Output Ports (repository + external)
│   ├── usecase/                         ← Service implementations (future rename)
│   ├── commands/                        ← Command objects (DTO for write)
│   └── queries/                         ← Query objects (DTO for read)
│
└── adapters/                            ← (unchanged)
```

## Architecture Rules (Enforced by ArchUnit)

The following rules are programmatically enforced by `HexagonalArchitectureTest`:

| Rule | Description |
|------|-------------|
| Domain isolation | `domain` must NOT depend on `application` or `adapters` |
| Domain purity | `domain` must NOT depend on Spring or JPA |
| Application isolation | `application` must NOT depend on `adapters` |
| Input port purity | `port.input` must NOT depend on `port.output` |
| Port purity | Neither `port.input` nor `port.output` may depend on `adapters` |
| Domain service purity | `domain.service` must NOT depend on `application`, `adapters`, or Spring |
| Adapter isolation | `web` must NOT depend on `persistence`; `persistence` must NOT depend on `web` |
| No cycles | No circular dependencies between top-level packages |

## Aggregate Notes

Notable domain invariants worth knowing when touching these aggregates:

- **ActionItem** — `personId` is **nullable**. A `null` person denotes a manager's own
  (person-less) TODO, typically created by converting a self-assigned quick note. Person-less
  items are reached through the user-scoped repository finders (`findByIdAndUserId` /
  `deleteByIdAndUserId`) and the cross-person `/api/v1/action-items` endpoints rather than the
  per-person (`/api/v1/persons/{personId}/action-items`) routes. Person-oriented features
  (follow-up notifications, the triage queue) intentionally skip person-less items. An item
  converted from a quick note carries an optional `originatingQuickNoteId` backlink (alongside
  `originatingEntryId` for items raised from a 1:1); the FK is `ON DELETE SET NULL`.
- **QuickNote** — carries an optional `tag` (≤30 chars) and the invariant that a note cannot be
  both `selfAssigned` and assigned to a `personId`. Converting a self-assigned note yields a
  person-less ActionItem and leaves the note person-less (the invariant is preserved). A
  `displayOrder: Int` field drives the manual ordering of a manager's **personal
  (self-assigned) notes**: lower values sort higher, with `createdAt DESC` as the tie-breaker,
  so newly created personal notes land on top (they are inserted just above the current minimum
  order). Reordering comes in two flavors, both over the user's self-assigned INBOX list: a
  single-step **swap** with the adjacent neighbor (`QuickNoteService.moveQuickNote`, exposed as
  `POST /quick-notes/{id}/move` with an `UP`/`DOWN` direction — the ↑/↓ buttons), and an
  **absolute reposition** (`QuickNoteService.reorderQuickNote`, exposed as
  `POST /quick-notes/{id}/reorder` with a 0-based `targetIndex` — drag-and-drop) which removes
  the note from its slot, reinserts it at the clamped destination, and renumbers the list
  contiguously, persisting only the notes whose order actually changed. Like every other
  quick-note operation both are strictly `userId`-scoped: the target is loaded via
  `findByIdAndUserId` (a foreign note surfaces as 404) and both the ordered-list lookup
  (`findSelfAssignedOrdered`) and the new-note top-placement (`findMinSelfAssignedDisplayOrder`)
  are user-scoped. A no-op move (already at the top/bottom) or a drop on the current position
  writes nothing. `displayOrder` is a non-encrypted, additive column (`V20251028120000`).

## Directory & API keys

- **Filter chains** (`SecurityConfig`): public feedback (order 0), actuator (1), **directory (2)**, and the JWT-only chain for everything else (3). The directory chain matches only `/api/v1/directory` and below. It accepts the normal JWT (`ROLE_USER`, no scope check) or `Authorization: Bearer ccp_…` handled by `ApiKeyAuthenticationFilter`, which is not a Spring bean and is added to that chain only, so a key can never authenticate another path. The JWT decoder on that chain ignores `ccp_` tokens so they reach the key filter. On every other path a `ccp_` token fails JWT decoding with `401`. The key principal (`ApiKeyAuthenticationToken`) carries `ROLE_API_KEY` plus `SCOPE_directory:read` and exposes the owner as a `UserId`, so `AuthenticatedUser.getUserId()` works for both.
- **ApiKey aggregate** (`domain/ApiKey.kt`, `domain/service/ApiKeyMaterial.kt`): key = `ccp_` + 32 `SecureRandom` bytes, base64url; only the SHA-256 hex is stored (`api_keys.key_hash`, unique) plus the first 8 characters as `key_prefix`. `ApiKeyService` implements the command, query and authentication input ports; lookup is by hash, then a constant-time hash comparison, then `revoked_at` and `expires_at`. `last_used_at` is written at most once per minute (an in-memory check plus a conditional `UPDATE`). A per-key in-memory rate limiter (`ApiKeyRateLimiter`) runs after authentication. Limit: 10 active keys per user. A per-address `FailedAttemptLimiter` counts invalid-key attempts (by `remoteAddr`, not the spoofable `X-Forwarded-For`) and answers `429` before any database lookup once the address is over the limit.
- **Directory read model**: `DirectoryEntry` (domain) is filled by a column-only JPQL projection (`DirectoryRow`) in `JpaDirectoryRepositoryAdapter`, so morale, remember items, tags and notes are never loaded. Ordering is `updatedAt, id`; `updatedSince` (inclusive) is compared against `updatedAt` and `deletedAt`. Soft delete sets `updated_at = deleted_at`, which is what makes removals show up in an incremental sync. Index: `idx_persons_user_updated_at`.
- **Audit**: `AuditEntityType.API_KEY` with `CREATE` and `REVOKE`; entries hold the label, never the key or hash.
- User deactivation does not exist; deleting a user cascades to `api_keys` (`ON DELETE CASCADE`).

## Migration Playbook: Moving an Aggregate to Sub-Packages

To move an aggregate (e.g., `ActionItem`) into `domain/model/actionitem/`:

### Step 1: Create the target package
```bash
mkdir -p src/main/kotlin/com/peoplemanager/domain/model/actionitem
```

### Step 2: Move the file
```bash
cp src/main/kotlin/com/peoplemanager/domain/ActionItem.kt \
   src/main/kotlin/com/peoplemanager/domain/model/actionitem/ActionItem.kt
```

### Step 3: Update the package declaration
```kotlin
// Old:
package com.peoplemanager.domain

// New:
package com.peoplemanager.domain.model.actionitem

import com.peoplemanager.domain.model.shared.*  // For IDs, enums
```

### Step 4: Update all imports
```bash
find src -name "*.kt" -exec sed -i \
  's/import com\.peoplemanager\.domain\.ActionItem/import com.peoplemanager.domain.model.actionitem.ActionItem/g' {} +
```

### Step 5: Handle same-package references
Files still in `com.peoplemanager.domain` that used `ActionItem` without an import now need:
```kotlin
import com.peoplemanager.domain.model.actionitem.ActionItem
```

### Step 6: Compile and test
```bash
./gradlew compileKotlin compileTestKotlin test
```

### Step 7: Delete old file
```bash
rm src/main/kotlin/com/peoplemanager/domain/ActionItem.kt
```

## Key Design Decisions

1. **`Page`/`Pageable` kept in output ports** — Spring Data's Page/Pageable are used in repository interfaces. While technically a framework leak, replacing them with custom abstractions adds complexity with no practical benefit for this project size.

2. **`@Service`/`@Transactional` kept on application services** — These are marker annotations that enable Spring's classpath scanning. Removing them requires explicit `@Bean` configuration with no architectural improvement.

3. **Repository interfaces in `application/port/output/`** — Not in `domain/` because they sometimes reference Spring's Page type. Keeping them in the application layer's output port section is consistent with hexagonal semantics (they define what the application needs from infrastructure).

4. **Flat domain for now, sub-packages as future work** — The domain layer has no framework leakage. Sub-packaging is purely organizational. The ArchUnit tests enforce boundaries regardless of physical package structure.
