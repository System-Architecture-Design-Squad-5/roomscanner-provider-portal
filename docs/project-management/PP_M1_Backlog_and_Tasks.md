# RoomScanner – Provider Portal (PP) · Milestone 1 Product Backlog, Sprint Tasks & Timeline

Deadline: **Fri 4 Dec 2026, 18:00** (internal target: submit 12:00). Design level targeted: **Ultimo** backend (microservices) and **Ultimo** frontend (headless components), which the top rubric bands require.

> ⚠️ **API contract deadline check.** TW-S06 says the contract is due Friday of Week N−2. If 4 Dec is Week 6, that Friday was **20 Nov** (already passed). Publish v1 by **Mon 23 Nov** and confirm the date with your lecturer and the CP team.

## 0. How to use this file

This document is the **reference plan**. It does not create anything on GitHub by itself. The board is filled automatically by `setup_board.sh` in the package (see `README.md`): it creates the repo if needed, sets the 8 Status columns, creates every custom field, and creates all 17 backlog features + 61 tasks with assignees, reviewers, dates, effort, priority, sprint and Definition of Done.

After the script: set the Board view to show columns by Status, and add a Roadmap view on Start date / Due date — that Roadmap **is** the timeline on the board. Section 4 below is the same timeline in document form.

Each issue has three Definition of Done checkboxes for **Completion**, **Review** and **Integration**. Move work through the required stages and check every applicable item before moving it to Done. TW-U02 requires fewer than 10% of Done tasks to be invalid.

The E0–E7 sections below are planning workstreams. On GitHub, each numbered Milestone 1 task belongs to an outcome-based epic through the native parent issue relationship. Open the epic to see its tasks and their progress.

| GitHub epic | Top-level tasks |
|---|---:|
| [Booking & Escrow](https://github.com/System-Architecture-Design-Squad-5/roomscanner-provider-portal/issues/173) | 6 |
| [Room Catalogue, Search & Pricing](https://github.com/System-Architecture-Design-Squad-5/roomscanner-provider-portal/issues/174) | 7 |
| [Provider Identity & Profile](https://github.com/System-Architecture-Design-Squad-5/roomscanner-provider-portal/issues/175) | 3 |
| [Partner Integrations, Ratings & PMS](https://github.com/System-Architecture-Design-Squad-5/roomscanner-provider-portal/issues/176) | 11 |
| [Platform Architecture & Resilience](https://github.com/System-Architecture-Design-Squad-5/roomscanner-provider-portal/issues/177) | 5 |
| [Frontend Architecture & Headless UI](https://github.com/System-Architecture-Design-Squad-5/roomscanner-provider-portal/issues/178) | 5 |
| [Teamwork & Project Governance](https://github.com/System-Architecture-Design-Squad-5/roomscanner-provider-portal/issues/179) | 15 |
| [Milestone 1 Evidence, Report & Interview](https://github.com/System-Architecture-Design-Squad-5/roomscanner-provider-portal/issues/180) | 10 |

## 1. Board structure (created automatically by setup_board.sh)

**Columns (Status field, in this order):** Product Backlog · Sprint Backlog · In Progress · Review · Staging · Deployment · Done · Documentation

| Custom field | Type | Values |
|---|---|---|
| Reviewer | Text (or second assignee) | GitHub username |
| Start date | Date | |
| Due date | Date | |
| Effort (h) | Number | hours |
| Priority | Single select | P0, P1, P2 |
| Sprint | Single select | Sprint 1, Sprint 2, Milestone 2 |
| Area | Single select | Feature, Teamwork, Analysis, API Contract, Data Model, UX/UI, Architecture, Report, Presentation |

**Labels:** `feature` `teamwork` `setup` `charter` `standup` `retro` `documentation` `squad` `contribution` `submission` `peer-review` `analysis` `adr` `api-contract` `data-model` `ux-ui` `frontend` `backend` `architecture` `c4` `security` `integration` `kafka` `performance` `report` `presentation` `bug`

**Views to add:** Board (by Status) · Table (all fields) · Roadmap (Start/Due date) · "My tasks" (filter `assignee:@me`).

**Rules that protect your Teamwork marks**
- Never move a task past *Sprint Backlog* without assignee, reviewer, start, due and effort filled in (TW-S03).
- Link the issue from the PR for repository deliverables. Assign a reviewer alongside the owner in Review. Record reviewer feedback and how the owner addressed it before moving to Staging (TW-M02).
- In *Staging*, verify the work in the Provider Portal deliverable and against any affected Customer Portal or shared artifacts. Resolve mismatches or regressions and link the check. Record when there is no partner dependency.
- Deployment is exempt in Milestone 1. Milestone 2 development must pass deployment verification before Done (TW-U01).
- Commit small and often (diagrams as code: Structurizr DSL / draw.io XML / dbdiagram DBML) so GitHub shows regular activity for everyone (Penalty P1).
- Stand-up records: ≥2 per week, Did/Doing/Blocks for every member, uploaded within 24 h (TW-S04).
- If a member misses a task: reassign a smaller task due within 48 h, then escalate to the Course Coordinator (TW-S07).

## 2. Team roles

| Member | GitHub username | Role | Tasks owned | Effort (h) | Reviews | Rubric areas owned |
|---|---|---|---|---|---|---|
| M1 | `@____` | Team Lead / Scrum Master - Backend (Booking, Payment & Escrow) | 14 | 36.5 | 13 | API Contract, Architecture, Data Model, Report, UX/UI |
| M2 | `@____` | Backend - Identity, Security & Platform Infrastructure | 11 | 29.5 | 11 | API Contract, Architecture, Data Model, Report, UX/UI |
| M3 | `@____` | Backend - Room Catalogue, Search & Data Model Lead | 11 | 28.5 | 13 | API Contract, Architecture, Data Model, Report, UX/UI |
| M4 | `@____` | Frontend Lead - Headless Components & UX | 11 | 28.5 | 12 | API Contract, Architecture, Data Model, Report, UX/UI |
| M5 | `@____` | Integration - Kafka, PMS, Ratings, Events & Squad Liaison | 14 | 30.5 | 12 | API Contract, Architecture, Data Model, Report, UX/UI |

Every member owns at least one Data Model, Architecture, UX/UI and Report task, plus a backend or frontend specialisation — exactly what TW-S07 checks. Because the rubric says *no contribution to the Data Model = 0 for that section*, keep those ownerships even if someone finishes early.

## 3. Product Backlog (features – leave in *Product Backlog* column)

Issue title format: `[PB-xx] <title>` · label `feature` · Sprint = *Milestone 2*. Full bodies are in `issues/PB-xx.md`.

| ID | Feature | Priority | Requirement IDs |
|---|---|---|---|
| PB-01 | Provider registration (local + Google SSO) | P0 | PP-REG-S01..S04, PP-REG-M01..M03, PP-REG-U01..U03 |
| PB-02 | Provider login & session handling | P0 | PP-LOGIN-S01..S02, PP-LOGIN-M01..M04, PP-LOGIN-U01..U06 |
| PB-03 | Provider profile & logo | P1 | PP-PROFILE-S01, PP-PROFILE-M01, PP-PROFILE-U01..U02 |
| PB-04 | Branches, room listings, images & classification | P0 | PP-ROOM-S01..S06, PP-ROOM-M01 |
| PB-05 | Booking workflow lists & workflow archive | P1 | PP-ROOM-M02 |
| PB-06 | Room search service for Customer Portal | P0 | PP-SEARCH-S01..S03, PP-SEARCH-M01..M02, PP-SEARCH-U01..U02, PP-ROOM-U02 |
| PB-07 | Reservations & receptionist approval (Primary Resource) | P0 | PP-BOOK-S01..S02, PP-MONEY-S01 |
| PB-08 | Escrow payment outcomes | P0 | PP-MONEY-U01 (replaces PP-MONEY-M01..M03) |
| PB-09 | Booking service redundancy | P0 | PP-BOOK-U01 |
| PB-10 | Rating statistics display | P1 | PP-RATING-S01, PP-RATING-M01, PP-RATING-U01..U02 |
| PB-11 | Premium discount packages & room policy | P1 | PP-DISCOUNT-S01..S02 |
| PB-12 | PMS subscription & cross-platform access | P1 | PP-PMS-S01, PP-PMS-S02, BE-U09 |
| PB-13 | Regional event notification publication | P1 | PP-EVENT-S01..S02, PP-EVENT-M01, PP-EVENT-U01..U02 |
| PB-14 | Microservice platform infrastructure | P0 | BE-U01..U08 |
| PB-15 | Headless-component frontend architecture | P0 | FE-L01..L05, FE-S03, FE-M01..M03, FE-U01..U02 |
| PB-16 | Partner & cross-ecosystem integration | P0 | INT-M03, INT-U01..U03 |
| PB-17 | Dockerised 5-machine deployment (Milestone 2) | P2 | DEP-M02, DEP-U01..U06 |

<details><summary><b>[PB-01] Provider registration (local + Google SSO)</b> – copy-paste body</summary>

```markdown
**ID:** PB-01  |  **Priority:** P0  |  **Type:** Feature (designed in Milestone 1, built in Milestone 2)
**Requirements:** PP-REG-S01..S04, PP-REG-M01..M03, PP-REG-U01..U03

### Acceptance criteria
- Register with email, phone, country (dropdown), company name, address, password, repeat password - all required
- Duplicate email rejected inside PP
- Activation email sent; password login denied until activated
- Password: >=8 chars, 1 number, 1 special, 1 uppercase (FE + BE)
- Email: local-part@domain, <255 chars, exactly one @, domain has a dot, only alnum/-/_ (FE + BE)
- Phone: valid international dialing code + <13 digits (FE + BE); same format used for phone login
- Google SSO registration prompts for missing fields; SSO account never gets local-password access
- New account saved to the shard chosen by the justified shard key

### Milestone 1 design coverage
- Entities in data model
- Shown in container / component diagrams
- API/topic in contract (if partner-facing)
- Row in traceability matrix (T19)

### Definition of Done
- [ ] **Completion** Trace local registration, activation, SSO missing fields and account shard selection in the Milestone 1 design. For Milestone 2, link the tests against the acceptance criteria and verify the feature in the required Docker deployment.
- [ ] **Review** Check the registration fields, uniqueness and activation rules against the Provider SRS, including incomplete SSO registration. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, match captured identity fields and error states across the registration screens, identity model and auth service. Record the result.
```
</details>

<details><summary><b>[PB-02] Provider login & session handling</b> – copy-paste body</summary>

```markdown
**ID:** PB-02  |  **Priority:** P0  |  **Type:** Feature (designed in Milestone 1, built in Milestone 2)
**Requirements:** PP-LOGIN-S01..S02, PP-LOGIN-M01..M04, PP-LOGIN-U01..U06

### Acceptance criteria
- Login with email OR phone (+ calling code) and password
- Application JWE access token (user ID, role) + longer-lived refresh token for local and SSO
- 5 failed attempts in 60 s across email+phone locks the account; lockout duration & recovery documented
- Logout/expiry revokes token; dedicated Redis checks revocation on every request
- Email->shard (and phone->shard) routing via Redis; no shard broadcast/probing, cache-miss path defined
- Circuit breaker on Login service: fast-fail, probe, resume; 'service unavailable' distinct from 'invalid credentials'

### Milestone 1 design coverage
- Entities in data model
- Shown in container / component diagrams
- API/topic in contract (if partner-facing)
- Row in traceability matrix (T19)

### Definition of Done
- [ ] **Completion** Trace email, phone and SSO login, short-lived JWE access, refresh, lockout, revocation and service recovery in the design. For Milestone 2, link the tests against the acceptance criteria and verify the feature in the required Docker deployment.
- [ ] **Review** Walk through mixed email and phone failures, a routing-cache miss, token expiry and an unavailable login service. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, check that frontend auth states use the same session, Redis and gateway rules as the identity service design. Record the result.
```
</details>

<details><summary><b>[PB-03] Provider profile & logo</b> – copy-paste body</summary>

```markdown
**ID:** PB-03  |  **Priority:** P1  |  **Type:** Feature (designed in Milestone 1, built in Milestone 2)
**Requirements:** PP-PROFILE-S01, PP-PROFILE-M01, PP-PROFILE-U01..U02

### Acceptance criteria
- View/edit permitted account & contact info incl. country; saved values displayed
- Logo upload auto-resized & compressed to team standard size
- Edits persisted in correct shard; shard-key change migrates the full record and login still works

### Milestone 1 design coverage
- Entities in data model
- Shown in container / component diagrams
- API/topic in contract (if partner-facing)
- Row in traceability matrix (T19)

### Definition of Done
- [ ] **Completion** Trace permitted profile edits, logo processing and migration when the account shard key changes in the design. For Milestone 2, link the tests against the acceptance criteria and verify the feature in the required Docker deployment.
- [ ] **Review** Check that profile and logo data remain accessible after a shard move and that login still resolves the right account. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, compare the editable fields and logo reference across the screens, identity and profile models and public provider summary. Record the result.
```
</details>

<details><summary><b>[PB-04] Branches, room listings, images & classification</b> – copy-paste body</summary>

```markdown
**ID:** PB-04  |  **Priority:** P0  |  **Type:** Feature (designed in Milestone 1, built in Milestone 2)
**Requirements:** PP-ROOM-S01..S06, PP-ROOM-M01

### Acceptance criteria
- Create multiple branches; city/country must be inside the squad sub-region
- Create room listings (room + quantity) per branch; list/view/update
- Multiple images per room returned with room details
- Amenities: Free Wifi, Kitchen, Washing Machine, Pets Allowed; provider category: Resort, Hotel, Motel/Hostel, Homestay
- Add/remove fixed amenity/classification assignments
- Delete = move to room archive table, keep identity/references, excluded from active queries; blocked when booking restrictions apply

### Milestone 1 design coverage
- Entities in data model
- Shown in container / component diagrams
- API/topic in contract (if partner-facing)
- Row in traceability matrix (T19)

### Definition of Done
- [ ] **Completion** Trace branch and room creation, images, categories, amenities and the room archive in the design. For Milestone 2, link the tests against the acceptance criteria and verify the feature in the required Docker deployment.
- [ ] **Review** Check the approved locations and categories, multiple images and the blocked archive case. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, verify that a room edit or archive is represented correctly in the Provider model and Customer Portal search response. Record the result.
```
</details>

<details><summary><b>[PB-05] Booking workflow lists & workflow archive</b> – copy-paste body</summary>

```markdown
**ID:** PB-05  |  **Priority:** P1  |  **Type:** Feature (designed in Milestone 1, built in Milestone 2)
**Requirements:** PP-ROOM-M02

### Acceptance criteria
- Booking records shown in workflow lists with newest pending first
- Selected records can be archived from the active workflow (distinct from cancellation/room deletion)

### Milestone 1 design coverage
- Entities in data model
- Shown in container / component diagrams
- API/topic in contract (if partner-facing)
- Row in traceability matrix (T19)

### Definition of Done
- [ ] **Completion** Trace the booking workflow lists with newest pending records first and show how selected records enter the workflow archive. For Milestone 2, link the tests against the acceptance criteria and verify the feature in the required Docker deployment.
- [ ] **Review** Check pending order, allowed archive actions and how cancellation and archive affect different states. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, match shared booking states with Customer Portal and verify that Provider workflow archive leaves the booking history intact. Record the result.
```
</details>

<details><summary><b>[PB-06] Room search service for Customer Portal</b> – copy-paste body</summary>

```markdown
**ID:** PB-06  |  **Priority:** P0  |  **Type:** Feature (designed in Milestone 1, built in Milestone 2)
**Requirements:** PP-SEARCH-S01..S03, PP-SEARCH-M01..M02, PP-SEARCH-U01..U02, PP-ROOM-U02

### Acceptance criteria
- Case-insensitive provider-name substring search by city + room category
- >=4 service filters (single & multiple selection)
- Multi-field Full-Text Search combined with filters using OR semantics
- Lazy-loaded (paginated/cursor) provider results
- Only shards relevant to the search criteria are queried
- CP Kafka request answered on a correlated response channel
- Private account data never returned

### Milestone 1 design coverage
- Entities in data model
- Shown in container / component diagrams
- API/topic in contract (if partner-facing)
- Row in traceability matrix (T19)

### Definition of Done
- [ ] **Completion** Trace city and keyword search, amenity filters, cursor pagination and relevant-shard retrieval in the design. For Milestone 2, link the tests against the acceptance criteria and verify the feature in the required Docker deployment.
- [ ] **Review** Walk through combined filters, a second result page and an unavailable room. Check shared fields against the Provider SRS. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, validate a Customer Portal search and listing example against the agreed Kafka topics, payloads and correlation rules. Record the result.
```
</details>

<details><summary><b>[PB-07] Reservations & receptionist approval (Primary Resource)</b> – copy-paste body</summary>

```markdown
**ID:** PB-07  |  **Priority:** P0  |  **Type:** Feature (designed in Milestone 1, built in Milestone 2)
**Requirements:** PP-BOOK-S01..S02, PP-MONEY-S01

### Acceptance criteria
- Booking-creation service stores authoritative reservation with customer & membership details
- Requested quantity reserved while pending; no auto-expiry; quantity <= adults + children
- Only receptionist approves; customer or receptionist can cancel
- CP notified on booked/cancelled; outcomes returned for CP confirmation email
- Provider & stay-period info supplied for review eligibility (first day of stay)

### Milestone 1 design coverage
- Entities in data model
- Shown in container / component diagrams
- API/topic in contract (if partner-facing)
- Row in traceability matrix (T19)

### Definition of Done
- [ ] **Completion** Trace booking creation and receptionist approval, quantity and role checks, cancellation and review eligibility in the design. For Milestone 2, link the tests against the acceptance criteria and verify the feature in the required Docker deployment.
- [ ] **Review** Walk through pending inventory, approval and cancellation. Check that the reservation stores the agreed customer and membership data. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, compare the reservation ID, shared outcomes and eligibility information with Customer Portal using the contract examples. Record the result.
```
</details>

<details><summary><b>[PB-08] Escrow payment outcomes</b> – copy-paste body</summary>

```markdown
**ID:** PB-08  |  **Priority:** P0  |  **Type:** Feature (designed in Milestone 1, built in Milestone 2)
**Requirements:** PP-MONEY-U01 (replaces PP-MONEY-M01..M03)

### Acceptance criteria
- CP authorizes + captures before receptionist review; failed capture never appears as paid
- Funds held until approval, then released/transferred to provider - no second charge
- On cancellation PP returns held payment (refund) and reports the actual outcome incl. failure cause
- Original payment and refund references preserved

### Milestone 1 design coverage
- Entities in data model
- Shown in container / component diagrams
- API/topic in contract (if partner-facing)
- Row in traceability matrix (T19)

### Definition of Done
- [ ] **Completion** Trace capture before review, release after approval and the actual cancellation refund outcome in the escrow design. For Milestone 2, link the tests against the acceptance criteria and verify the feature in the required Docker deployment.
- [ ] **Review** Check separate payment, transfer and refund references and review the failed capture, release and refund paths. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, walk the Customer Portal payer and Provider beneficiary paths together. Confirm each event, payment state and owner in the contract. Record the result.
```
</details>

<details><summary><b>[PB-09] Booking service redundancy</b> – copy-paste body</summary>

```markdown
**ID:** PB-09  |  **Priority:** P0  |  **Type:** Feature (designed in Milestone 1, built in Milestone 2)
**Requirements:** PP-BOOK-U01

### Acceptance criteria
- At least one redundant booking-service instance
- Primary failure -> requests from PP frontend AND CP automatically served by redundant instance via normal entry points

### Milestone 1 design coverage
- Entities in data model
- Shown in container / component diagrams
- API/topic in contract (if partner-facing)
- Row in traceability matrix (T19)

### Definition of Done
- [ ] **Completion** Show a primary and redundant Booking instance with compatible requests and access to the required booking data. For Milestone 2, link the tests against the acceptance criteria and verify the feature in the required Docker deployment.
- [ ] **Review** Walk both entry points during primary failure and verify the fallback route, state consistency and replay protection. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, check the planned failover path for both Provider frontend REST and Customer Portal Kafka requests. Record the result.
```
</details>

<details><summary><b>[PB-10] Rating statistics display</b> – copy-paste body</summary>

```markdown
**ID:** PB-10  |  **Priority:** P1  |  **Type:** Feature (designed in Milestone 1, built in Milestone 2)
**Requirements:** PP-RATING-S01, PP-RATING-M01, PP-RATING-U01..U02

### Acceptance criteria
- On-demand Kafka request to CP identifying provider + required stats
- Correlated response on separate receive channel; failed requests resent
- Display Overall, Service, Friendliness, Room stats, counts and preset-option %; PP never recomputes

### Milestone 1 design coverage
- Entities in data model
- Shown in container / component diagrams
- API/topic in contract (if partner-facing)
- Row in traceability matrix (T19)

### Definition of Done
- [ ] **Completion** Trace a provider rating request, separate correlated reply and resend rule. Show the required categories, counts and preset-option percentages in the dashboard. For Milestone 2, link the tests against the acceptance criteria and verify the feature in the required Docker deployment.
- [ ] **Review** Check zero-review results, delayed or failed requests and the difference between an authoritative result and an unavailable one. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, validate the Provider display against sample Customer Portal responses and confirm the topics, provider ID and calculation ownership. Record the result.
```
</details>

<details><summary><b>[PB-11] Premium discount packages & room policy</b> – copy-paste body</summary>

```markdown
**ID:** PB-11  |  **Priority:** P1  |  **Type:** Feature (designed in Milestone 1, built in Milestone 2)
**Requirements:** PP-DISCOUNT-S01..S02

### Acceptance criteria
- Receptionist defines multiple packages and selects one policy per room listing
- Policy stays in effect until programme is cancelled
- Calculation, eligibility timing and effect of change/cancel on existing bookings documented

### Milestone 1 design coverage
- Entities in data model
- Shown in container / component diagrams
- API/topic in contract (if partner-facing)
- Row in traceability matrix (T19)

### Definition of Done
- [ ] **Completion** Trace how a receptionist assigns a Premium discount package to a room. Show the eligibility check and how cancellation affects new quotes and existing bookings. For Milestone 2, link the tests against the acceptance criteria and verify the feature in the required Docker deployment.
- [ ] **Review** Check one eligible price example and one canceled-policy case against the agreed rules. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, compare the quoted prices, membership check and applied discount snapshot with the Customer Portal contract and booking model. Record the result.
```
</details>

<details><summary><b>[PB-12] PMS subscription & cross-platform access</b> – copy-paste body</summary>

```markdown
**ID:** PB-12  |  **Priority:** P1  |  **Type:** Feature (designed in Milestone 1, built in Milestone 2)
**Requirements:** PP-PMS-S01, PP-PMS-S02, BE-U09

### Acceptance criteria
- $200/yr subscription via payment sandbox; status & active period on profile
- Cross-platform operations allowed only while subscription active; unentitled access rejected
- Communication with other ecosystems through the PMS over Kafka

### Milestone 1 design coverage
- Entities in data model
- Shown in container / component diagrams
- API/topic in contract (if partner-facing)
- Row in traceability matrix (T19)

### Definition of Done
- [ ] **Completion** Trace the annual PMS subscription payment and active period, entitlement check and shared room operations in the design. For Milestone 2, link the tests against the acceptance criteria and verify the feature in the required Docker deployment.
- [ ] **Review** Check the USD 200 subscription, payment outcomes, expiry and unentitled access. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, compare the entitlement and room flows with Customer Portal and the partner squad's agreed PMS contract or record the outstanding decisions.
```
</details>

<details><summary><b>[PB-13] Regional event notification publication</b> – copy-paste body</summary>

```markdown
**ID:** PB-13  |  **Priority:** P1  |  **Type:** Feature (designed in Milestone 1, built in Milestone 2)
**Requirements:** PP-EVENT-S01..S02, PP-EVENT-M01, PP-EVENT-U01..U02

### Acceptance criteria
- Consume CP favourite event + city info; PP never owns events/favourites
- Publish to CP-created topic: event info, location, top-2 rated providers (price/night, logo URL, type, name, overall rating)
- Immediate if event ongoing/within 2 months; otherwise exactly 2 months before start

### Milestone 1 design coverage
- Entities in data model
- Shown in container / component diagrams
- API/topic in contract (if partner-facing)
- Row in traceability matrix (T19)

### Definition of Done
- [ ] **Completion** Trace publication to the Customer Portal topic with event location and two top-rated providers. Cover immediate and scheduled notifications. For Milestone 2, link the tests against the acceptance criteria and verify the feature in the required Docker deployment.
- [ ] **Review** Check recent and early favorites, required provider fields and the two-month rule against the agreed timing. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, confirm topic ownership, payload and eligible delivery with Customer Portal. Record the result.
```
</details>

<details><summary><b>[PB-14] Microservice platform infrastructure</b> – copy-paste body</summary>

```markdown
**ID:** PB-14  |  **Priority:** P0  |  **Type:** Feature (designed in Milestone 1, built in Milestone 2)
**Requirements:** BE-U01..U08

### Acceptance criteria
- Bounded-context microservices, Kafka between services, DB per service
- API Gateway with rate limiting (scope, threshold, window, 429 response)
- Service discovery with credentials; gateway routes via discovery; controlled 503 when no instance
- Circuit breakers with probe & auto-resume

### Milestone 1 design coverage
- Entities in data model
- Shown in container / component diagrams
- API/topic in contract (if partner-facing)
- Row in traceability matrix (T19)

### Definition of Done
- [ ] **Completion** Draw bounded microservices, their owned databases, Kafka, gateway and credentialed discovery. Record the rate limit, unavailable-instance response and login circuit recovery. For Milestone 2, link the tests against the acceptance criteria and verify the feature in the required Docker deployment.
- [ ] **Review** Walk one routed request, a rate-limit rejection and service failure through the diagram and documented rules. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, match the gateway and Kafka boundaries with the squad architecture and trace an affected partner request. Record the result.
```
</details>

<details><summary><b>[PB-15] Headless-component frontend architecture</b> – copy-paste body</summary>

```markdown
**ID:** PB-15  |  **Priority:** P0  |  **Type:** Feature (designed in Milestone 1, built in Milestone 2)
**Requirements:** FE-L01..L05, FE-S03, FE-M01..M03, FE-U01..U02

### Acceptance criteria
- UI / hook / service / state layers in every package
- Shared REST helper (GET/POST/PUT/PATCH/DELETE)
- Reusable common components in own folder; component packages split into files
- Headless behaviour for >=2 common UI elements and >=2 business components

### Milestone 1 design coverage
- Entities in data model
- Shown in container / component diagrams
- API/topic in contract (if partner-facing)
- Row in traceability matrix (T19)

### Definition of Done
- [ ] **Completion** Show UI, hook, service and separate global state, the shared REST helper, and headless reuse for two common UI elements and two business components. For Milestone 2, link the tests against the acceptance criteria and verify the feature in the required Docker deployment.
- [ ] **Review** Walk through two contrasting renderings of shared behavior and check layer boundaries and the supported HTTP methods. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, confirm the Provider screens use the same component names and service calls as the diagrams. Check the shared API outcomes they display. Record the result.
```
</details>

<details><summary><b>[PB-16] Partner & cross-ecosystem integration</b> – copy-paste body</summary>

```markdown
**ID:** PB-16  |  **Priority:** P0  |  **Type:** Feature (designed in Milestone 1, built in Milestone 2)
**Requirements:** INT-M03, INT-U01..U03

### Acceptance criteria
- Kafka request/response with CP; every request has send + receive channel and correlation ID
- Failed Kafka requests resent; only trusted partner accepted

### Milestone 1 design coverage
- Entities in data model
- Shown in container / component diagrams
- API/topic in contract (if partner-facing)
- Row in traceability matrix (T19)

### Definition of Done
- [ ] **Completion** Trace Provider and Customer Portal exchanges with separate Kafka request and reply channels, correlation, resend and trusted caller rules. Show the PMS boundary. For Milestone 2, link the tests against the acceptance criteria and verify the feature in the required Docker deployment.
- [ ] **Review** Walk a successful request, a timeout and resend, and a request from an untrusted system. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, compare topic names and payloads with Customer Portal, plus the affected PMS exchanges with the partner squad. Record the result.
```
</details>

<details><summary><b>[PB-17] Dockerised 5-machine deployment (Milestone 2)</b> – copy-paste body</summary>

```markdown
**ID:** PB-17  |  **Priority:** P2  |  **Type:** Feature (designed in Milestone 1, built in Milestone 2)
**Requirements:** DEP-M02, DEP-U01..U06

### Acceptance criteria
- M1-2 backend, M3 frontend, M4 Kafka+Gateway+Discovery (shared), M5 PMS (shared); K8s bonus
- Not required for Milestone 1 - keep in Product Backlog

### Milestone 1 design coverage
- Entities in data model
- Shown in container / component diagrams
- API/topic in contract (if partner-facing)
- Row in traceability matrix (T19)

### Definition of Done
- [ ] **Completion** For Milestone 2, deploy using the five-machine allocation and verify the Dockerized frontend, backend, stores, Kafka, gateway, discovery and PMS in their target environment.
- [ ] **Review** Check the machine layout and smoke-test logs against DEP-U01 through DEP-U05. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, verify the deployed portals can reach the shared Kafka and PMS services and record the end-to-end results.
```
</details>

## 4. Timeline

| Date | Milestone / event |
|---|---|
| Sat 21 Nov | Board + backlog created (today) |
| Sun 22 Nov | Sprint 1 starts · Stand-up #1 kickoff · org/board set up |
| Mon 23 Nov | **Project Charter submitted** · API contract drafting starts (publish v1 ASAP) |
| Tue 24 Nov | Stand-up #2 · traceability matrix + ADRs done |
| Wed 25 Nov | Contract typed JSON + examples done · business-rules register |
| Thu 26 Nov | **API contract v1.0 signed off with CP** · per-domain data models done |
| Fri 27 Nov | Stand-up #3 · wireframes done · (likely) squad retro with lecturer |
| Sat 28 Nov | Integrated ERD + container diagrams done · **Sprint 1 Review & Retro** |
| Sun 29 Nov | Sprint 2 starts · report skeleton · infra & Kafka design done |
| Mon 30 Nov | Stand-up #4 · squad data model aligned · sharding/caching design |
| Tue 1 Dec | **All 4 component diagrams done** |
| Wed 2 Dec | Report sections + 6 quality justifications done · squad system design |
| Thu 3 Dec | Stand-up #5 · report PDF · slides · mock interview · contribution declaration · **Sprint 2 Review & Retro** · repos public after 18:00 |
| Fri 4 Dec | **Submit ZIP by 12:00** (hard deadline 18:00) |
| Sun 6 Dec | Peer reviews due 18:00 (48 h after deadline) |

```mermaid
gantt
  title PP Milestone 1
  dateFormat YYYY-MM-DD
  axisFormat %d %b
  section Teamwork & PM
  T01 Set up GitHub Organization, repos & Pr (M1) :t01, 2026-11-22, 2026-11-23
  T02 Project Charter (M1) :t02, 2026-11-22, 2026-11-24
  T11 Contribution Declaration incl. GitHub  (M2) :t11, 2026-12-02, 2026-12-04
  T12 Publish repos (<=24 h before deadline) (M5) :t12, 2026-12-03, 2026-12-04
  T13 Final ZIP package & Canvas submission (M1) :t13, 2026-12-04, 2026-12-05
  T14 Peer-review feedback (M1) :t14, 2026-12-04, 2026-12-07
  T15 Peer-review feedback (M2) :t15, 2026-12-04, 2026-12-07
  T16 Peer-review feedback (M3) :t16, 2026-12-04, 2026-12-07
  T17 Peer-review feedback (M4) :t17, 2026-12-04, 2026-12-07
  T18 Peer-review feedback (M5) :t18, 2026-12-04, 2026-12-07
  section Requirements & Decisions
  T19 Requirements traceability matrix (PP S (M2) :t19, 2026-11-22, 2026-11-25
  T20 ADR set  architecture levels & technol (M1) :t20, 2026-11-22, 2026-11-25
  T21 Business rules & design assumptions re (M5) :t21, 2026-11-23, 2026-11-26
  section API Contract
  T22 API contract (M3) :t22, 2026-11-23, 2026-11-26
  T23 API contract (M1) :t23, 2026-11-23, 2026-11-26
  T24 API contract (M5) :t24, 2026-11-23, 2026-11-26
  T25 API contract (M4) :t25, 2026-11-23, 2026-11-26
  T26 API contract (M2) :t26, 2026-11-23, 2026-11-26
  T27 API contract sign-off with Customer Po (M5) :t27, 2026-11-25, 2026-11-27
  section Data Model
  T28 Data model (M2) :t28, 2026-11-24, 2026-11-27
  T29 Data model (M3) :t29, 2026-11-24, 2026-11-27
  T30 Data model (M1) :t30, 2026-11-24, 2026-11-27
  T31 Data model (M4) :t31, 2026-11-24, 2026-11-27
  T32 Data model (M5) :t32, 2026-11-24, 2026-11-27
  T33 Integrated ERD, per-service DB ownersh (M3) :t33, 2026-11-26, 2026-11-29
  T34 Squad data model alignment with CP (sh (M5) :t34, 2026-11-28, 2026-12-01
  section UX/UI
  T35 Design system & headless component inv (M4) :t35, 2026-11-23, 2026-11-26
  T36 Wireframes (M2) :t36, 2026-11-24, 2026-11-28
  T37 Wireframes (M3) :t37, 2026-11-24, 2026-11-28
  T38 Wireframes (M1) :t38, 2026-11-24, 2026-11-28
  T39 Wireframes (M4) :t39, 2026-11-25, 2026-11-28
  T40 Wireframes (M5) :t40, 2026-11-25, 2026-11-28
  T41 Clickable prototype & responsive revie (M4) :t41, 2026-11-27, 2026-11-30
  section Architecture
  T42 Backend C4 Container diagram (PP micro (M1) :t42, 2026-11-25, 2026-11-29
  T43 Frontend C4 Container diagram (M4) :t43, 2026-11-25, 2026-11-29
  T44 Backend component diagram #1 (M1) :t44, 2026-11-29, 2026-12-02
  T45 Backend component diagram #2 (M3) :t45, 2026-11-29, 2026-12-02
  T46 Frontend component diagram #1 (M4) :t46, 2026-11-29, 2026-12-02
  T47 Frontend component diagram #2 (M2) :t47, 2026-11-29, 2026-12-02
  T48 Infrastructure & resilience design (ga (M2) :t48, 2026-11-26, 2026-11-30
  T49 Kafka topic catalogue & integration se (M5) :t49, 2026-11-26, 2026-11-30
  T50 Sharding & caching design (M3) :t50, 2026-11-27, 2026-12-01
  T51 Squad system design (ecosystem context (M5) :t51, 2026-11-30, 2026-12-03
  section Technical Report
  T52 Report skeleton, template & glossary (M1) :t52, 2026-11-28, 2026-11-30
  T53 Report (M1) :t53, 2026-11-30, 2026-12-03
  T54 Report (M2) :t54, 2026-11-30, 2026-12-03
  T55 Report (M3) :t55, 2026-11-30, 2026-12-03
  T56 Report (M4) :t56, 2026-11-30, 2026-12-03
  T57 Report (M5) :t57, 2026-11-30, 2026-12-03
  T58 Report integration, consistency pass & (M2) :t58, 2026-12-02, 2026-12-04
  section Presentation
  T59 Interview slide deck (M4) :t59, 2026-12-01, 2026-12-04
  T60 Interview Q&A bank & cross-training (M3) :t60, 2026-12-01, 2026-12-04
  T61 Mock interview rehearsal & file-naviga (M5) :t61, 2026-12-03, 2026-12-04
```

## 5. Sprint Backlog – all tasks

### Sprint 1 · Sun 22 Nov – Sat 28 Nov · Goal: Setup, Charter, API Contract, Data Model, Container Diagrams, Wireframes

| ID | Task | Owner | Reviewer | Start | Due | Effort (h) | Pri | Column |
|---|---|---|---|---|---|---|---|---|
| T01 | Set up GitHub Organization, repos & Project board | M1 | M2 | Sun 22 Nov | Sun 22 Nov | 2 | P0 | Sprint Backlog |
| T02 | Project Charter | M1 | M3 | Sun 22 Nov | Mon 23 Nov | 3 | P0 | Sprint Backlog |
| T03 | Stand-up #1 (Sun 22 Nov) - kickoff | M1 | M4 | Sun 22 Nov | Mon 23 Nov | 0.5 | P0 | Documentation |
| T04 | Stand-up #2 (Tue 24 Nov) | M2 | M5 | Tue 24 Nov | Wed 25 Nov | 0.5 | P0 | Documentation |
| T05 | Stand-up #3 (Fri 27 Nov) | M3 | M1 | Fri 27 Nov | Sat 28 Nov | 0.5 | P0 | Documentation |
| T08 | Sprint 1 Review & Retrospective (Sat 28 Nov) | M1 | M5 | Sat 28 Nov | Sat 28 Nov | 1 | P0 | Documentation |
| T09 | Squad retrospective session with Lecturer (date TBA) | M5 | M1 | Fri 27 Nov | Fri 27 Nov | 1 | P0 | Documentation |
| T19 | Requirements traceability matrix (PP SRS + Common) | M2 | M3 | Sun 22 Nov | Tue 24 Nov | 3 | P0 | Sprint Backlog |
| T20 | ADR set: architecture levels & technology stack | M1 | M4 | Sun 22 Nov | Tue 24 Nov | 3 | P0 | Sprint Backlog |
| T21 | Business rules & design assumptions register | M5 | M2 | Mon 23 Nov | Wed 25 Nov | 2 | P1 | Sprint Backlog |
| T22 | API contract - Room search & listings (Kafka + REST) | M3 | M5 | Mon 23 Nov | Wed 25 Nov | 3 | P0 | Sprint Backlog |
| T23 | API contract - Booking, escrow payment & cancellation outcomes | M1 | M3 | Mon 23 Nov | Wed 25 Nov | 3 | P0 | Sprint Backlog |
| T24 | API contract - Rating statistics request/response | M5 | M1 | Mon 23 Nov | Wed 25 Nov | 2 | P1 | Sprint Backlog |
| T25 | API contract - Regional events & Premium discount | M4 | M5 | Mon 23 Nov | Wed 25 Nov | 2 | P1 | Sprint Backlog |
| T26 | API contract - PMS operations, partner auth & conventions | M2 | M1 | Mon 23 Nov | Wed 25 Nov | 2 | P1 | Sprint Backlog |
| T27 | API contract sign-off with Customer Portal & publish | M5 | M1 | Wed 25 Nov | Thu 26 Nov | 2 | P0 | Sprint Backlog |
| T28 | Data model - Provider account, identity & sessions | M2 | M3 | Tue 24 Nov | Thu 26 Nov | 4 | P0 | Sprint Backlog |
| T29 | Data model - Branch, room listing, images, amenities, archive | M3 | M2 | Tue 24 Nov | Thu 26 Nov | 4 | P0 | Sprint Backlog |
| T30 | Data model - Reservation (Primary Resource) & escrow payments | M1 | M3 | Tue 24 Nov | Thu 26 Nov | 4 | P0 | Sprint Backlog |
| T31 | Data model - Discount packages & room policy | M4 | M1 | Tue 24 Nov | Thu 26 Nov | 2 | P1 | Sprint Backlog |
| T32 | Data model - PMS subscription, events, rating-request log | M5 | M4 | Tue 24 Nov | Thu 26 Nov | 3 | P1 | Sprint Backlog |
| T33 | Integrated ERD, per-service DB ownership & sharding table | M3 | M5 | Thu 26 Nov | Sat 28 Nov | 3 | P0 | Sprint Backlog |
| T35 | Design system & headless component inventory | M4 | M2 | Mon 23 Nov | Wed 25 Nov | 3 | P0 | Sprint Backlog |
| T36 | Wireframes - Registration, SSO prompt, login, lockout, profile & logo | M2 | M4 | Tue 24 Nov | Fri 27 Nov | 3 | P1 | Sprint Backlog |
| T37 | Wireframes - Branch & room management, images, amenities, archive | M3 | M4 | Tue 24 Nov | Fri 27 Nov | 3 | P1 | Sprint Backlog |
| T38 | Wireframes - Booking workflow, approval, cancellation, escrow status | M1 | M4 | Tue 24 Nov | Fri 27 Nov | 3 | P1 | Sprint Backlog |
| T39 | Wireframes - Discount packages & room policy | M4 | M1 | Wed 25 Nov | Fri 27 Nov | 2 | P2 | Sprint Backlog |
| T40 | Wireframes - Rating statistics dashboard & PMS subscription | M5 | M4 | Wed 25 Nov | Fri 27 Nov | 3 | P1 | Sprint Backlog |
| T42 | Backend C4 Container diagram (PP microservices) | M1 | M5 | Wed 25 Nov | Sat 28 Nov | 5 | P0 | Sprint Backlog |
| T43 | Frontend C4 Container diagram | M4 | M2 | Wed 25 Nov | Sat 28 Nov | 4 | P0 | Sprint Backlog |
| T48 | Infrastructure & resilience design (gateway, discovery, rate limit, circuit breaker, failover) | M2 | M5 | Thu 26 Nov | Sun 29 Nov | 4 | P0 | Sprint Backlog |
| T49 | Kafka topic catalogue & integration sequences | M5 | M3 | Thu 26 Nov | Sun 29 Nov | 4 | P0 | Sprint Backlog |

**Sprint effort:** 84.5 h

### Sprint 2 · Sun 29 Nov – Fri 04 Dec · Goal: Component Diagrams, Report, Quality Justifications, Interview Prep, Submission

| ID | Task | Owner | Reviewer | Start | Due | Effort (h) | Pri | Column |
|---|---|---|---|---|---|---|---|---|
| T06 | Stand-up #4 (Mon 30 Nov) | M4 | M2 | Mon 30 Nov | Tue 01 Dec | 0.5 | P0 | Documentation |
| T07 | Stand-up #5 (Thu 3 Dec) | M5 | M3 | Thu 03 Dec | Fri 04 Dec | 0.5 | P0 | Documentation |
| T10 | Sprint 2 Review & Retrospective (Thu 3 Dec) | M3 | M4 | Thu 03 Dec | Thu 03 Dec | 1 | P0 | Documentation |
| T11 | Contribution Declaration incl. GitHub evidence | M2 | M1 | Wed 02 Dec | Thu 03 Dec | 2 | P0 | Sprint Backlog |
| T12 | Publish repos (<=24 h before deadline) & capture GitHub Insights | M5 | M1 | Thu 03 Dec | Thu 03 Dec | 1 | P0 | Sprint Backlog |
| T13 | Final ZIP package & Canvas submission | M1 | M4 | Fri 04 Dec | Fri 04 Dec | 2 | P0 | Sprint Backlog |
| T14 | Peer-review feedback - M1 | M1 | M2 | Fri 04 Dec | Sun 06 Dec | 1 | P0 | Sprint Backlog |
| T15 | Peer-review feedback - M2 | M2 | M3 | Fri 04 Dec | Sun 06 Dec | 1 | P0 | Sprint Backlog |
| T16 | Peer-review feedback - M3 | M3 | M4 | Fri 04 Dec | Sun 06 Dec | 1 | P0 | Sprint Backlog |
| T17 | Peer-review feedback - M4 | M4 | M5 | Fri 04 Dec | Sun 06 Dec | 1 | P0 | Sprint Backlog |
| T18 | Peer-review feedback - M5 | M5 | M1 | Fri 04 Dec | Sun 06 Dec | 1 | P0 | Sprint Backlog |
| T34 | Squad data model alignment with CP (shared IDs & references) | M5 | M3 | Sat 28 Nov | Mon 30 Nov | 2 | P0 | Sprint Backlog |
| T41 | Clickable prototype & responsive review | M4 | M3 | Fri 27 Nov | Sun 29 Nov | 2 | P2 | Sprint Backlog |
| T44 | Backend component diagram #1 - Booking & Payment Service | M1 | M3 | Sun 29 Nov | Tue 01 Dec | 4 | P0 | Sprint Backlog |
| T45 | Backend component diagram #2 - Room Catalogue & Search Service | M3 | M5 | Sun 29 Nov | Tue 01 Dec | 4 | P0 | Sprint Backlog |
| T46 | Frontend component diagram #1 - Booking Management business component | M4 | M5 | Sun 29 Nov | Tue 01 Dec | 4 | P0 | Sprint Backlog |
| T47 | Frontend component diagram #2 - Headless DataTable/List component | M2 | M4 | Sun 29 Nov | Tue 01 Dec | 3 | P0 | Sprint Backlog |
| T50 | Sharding & caching design | M3 | M2 | Fri 27 Nov | Mon 30 Nov | 3 | P1 | Sprint Backlog |
| T51 | Squad system design (ecosystem context + CP/PP/PMS) | M5 | M1 | Mon 30 Nov | Wed 02 Dec | 3 | P0 | Sprint Backlog |
| T52 | Report skeleton, template & glossary | M1 | M2 | Sat 28 Nov | Sun 29 Nov | 1 | P0 | Sprint Backlog |
| T53 | Report - Booking/escrow section, trace & Resilience justification | M1 | M3 | Mon 30 Nov | Wed 02 Dec | 4 | P0 | Sprint Backlog |
| T54 | Report - Identity/security section, trace & Security justification | M2 | M5 | Mon 30 Nov | Wed 02 Dec | 4 | P0 | Sprint Backlog |
| T55 | Report - Data model & search section, trace & Scalability justification | M3 | M2 | Mon 30 Nov | Wed 02 Dec | 4 | P0 | Sprint Backlog |
| T56 | Report - Frontend section & Maintainability + Extensibility justification | M4 | M2 | Mon 30 Nov | Wed 02 Dec | 4 | P0 | Sprint Backlog |
| T57 | Report - Integration section (ratings, events, PMS, discount) & Performance justification | M5 | M4 | Mon 30 Nov | Wed 02 Dec | 4 | P0 | Sprint Backlog |
| T58 | Report integration, consistency pass & export | M2 | M3 | Wed 02 Dec | Thu 03 Dec | 3 | P0 | Sprint Backlog |
| T59 | Interview slide deck | M4 | M1 | Tue 01 Dec | Thu 03 Dec | 4 | P0 | Sprint Backlog |
| T60 | Interview Q&A bank & cross-training | M3 | M5 | Tue 01 Dec | Thu 03 Dec | 2 | P0 | Sprint Backlog |
| T61 | Mock interview rehearsal & file-navigation check | M5 | M1 | Thu 03 Dec | Thu 03 Dec | 2 | P0 | Sprint Backlog |

**Sprint effort:** 69 h

### Per-member checklist

**M1 – Team Lead / Scrum Master - Backend (Booking, Payment & Escrow)**
- [ ] T01 Set up GitHub Organization, repos & Project board — due Sun 22 Nov
- [ ] T02 Project Charter — due Mon 23 Nov
- [ ] T03 Stand-up #1 (Sun 22 Nov) - kickoff — due Mon 23 Nov
- [ ] T08 Sprint 1 Review & Retrospective (Sat 28 Nov) — due Sat 28 Nov
- [ ] T13 Final ZIP package & Canvas submission — due Fri 04 Dec
- [ ] T14 Peer-review feedback - M1 — due Sun 06 Dec
- [ ] T20 ADR set: architecture levels & technology stack — due Tue 24 Nov
- [ ] T23 API contract - Booking, escrow payment & cancellation outcomes — due Wed 25 Nov
- [ ] T30 Data model - Reservation (Primary Resource) & escrow payments — due Thu 26 Nov
- [ ] T38 Wireframes - Booking workflow, approval, cancellation, escrow status — due Fri 27 Nov
- [ ] T42 Backend C4 Container diagram (PP microservices) — due Sat 28 Nov
- [ ] T44 Backend component diagram #1 - Booking & Payment Service — due Tue 01 Dec
- [ ] T52 Report skeleton, template & glossary — due Sun 29 Nov
- [ ] T53 Report - Booking/escrow section, trace & Resilience justification — due Wed 02 Dec

**M2 – Backend - Identity, Security & Platform Infrastructure**
- [ ] T04 Stand-up #2 (Tue 24 Nov) — due Wed 25 Nov
- [ ] T11 Contribution Declaration incl. GitHub evidence — due Thu 03 Dec
- [ ] T15 Peer-review feedback - M2 — due Sun 06 Dec
- [ ] T19 Requirements traceability matrix (PP SRS + Common) — due Tue 24 Nov
- [ ] T26 API contract - PMS operations, partner auth & conventions — due Wed 25 Nov
- [ ] T28 Data model - Provider account, identity & sessions — due Thu 26 Nov
- [ ] T36 Wireframes - Registration, SSO prompt, login, lockout, profile & logo — due Fri 27 Nov
- [ ] T47 Frontend component diagram #2 - Headless DataTable/List component — due Tue 01 Dec
- [ ] T48 Infrastructure & resilience design (gateway, discovery, rate limit, circuit breaker, failover) — due Sun 29 Nov
- [ ] T54 Report - Identity/security section, trace & Security justification — due Wed 02 Dec
- [ ] T58 Report integration, consistency pass & export — due Thu 03 Dec

**M3 – Backend - Room Catalogue, Search & Data Model Lead**
- [ ] T05 Stand-up #3 (Fri 27 Nov) — due Sat 28 Nov
- [ ] T10 Sprint 2 Review & Retrospective (Thu 3 Dec) — due Thu 03 Dec
- [ ] T16 Peer-review feedback - M3 — due Sun 06 Dec
- [ ] T22 API contract - Room search & listings (Kafka + REST) — due Wed 25 Nov
- [ ] T29 Data model - Branch, room listing, images, amenities, archive — due Thu 26 Nov
- [ ] T33 Integrated ERD, per-service DB ownership & sharding table — due Sat 28 Nov
- [ ] T37 Wireframes - Branch & room management, images, amenities, archive — due Fri 27 Nov
- [ ] T45 Backend component diagram #2 - Room Catalogue & Search Service — due Tue 01 Dec
- [ ] T50 Sharding & caching design — due Mon 30 Nov
- [ ] T55 Report - Data model & search section, trace & Scalability justification — due Wed 02 Dec
- [ ] T60 Interview Q&A bank & cross-training — due Thu 03 Dec

**M4 – Frontend Lead - Headless Components & UX**
- [ ] T06 Stand-up #4 (Mon 30 Nov) — due Tue 01 Dec
- [ ] T17 Peer-review feedback - M4 — due Sun 06 Dec
- [ ] T25 API contract - Regional events & Premium discount — due Wed 25 Nov
- [ ] T31 Data model - Discount packages & room policy — due Thu 26 Nov
- [ ] T35 Design system & headless component inventory — due Wed 25 Nov
- [ ] T39 Wireframes - Discount packages & room policy — due Fri 27 Nov
- [ ] T41 Clickable prototype & responsive review — due Sun 29 Nov
- [ ] T43 Frontend C4 Container diagram — due Sat 28 Nov
- [ ] T46 Frontend component diagram #1 - Booking Management business component — due Tue 01 Dec
- [ ] T56 Report - Frontend section & Maintainability + Extensibility justification — due Wed 02 Dec
- [ ] T59 Interview slide deck — due Thu 03 Dec

**M5 – Integration - Kafka, PMS, Ratings, Events & Squad Liaison**
- [ ] T07 Stand-up #5 (Thu 3 Dec) — due Fri 04 Dec
- [ ] T09 Squad retrospective session with Lecturer (date TBA) — due Fri 27 Nov
- [ ] T12 Publish repos (<=24 h before deadline) & capture GitHub Insights — due Thu 03 Dec
- [ ] T18 Peer-review feedback - M5 — due Sun 06 Dec
- [ ] T21 Business rules & design assumptions register — due Wed 25 Nov
- [ ] T24 API contract - Rating statistics request/response — due Wed 25 Nov
- [ ] T27 API contract sign-off with Customer Portal & publish — due Thu 26 Nov
- [ ] T32 Data model - PMS subscription, events, rating-request log — due Thu 26 Nov
- [ ] T34 Squad data model alignment with CP (shared IDs & references) — due Mon 30 Nov
- [ ] T40 Wireframes - Rating statistics dashboard & PMS subscription — due Fri 27 Nov
- [ ] T49 Kafka topic catalogue & integration sequences — due Sun 29 Nov
- [ ] T51 Squad system design (ecosystem context + CP/PP/PMS) — due Wed 02 Dec
- [ ] T57 Report - Integration section (ratings, events, PMS, discount) & Performance justification — due Wed 02 Dec
- [ ] T61 Mock interview rehearsal & file-navigation check — due Thu 03 Dec

## 6. Copy-paste issue bodies

Title format: `[Txx] <task title>`. Paste the block as the issue description, then set the fields on the board.

### E0 Teamwork & PM

<details><summary><b>[T01] Set up GitHub Organization, repos & Project board</b> · M1 → review M2 · due Sun 22 Nov · 2 h</summary>

```markdown
**ID:** T01  |  **Workstream:** E0 Teamwork & PM  |  **Sprint:** Sprint 1
**Owner:** M1  |  **Reviewer:** M2
**Start:** 2026-11-22  |  **Due:** 2026-11-22 18:00  |  **Effort:** 2 h  |  **Priority:** P0
**Requirements / rubric refs:** TW-S01, TW-S02

### Description
Create/confirm the squad GitHub Organization with repos `api-contract`, `provider-portal`, `customer-portal`. Create the Project board with the 8 stage columns and the custom fields described in the README section of the backlog doc. Add issue templates (task, stand-up, bug).

### Acceptance criteria
- Org contains api-contract + both team repos; all 5 members invited
- Board columns: Product Backlog, Sprint Backlog, In Progress, Review, Staging, Deployment, Done, Documentation
- Custom fields: Reviewer, Start date, Due date, Effort (h), Priority, Sprint, Area
- Labels created; `docs/` folder skeleton pushed (report, diagrams, data-model, minutes, adr, ui)
- Every member mapped full name -> GitHub username in `provider-portal/README.md`

### Definition of Done
- [ ] **Completion** Link the squad organization, both portal repos and the API contract repo. Verify the board stages, task fields, member access and contributor names.
- [ ] **Review** Check repository access and that a sample sprint card has an owner, reviewer, due date and effort. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, open the same organization, repos and contract links with the Customer Portal team and confirm they reach the shared resources. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T02] Project Charter</b> · M1 → review M3 · due Mon 23 Nov · 3 h</summary>

```markdown
**ID:** T02  |  **Workstream:** E0 Teamwork & PM  |  **Sprint:** Sprint 1
**Owner:** M1  |  **Reviewer:** M3
**Start:** 2026-11-22  |  **Due:** 2026-11-23 18:00  |  **Effort:** 3 h  |  **Priority:** P0
**Requirements / rubric refs:** M1-D02, TW-E04, Penalty P4

### Description
Complete the course Project Charter template: vision, scope (PP subsystem), objectives, roles, communication plan, meeting cadence, Definition of Done, risk register, conflict escalation (48 h rule from TW-S07).

### Acceptance criteria
- Every member wrote/approved their role & responsibilities section
- Team working agreement & DoD included
- Risk register incl. partner (CP) dependency risks
- Submitted on Canvas **before** Milestone 1 (target Mon 23 Nov)

### Definition of Done
- [ ] **Completion** Finish the Charter with member roles, the working agreement, the DoD and the risk register. Record Canvas submission before Milestone 1.
- [ ] **Review** Confirm each member approved their role and check that the risk register covers partner dependencies. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, compare the Charter's scope and shared dependencies with the Customer Portal team's plan. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T03] Stand-up #1 (Sun 22 Nov) - kickoff</b> · M1 → review M4 · due Mon 23 Nov · 0.5 h</summary>

```markdown
**ID:** T03  |  **Workstream:** E0 Teamwork & PM  |  **Sprint:** Sprint 1
**Owner:** M1  |  **Reviewer:** M4
**Start:** 2026-11-22  |  **Due:** 2026-11-23 18:00  |  **Effort:** 0.5 h  |  **Priority:** P0
**Requirements / rubric refs:** TW-S04

### Description
Kickoff stand-up; agree backlog, owners and dates.

### Acceptance criteria
- Minutes use the template: Did / Doing / Blocks for **every** member
- Blocking items linked to their issues (e.g. `Blocked by #12`)
- Uploaded to the board (Documentation column) within 24 h of the meeting

### Minutes
- **Date / time / place:**
- **Attendees:** M1 M2 M3 M4 M5   **Absent (reason):**
- **Scribe:**

| Member | Did (completed) | Doing (ongoing) | Blocks (tasks/conditions) |
|---|---|---|---|
| M1 |  |  |  |
| M2 |  |  |  |
| M3 |  |  |  |
| M4 |  |  |  |
| M5 |  |  |  |

**Squad / CP integration blockers:**

**Decisions & action items (link issues):**

### Definition of Done
- [ ] **Completion** Post kickoff minutes in this issue within 24 hours. Record each member's Did, Doing and Blocks, plus the Sprint 1 owners and deadlines agreed at kickoff.
- [ ] **Review** Check the notes against the agreed task split and correct any missing owner or blocker. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, match kickoff actions to the sprint cards and link any Customer Portal dependency to its tracking issue.
```
</details>

<details><summary><b>[T04] Stand-up #2 (Tue 24 Nov)</b> · M2 → review M5 · due Wed 25 Nov · 0.5 h</summary>

```markdown
**ID:** T04  |  **Workstream:** E0 Teamwork & PM  |  **Sprint:** Sprint 1
**Owner:** M2  |  **Reviewer:** M5
**Start:** 2026-11-24  |  **Due:** 2026-11-25 18:00  |  **Effort:** 0.5 h  |  **Priority:** P0
**Requirements / rubric refs:** TW-S04

### Description
Mid-sprint stand-up (scribe rotates).

### Acceptance criteria
- Minutes use the template: Did / Doing / Blocks for **every** member
- Blocking items linked to their issues (e.g. `Blocked by #12`)
- Uploaded to the board (Documentation column) within 24 h of the meeting

### Minutes
- **Date / time / place:**
- **Attendees:** M1 M2 M3 M4 M5   **Absent (reason):**
- **Scribe:**

| Member | Did (completed) | Doing (ongoing) | Blocks (tasks/conditions) |
|---|---|---|---|
| M1 |  |  |  |
| M2 |  |  |  |
| M3 |  |  |  |
| M4 |  |  |  |
| M5 |  |  |  |

**Squad / CP integration blockers:**

**Decisions & action items (link issues):**

### Definition of Done
- [ ] **Completion** Post the 24 Nov stand-up minutes in this issue within 24 hours. Record Did, Doing and Blocks for each member, including anyone absent.
- [ ] **Review** Check the task links and confirm the minutes accurately describe the state of contract review. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, link pending Customer Portal approval and the data-model follow-ups to their tracking issues.
```
</details>

<details><summary><b>[T05] Stand-up #3 (Fri 27 Nov)</b> · M3 → review M1 · due Sat 28 Nov · 0.5 h</summary>

```markdown
**ID:** T05  |  **Workstream:** E0 Teamwork & PM  |  **Sprint:** Sprint 1
**Owner:** M3  |  **Reviewer:** M1
**Start:** 2026-11-27  |  **Due:** 2026-11-28 18:00  |  **Effort:** 0.5 h  |  **Priority:** P0
**Requirements / rubric refs:** TW-S04

### Description
Stand-up before Sprint 1 review.

### Acceptance criteria
- Minutes use the template: Did / Doing / Blocks for **every** member
- Blocking items linked to their issues (e.g. `Blocked by #12`)
- Uploaded to the board (Documentation column) within 24 h of the meeting

### Minutes
- **Date / time / place:**
- **Attendees:** M1 M2 M3 M4 M5   **Absent (reason):**
- **Scribe:**

| Member | Did (completed) | Doing (ongoing) | Blocks (tasks/conditions) |
|---|---|---|---|
| M1 |  |  |  |
| M2 |  |  |  |
| M3 |  |  |  |
| M4 |  |  |  |
| M5 |  |  |  |

**Squad / CP integration blockers:**

**Decisions & action items (link issues):**

### Definition of Done
- [ ] **Completion** Post the 27 Nov stand-up minutes in this issue within 24 hours. Record each member's Did, Doing and Blocks and link any design handoffs.
- [ ] **Review** Check that the recorded design progress, blockers and owners match what the team reported. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, match any contract, data-model or architecture dependencies to their paired Customer Portal or Provider issues. Record the result.
```
</details>

<details><summary><b>[T06] Stand-up #4 (Mon 30 Nov)</b> · M4 → review M2 · due Tue 01 Dec · 0.5 h</summary>

```markdown
**ID:** T06  |  **Workstream:** E0 Teamwork & PM  |  **Sprint:** Sprint 2
**Owner:** M4  |  **Reviewer:** M2
**Start:** 2026-11-30  |  **Due:** 2026-12-01 18:00  |  **Effort:** 0.5 h  |  **Priority:** P0
**Requirements / rubric refs:** TW-S04

### Description
Sprint 2 stand-up.

### Acceptance criteria
- Minutes use the template: Did / Doing / Blocks for **every** member
- Blocking items linked to their issues (e.g. `Blocked by #12`)
- Uploaded to the board (Documentation column) within 24 h of the meeting

### Minutes
- **Date / time / place:**
- **Attendees:** M1 M2 M3 M4 M5   **Absent (reason):**
- **Scribe:**

| Member | Did (completed) | Doing (ongoing) | Blocks (tasks/conditions) |
|---|---|---|---|
| M1 |  |  |  |
| M2 |  |  |  |
| M3 |  |  |  |
| M4 |  |  |  |
| M5 |  |  |  |

**Squad / CP integration blockers:**

**Decisions & action items (link issues):**

### Definition of Done
- [ ] **Completion** Post the 30 Nov stand-up minutes in this issue within 24 hours. Include each member's Did, Doing and Blocks and the next Sprint 2 actions.
- [ ] **Review** Check the notes for missing updates, owners and deadlines. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, link unresolved squad dependencies to the contract, shared ERD or architecture issue that tracks them.
```
</details>

<details><summary><b>[T07] Stand-up #5 (Thu 3 Dec)</b> · M5 → review M3 · due Fri 04 Dec · 0.5 h</summary>

```markdown
**ID:** T07  |  **Workstream:** E0 Teamwork & PM  |  **Sprint:** Sprint 2
**Owner:** M5  |  **Reviewer:** M3
**Start:** 2026-12-03  |  **Due:** 2026-12-04 18:00  |  **Effort:** 0.5 h  |  **Priority:** P0
**Requirements / rubric refs:** TW-S04

### Description
Pre-submission stand-up.

### Acceptance criteria
- Minutes use the template: Did / Doing / Blocks for **every** member
- Blocking items linked to their issues (e.g. `Blocked by #12`)
- Uploaded to the board (Documentation column) within 24 h of the meeting

### Minutes
- **Date / time / place:**
- **Attendees:** M1 M2 M3 M4 M5   **Absent (reason):**
- **Scribe:**

| Member | Did (completed) | Doing (ongoing) | Blocks (tasks/conditions) |
|---|---|---|---|
| M1 |  |  |  |
| M2 |  |  |  |
| M3 |  |  |  |
| M4 |  |  |  |
| M5 |  |  |  |

**Squad / CP integration blockers:**

**Decisions & action items (link issues):**

### Definition of Done
- [ ] **Completion** Post the 3 Dec stand-up minutes in this issue within 24 hours. Include Did, Doing and Blocks for each member and the remaining submission actions.
- [ ] **Review** Check that the notes identify who owns each outstanding handoff before submission. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, compare the outstanding submission items against the report and package tasks. Link any files still needed from Customer Portal.
```
</details>

<details><summary><b>[T08] Sprint 1 Review & Retrospective (Sat 28 Nov)</b> · M1 → review M5 · due Sat 28 Nov · 1 h</summary>

```markdown
**ID:** T08  |  **Workstream:** E0 Teamwork & PM  |  **Sprint:** Sprint 1
**Owner:** M1  |  **Reviewer:** M5
**Start:** 2026-11-28  |  **Due:** 2026-11-28 18:00  |  **Effort:** 1 h  |  **Priority:** P0
**Requirements / rubric refs:** TW-S05, TW-U05

### Description
Demo completed Sprint 1 deliverables (charter, contract, data model, container diagrams, wireframes). Record what went well, barriers, risks, improvements. Plan Sprint 2.

### Acceptance criteria
- Review: each deliverable shown and accepted/rejected
- Retro: keep / problems / risks / improvements recorded
- Sprint 2 backlog confirmed with owners, dates, effort
- Minutes uploaded within 24 h
- Minutes use the template: Did / Doing / Blocks for **every** member
- Blocking items linked to their issues (e.g. `Blocked by #12`)
- Uploaded to the board (Documentation column) within 24 h of the meeting

### Definition of Done
- [ ] **Completion** Record the Sprint 1 demo outcomes and the retrospective's practices, problems, risks and improvements. Post the minutes within 24 hours.
- [ ] **Review** Check which deliverables were accepted, who owns the follow-ups and when they are due. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, match the agreed Sprint 2 actions to the board and link any contract or shared data-model blockers.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T09] Squad retrospective session with Lecturer (date TBA)</b> · M5 → review M1 · due Fri 27 Nov · 1 h</summary>

```markdown
**ID:** T09  |  **Workstream:** E0 Teamwork & PM  |  **Sprint:** Sprint 1
**Owner:** M5  |  **Reviewer:** M1
**Start:** 2026-11-27  |  **Due:** 2026-11-27 18:00  |  **Effort:** 1 h  |  **Priority:** P0
**Requirements / rubric refs:** TW-S05, TW-S04

### Description
Lecturer-arranged session with the whole squad in the week before submission. Bring the integration blockers list from stand-ups. Update the date once announced.

### Acceptance criteria
- Integration status with CP summarised (contract, shared data model)
- Blocking tasks/conditions documented from stand-up minutes
- Lecturer feedback recorded as new backlog items/issues
- Minutes uploaded within 24 h
- Minutes use the template: Did / Doing / Blocks for **every** member
- Blocking items linked to their issues (e.g. `Blocked by #12`)
- Uploaded to the board (Documentation column) within 24 h of the meeting

### Definition of Done
- [ ] **Completion** Record what the lecturer and squad discussed about the API contract, shared data model and integration blockers. Post the minutes within 24 hours.
- [ ] **Review** Check the recorded lecturer feedback and identify the team and owner responsible for each action. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, confirm Provider Portal and Customer Portal follow-ups with both teams and link their tracking issues.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T10] Sprint 2 Review & Retrospective (Thu 3 Dec)</b> · M3 → review M4 · due Thu 03 Dec · 1 h</summary>

```markdown
**ID:** T10  |  **Workstream:** E0 Teamwork & PM  |  **Sprint:** Sprint 2
**Owner:** M3  |  **Reviewer:** M4
**Start:** 2026-12-03  |  **Due:** 2026-12-03 18:00  |  **Effort:** 1 h  |  **Priority:** P0
**Requirements / rubric refs:** TW-S05, TW-U05

### Description
Review final report, diagrams, slides; retro on the whole milestone; list lessons for Milestone 2.

### Acceptance criteria
- All Sprint 2 deliverables reviewed against rubric checklist
- Retro recorded; Milestone 2 improvements added to Product Backlog
- Minutes uploaded within 24 h
- Minutes use the template: Did / Doing / Blocks for **every** member
- Blocking items linked to their issues (e.g. `Blocked by #12`)
- Uploaded to the board (Documentation column) within 24 h of the meeting

### Definition of Done
- [ ] **Completion** Record the Sprint 2 deliverable review against the rubric and the retrospective actions. Post the minutes within 24 hours.
- [ ] **Review** Check that the minutes distinguish accepted work, open submission gaps and Milestone 2 improvements. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, match the accepted evidence to the final package and add agreed follow-up actions to the appropriate backlog. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T11] Contribution Declaration incl. GitHub evidence</b> · M2 → review M1 · due Thu 03 Dec · 2 h</summary>

```markdown
**ID:** T11  |  **Workstream:** E0 Teamwork & PM  |  **Sprint:** Sprint 2
**Owner:** M2  |  **Reviewer:** M1
**Start:** 2026-12-02  |  **Due:** 2026-12-03 18:00  |  **Effort:** 2 h  |  **Priority:** P0
**Requirements / rubric refs:** TW-S09, TW-E01, Penalty P2

### Description
Fill the course Contribution Declaration template accurately for all members, using board data (issues owned/reviewed) and GitHub Insights.

### Acceptance criteria
- Every member's contribution to Data Model, Architecture, UX/UI, Report and FE/BE recorded
- GitHub contribution screenshots/report attached
- Full name stated for any username not containing first AND last name
- All 5 members confirmed it is accurate

### Definition of Done
- [ ] **Completion** Complete the declaration with actual evidence for each member's data model, architecture, UX/UI, report and frontend or backend work. Include GitHub evidence and full-name mappings where required.
- [ ] **Review** Have the team check the evidence and scope of each member's contribution and resolve discrepancies. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, check the final declaration against the Charter and contributor evidence. Put the approved copy in the Provider submission package. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T12] Publish repos (<=24 h before deadline) & capture GitHub Insights</b> · M5 → review M1 · due Thu 03 Dec · 1 h</summary>

```markdown
**ID:** T12  |  **Workstream:** E0 Teamwork & PM  |  **Sprint:** Sprint 2
**Owner:** M5  |  **Reviewer:** M1
**Start:** 2026-12-03  |  **Due:** 2026-12-03 18:00  |  **Effort:** 1 h  |  **Priority:** P0
**Requirements / rubric refs:** TW-E02, M2-D01

### Description
Switch repos to public no earlier than Thu 3 Dec 18:00, then capture contributor graphs and commit history for the declaration.

### Acceptance criteria
- Repos made public after Thu 3 Dec 18:00 (not earlier)
- Insights > Contributors screenshots saved to `docs/contribution/`
- Board screenshots (each column) saved as evidence

### Definition of Done
- [ ] **Completion** Within 24 hours before the deadline, publish the agreed repositories and capture GitHub contributor and board evidence for the declaration.
- [ ] **Review** Check the publication timing and verify that the screenshots cover the correct repos, contributors and board stages. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, match the evidence with the contribution declaration and make the relevant squad links accessible to the submission team. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T13] Final ZIP package & Canvas submission</b> · M1 → review M4 · due Fri 04 Dec · 2 h</summary>

```markdown
**ID:** T13  |  **Workstream:** E0 Teamwork & PM  |  **Sprint:** Sprint 2
**Owner:** M1  |  **Reviewer:** M4
**Start:** 2026-12-04  |  **Due:** 2026-12-04 18:00  |  **Effort:** 2 h  |  **Priority:** P0
**Requirements / rubric refs:** Submission instructions, M1-D01, M1-D02, P3

### Description
Squad representative submits one ZIP with two folders (CP, PP). PP folder: Report (data model, C4 diagrams, justification), squad system design & data model, Contribution Declaration, Project Charter. Target upload 12:00 Fri 4 Dec (6 h buffer).

### Acceptance criteria
- PP folder contains report PDF, diagram source + PNG/SVG, data model, charter, contribution declaration
- Squad system design & data model included in PP folder
- Final deliverable ZIP also pushed to GitHub (P3)
- Uploaded to Canvas by 12:00 Fri 4 Dec; receipt screenshot posted on this issue

### Definition of Done
- [ ] **Completion** Build and open the final ZIP. Check that it contains the report, all six diagrams, data model, Charter, contribution declaration and required squad files. Record GitHub and Canvas submission evidence.
- [ ] **Review** Have the reviewer open the ZIP and sample the files against the milestone checklist before submission. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, compare the shared system design and data-model copies with the squad versions and record the final ZIP revision and submission receipt.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T14] Peer-review feedback - M1</b> · M1 → review M2 · due Sun 06 Dec · 1 h</summary>

```markdown
**ID:** T14  |  **Workstream:** E0 Teamwork & PM  |  **Sprint:** Sprint 2
**Owner:** M1  |  **Reviewer:** M2
**Start:** 2026-12-04  |  **Due:** 2026-12-06 18:00  |  **Effort:** 1 h  |  **Priority:** P0
**Requirements / rubric refs:** TW-S08

### Description
Max one A4 page; rate each teammate 1-5 with justification. Due within 48 h of the deadline (Sun 6 Dec 18:00). Do not share contents - only tick the box when submitted.

### Acceptance criteria
- Every teammate rated 1-5 with justification
- Submitted on Canvas by Sun 6 Dec 18:00

### Definition of Done
- [ ] **Completion** For member M1, rate each teammate from 1 to 5 with a reason, keep to one A4 page and submit privately on Canvas within 48 hours of the deadline.
- [ ] **Review** Confirm the submission status and deadline with the reviewer. Keep the ratings and comments private. Log any process feedback and how it was addressed.
- [ ] **Integration** In Staging, record completion in the team's milestone records. This individual submission has no Customer Portal dependency.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T15] Peer-review feedback - M2</b> · M2 → review M3 · due Sun 06 Dec · 1 h</summary>

```markdown
**ID:** T15  |  **Workstream:** E0 Teamwork & PM  |  **Sprint:** Sprint 2
**Owner:** M2  |  **Reviewer:** M3
**Start:** 2026-12-04  |  **Due:** 2026-12-06 18:00  |  **Effort:** 1 h  |  **Priority:** P0
**Requirements / rubric refs:** TW-S08

### Description
Max one A4 page; rate each teammate 1-5 with justification. Due within 48 h of the deadline (Sun 6 Dec 18:00). Do not share contents - only tick the box when submitted.

### Acceptance criteria
- Every teammate rated 1-5 with justification
- Submitted on Canvas by Sun 6 Dec 18:00

### Definition of Done
- [ ] **Completion** For member M2, rate each teammate from 1 to 5 with a reason, keep to one A4 page and submit privately on Canvas within 48 hours of the deadline.
- [ ] **Review** Confirm the submission status and deadline with the reviewer. Keep the ratings and comments private. Log any process feedback and how it was addressed.
- [ ] **Integration** In Staging, record completion in the team's milestone records. This individual submission has no Customer Portal dependency.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T16] Peer-review feedback - M3</b> · M3 → review M4 · due Sun 06 Dec · 1 h</summary>

```markdown
**ID:** T16  |  **Workstream:** E0 Teamwork & PM  |  **Sprint:** Sprint 2
**Owner:** M3  |  **Reviewer:** M4
**Start:** 2026-12-04  |  **Due:** 2026-12-06 18:00  |  **Effort:** 1 h  |  **Priority:** P0
**Requirements / rubric refs:** TW-S08

### Description
Max one A4 page; rate each teammate 1-5 with justification. Due within 48 h of the deadline (Sun 6 Dec 18:00). Do not share contents - only tick the box when submitted.

### Acceptance criteria
- Every teammate rated 1-5 with justification
- Submitted on Canvas by Sun 6 Dec 18:00

### Definition of Done
- [ ] **Completion** For member M3, rate each teammate from 1 to 5 with a reason, keep to one A4 page and submit privately on Canvas within 48 hours of the deadline.
- [ ] **Review** Confirm the submission status and deadline with the reviewer. Keep the ratings and comments private. Log any process feedback and how it was addressed.
- [ ] **Integration** In Staging, record completion in the team's milestone records. This individual submission has no Customer Portal dependency.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T17] Peer-review feedback - M4</b> · M4 → review M5 · due Sun 06 Dec · 1 h</summary>

```markdown
**ID:** T17  |  **Workstream:** E0 Teamwork & PM  |  **Sprint:** Sprint 2
**Owner:** M4  |  **Reviewer:** M5
**Start:** 2026-12-04  |  **Due:** 2026-12-06 18:00  |  **Effort:** 1 h  |  **Priority:** P0
**Requirements / rubric refs:** TW-S08

### Description
Max one A4 page; rate each teammate 1-5 with justification. Due within 48 h of the deadline (Sun 6 Dec 18:00). Do not share contents - only tick the box when submitted.

### Acceptance criteria
- Every teammate rated 1-5 with justification
- Submitted on Canvas by Sun 6 Dec 18:00

### Definition of Done
- [ ] **Completion** For member M4, rate each teammate from 1 to 5 with a reason, keep to one A4 page and submit privately on Canvas within 48 hours of the deadline.
- [ ] **Review** Confirm the submission status and deadline with the reviewer. Keep the ratings and comments private. Log any process feedback and how it was addressed.
- [ ] **Integration** In Staging, record completion in the team's milestone records. This individual submission has no Customer Portal dependency.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T18] Peer-review feedback - M5</b> · M5 → review M1 · due Sun 06 Dec · 1 h</summary>

```markdown
**ID:** T18  |  **Workstream:** E0 Teamwork & PM  |  **Sprint:** Sprint 2
**Owner:** M5  |  **Reviewer:** M1
**Start:** 2026-12-04  |  **Due:** 2026-12-06 18:00  |  **Effort:** 1 h  |  **Priority:** P0
**Requirements / rubric refs:** TW-S08

### Description
Max one A4 page; rate each teammate 1-5 with justification. Due within 48 h of the deadline (Sun 6 Dec 18:00). Do not share contents - only tick the box when submitted.

### Acceptance criteria
- Every teammate rated 1-5 with justification
- Submitted on Canvas by Sun 6 Dec 18:00

### Definition of Done
- [ ] **Completion** For member M5, rate each teammate from 1 to 5 with a reason, keep to one A4 page and submit privately on Canvas within 48 hours of the deadline.
- [ ] **Review** Confirm the submission status and deadline with the reviewer. Keep the ratings and comments private. Log any process feedback and how it was addressed.
- [ ] **Integration** In Staging, record completion in the team's milestone records. This individual submission has no Customer Portal dependency.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

### E1 Requirements & Decisions

<details><summary><b>[T19] Requirements traceability matrix (PP SRS + Common)</b> · M2 → review M3 · due Tue 24 Nov · 3 h</summary>

```markdown
**ID:** T19  |  **Workstream:** E1 Requirements & Decisions  |  **Sprint:** Sprint 1
**Owner:** M2  |  **Reviewer:** M3
**Start:** 2026-11-22  |  **Due:** 2026-11-24 18:00  |  **Effort:** 3 h  |  **Priority:** P0
**Requirements / rubric refs:** All PP-* and Common IDs

### Description
Table: Requirement ID -> level (S/M/U) -> chosen implementation (or replacement) -> data model entity -> container/component -> API/topic -> owner. Becomes the report's feature-coverage appendix and the interview cheat sheet.

### Acceptance criteria
- Every PP-* ID listed, incl. replacements (JWS->JWE, direct payment->escrow)
- Each row mapped to entity, container/component and API
- Gaps/edge cases flagged as new backlog items

### Definition of Done
- [ ] **Completion** Map the applicable Provider SRS and Common Requirements to entities, diagrams and interfaces. Identify tier replacements and open design gaps.
- [ ] **Review** Spot-check one flow from each major domain and follow its requirement ID to the named evidence. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, check partner-facing rows against the current API contract and shared ERD. Link the matrix from the report.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T20] ADR set: architecture levels & technology stack</b> · M1 → review M4 · due Tue 24 Nov · 3 h</summary>

```markdown
**ID:** T20  |  **Workstream:** E1 Requirements & Decisions  |  **Sprint:** Sprint 1
**Owner:** M1  |  **Reviewer:** M4
**Start:** 2026-11-22  |  **Due:** 2026-11-24 18:00  |  **Effort:** 3 h  |  **Priority:** P0
**Requirements / rubric refs:** BE-U01..U09, FE-U01..U02, Sec 1 tech list

### Description
Architecture Decision Records: ADR-001 Backend = Ultimo microservices (Spring Boot); ADR-002 Frontend = Ultimo headless components (React + Vite + TypeScript, Zustand for global state); ADR-003 Integration = Kafka request/response; ADR-004 DB = PostgreSQL per service (shards) + Redis; ADR-005 Payment sandbox = Stripe (escrow via manual capture + transfer + refund); ADR-006 SSO = Google.

### Acceptance criteria
- Each ADR: context, decision, alternatives considered, consequences
- Microservice list with bounded contexts agreed by all members
- Linked from report section 2

### Definition of Done
- [ ] **Completion** Link the ADRs. For each choice, record context, alternatives and consequences. Verify the agreed service boundaries and the report's architecture references.
- [ ] **Review** Check that the backend and frontend choices meet their respective Ultimo rules and that alternatives and trade-offs are visible. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, compare the ADRs with the diagram, ERD and contract terminology and resolve conflicting technology or ownership decisions. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T21] Business rules & design assumptions register</b> · M5 → review M2 · due Wed 25 Nov · 2 h</summary>

```markdown
**ID:** T21  |  **Workstream:** E1 Requirements & Decisions  |  **Sprint:** Sprint 1
**Owner:** M5  |  **Reviewer:** M2
**Start:** 2026-11-23  |  **Due:** 2026-11-25 18:00  |  **Effort:** 2 h  |  **Priority:** P1
**Requirements / rubric refs:** Common Sec 1 (document unspecified details)

### Description
Document every value the SRS leaves to the team: lockout duration & recovery, token lifetimes, image count/size limits & logo standard size, room edit/delete restrictions, discount calculation & timing, statistic denominators, rate-limit thresholds, Kafka retry policy, 2-month notification rule.

### Acceptance criteria
- Each rule has an ID (BR-xx) referenced from data model / diagrams
- Agreed with CP where it affects the contract

### Definition of Done
- [ ] **Completion** Give each business rule an ID and record its assumptions, edge cases and source. Flag any rule awaiting a decision.
- [ ] **Review** Check the booking, availability, pricing and timing assumptions against the SRS and the agreed design decisions. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, get Customer Portal agreement for rules that affect the contract and reuse those IDs in the data model, diagrams and report. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

### E2 API Contract

<details><summary><b>[T22] API contract - Room search & listings (Kafka + REST)</b> · M3 → review M5 · due Wed 25 Nov · 3 h</summary>

```markdown
**ID:** T22  |  **Workstream:** E2 API Contract  |  **Sprint:** Sprint 1
**Owner:** M3  |  **Reviewer:** M5
**Start:** 2026-11-23  |  **Due:** 2026-11-25 18:00  |  **Effort:** 3 h  |  **Priority:** P0
**Requirements / rubric refs:** TW-S06, TW-M01, TW-U04, PP-SEARCH-*, PP-ROOM-U02

### Description
Endpoints/topics PP provides to CP: provider search (keyword, city, room category, service filters, FTS, cursor), provider room listings, room details. Include request/response topic names and correlation ID.

### Acceptance criteria
- Endpoint/topic, protocol, description, abstract request/response
- Typed JSON fields
- Example JSON for request + response + error
- Lazy-load paging contract (cursor/limit) defined

### Definition of Done
- [ ] **Completion** Write the room-search and listing operations with endpoint or topic, transport, typed JSON and success and error examples. Include search filters, shard routing and cursor paging.
- [ ] **Review** Validate the examples and check OR filter behavior, response fields and cursor continuation against the SRS. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, run one search and listing walkthrough with Customer Portal against the same Kafka request and response schemas, including the correlation ID. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T23] API contract - Booking, escrow payment & cancellation outcomes</b> · M1 → review M3 · due Wed 25 Nov · 3 h</summary>

```markdown
**ID:** T23  |  **Workstream:** E2 API Contract  |  **Sprint:** Sprint 1
**Owner:** M1  |  **Reviewer:** M3
**Start:** 2026-11-23  |  **Due:** 2026-11-25 18:00  |  **Effort:** 3 h  |  **Priority:** P0
**Requirements / rubric refs:** TW-S06, TW-M01, TW-U04, PP-BOOK-*, PP-MONEY-U01

### Description
Booking create (customer, membership, room, dates, quantity, adults/children, captured-held payment reference), booking status events (approved/cancelled/released/refunded incl. failure cause), customer cancellation request, review-eligibility query.

### Acceptance criteria
- Topics/endpoints with send + receive channels
- Typed JSON + examples
- Status enum and state transitions documented

### Definition of Done
- [ ] **Completion** Document booking, cancellation and escrow outcomes with typed JSON, examples, state transitions and request and reply channels.
- [ ] **Review** Walk through a pending booking, cancellation or refund failure and replay of the same request. Check identifiers and payment ownership. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, compare quote, booking and payment IDs and state transitions with the Customer Portal flow and document any contract differences. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T24] API contract - Rating statistics request/response</b> · M5 → review M1 · due Wed 25 Nov · 2 h</summary>

```markdown
**ID:** T24  |  **Workstream:** E2 API Contract  |  **Sprint:** Sprint 1
**Owner:** M5  |  **Reviewer:** M1
**Start:** 2026-11-23  |  **Due:** 2026-11-25 18:00  |  **Effort:** 2 h  |  **Priority:** P1
**Requirements / rubric refs:** TW-S06, TW-U04, PP-RATING-U01..U02

### Description
PP request topic (providerId, requested scope) and CP response topic (overall + Service/Friendliness/Room, counts, preset-option %). Retry/resend policy.

### Acceptance criteria
- Correlation ID & timeout/resend rule
- Typed JSON + examples incl. provider with zero reviews

### Definition of Done
- [ ] **Completion** Document the provider rating request and the correlated reply with typed JSON. Include zero-review and unavailable examples and the resend rule.
- [ ] **Review** Validate category names, counts and denominators against the Customer Portal service. Check that zero reviews and an outage are distinct. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, have Customer Portal verify the topics, provider identifier and example payloads against its rating service. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T25] API contract - Regional events & Premium discount</b> · M4 → review M5 · due Wed 25 Nov · 2 h</summary>

```markdown
**ID:** T25  |  **Workstream:** E2 API Contract  |  **Sprint:** Sprint 1
**Owner:** M4  |  **Reviewer:** M5
**Start:** 2026-11-23  |  **Due:** 2026-11-25 18:00  |  **Effort:** 2 h  |  **Priority:** P1
**Requirements / rubric refs:** TW-S06, TW-U04, PP-EVENT-U01..U02, PP-DISCOUNT-S02

### Description
Event favourite message consumed from CP and notification published to CP-created topic (event, location, top-2 providers, city-search link). Discount policy data returned for a room and membership/order info consumed from CP.

### Acceptance criteria
- Topic ownership stated (CP creates, PP publishes)
- Typed JSON + examples
- Discount calculation rule referenced (BR-xx)

### Definition of Done
- [ ] **Completion** Document regional-event payloads and examples, the two-month notification rule and the Premium discount calculation. State who creates each topic and who publishes.
- [ ] **Review** Check examples for early and late favorites, eligibility and discount calculation against the agreed rules. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, confirm topic ownership, notify timing and the discount fields with Customer Portal consumers. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T26] API contract - PMS operations, partner auth & conventions</b> · M2 → review M1 · due Wed 25 Nov · 2 h</summary>

```markdown
**ID:** T26  |  **Workstream:** E2 API Contract  |  **Sprint:** Sprint 1
**Owner:** M2  |  **Reviewer:** M1
**Start:** 2026-11-23  |  **Due:** 2026-11-25 18:00  |  **Effort:** 2 h  |  **Priority:** P1
**Requirements / rubric refs:** TW-S06, INT-M03, INT-U02..U03, PP-PMS-*

### Description
Shared conventions: error envelope, correlation-ID header/field, timestamps, IDs, retry policy, partner authentication (client credentials / SASL on Kafka). PMS cross-ecosystem operations and entitlement check.

### Acceptance criteria
- Conventions page at top of contract repo
- PMS operations typed + examples
- Untrusted-system rejection described

### Definition of Done
- [ ] **Completion** Write the shared conventions and proposed PMS operations with typed examples, partner authentication and rejection behavior.
- [ ] **Review** Check the endpoint or topic, caller permissions, correlation and error behavior for each operation. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, reconcile the Provider and Customer Portal consumers with the shared conventions. Record any PMS points that need partner-squad sign-off.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T27] API contract sign-off with Customer Portal & publish</b> · M5 → review M1 · due Thu 26 Nov · 2 h</summary>

```markdown
**ID:** T27  |  **Workstream:** E2 API Contract  |  **Sprint:** Sprint 1
**Owner:** M5  |  **Reviewer:** M1
**Start:** 2026-11-25  |  **Due:** 2026-11-26 18:00  |  **Effort:** 2 h  |  **Priority:** P0
**Requirements / rubric refs:** TW-S06 (due Fri Week N-2)

### Description
Joint review with CP team; resolve conflicts; tag release `v1.0` in `api-contract` repo. NOTE: deadline is Friday of Week N-2 - confirm with lecturer whether this was 20 Nov and publish ASAP.

### Acceptance criteria
- Both teams' reps approved the PR
- Tagged v1.0 in api-contract repo
- CP-provided APIs we consume are listed too

### Definition of Done
- [ ] **Completion** List the services each portal supplies and link the exact contract revision from the API-contract repo. Publish the agreed revision after sign-off.
- [ ] **Review** Get both teams' representatives to review the same revision and record their feedback, fixes and approval on the PR or issue. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, trace one request in each direction using the agreed revision. Link both teams' sign-off and the published revision here.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

### E3 Data Model

<details><summary><b>[T28] Data model - Provider account, identity & sessions</b> · M2 → review M3 · due Thu 26 Nov · 4 h</summary>

```markdown
**ID:** T28  |  **Workstream:** E3 Data Model  |  **Sprint:** Sprint 1
**Owner:** M2  |  **Reviewer:** M3
**Start:** 2026-11-24  |  **Due:** 2026-11-26 18:00  |  **Effort:** 4 h  |  **Priority:** P0
**Requirements / rubric refs:** PP-REG-*, PP-LOGIN-*, PP-PROFILE-*

### Description
Entities: ProviderAccount, SsoIdentity, Credential, ActivationToken, LoginAttempt/Lockout, RefreshToken, ShardDirectory (email/phone -> shard), ProviderProfile/Logo, PMS link. Choose and justify the account shard key.

### Acceptance criteria
- Attributes with types, PK/FK, uniqueness (email), indexes
- Shard key justified + routing for email & phone login + migration on key change
- Redis key design (revocation, routing) documented
- Feature coverage checked against T19

### Definition of Done
- [ ] **Completion** Model the provider account, SSO identity, profile and sessions with typed fields, constraints and keys. Document email and phone routing, shard migration and Redis revocation.
- [ ] **Review** Walk through local login, SSO and an email-change migration. Check constraints and the Redis miss path without scanning other shards. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, merge the identity entities into the Provider ERD. Check account, profile and session identifiers against the frontend and identity service designs. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T29] Data model - Branch, room listing, images, amenities, archive</b> · M3 → review M2 · due Thu 26 Nov · 4 h</summary>

```markdown
**ID:** T29  |  **Workstream:** E3 Data Model  |  **Sprint:** Sprint 1
**Owner:** M3  |  **Reviewer:** M2
**Start:** 2026-11-24  |  **Due:** 2026-11-26 18:00  |  **Effort:** 4 h  |  **Priority:** P0
**Requirements / rubric refs:** PP-ROOM-*, PP-SEARCH-*

### Description
Entities: Branch (address, city, country in sub-region), RoomListing (type, quantity, price/night), RoomImage, Amenity, ServiceFilter, ProviderCategory, RoomArchive. Search index fields for FTS.

### Acceptance criteria
- Room shard key (e.g. country/city) justified for shard-aware search
- Archive table keeps identity & references
- Availability/quantity semantics vs reservations defined
- FTS index fields listed

### Definition of Done
- [ ] **Completion** Model branches, rooms, images, amenities and archival with keys and ownership. Document the room shard key, FTS fields and availability for a date range.
- [ ] **Review** Check room deletion, preserved references and a search with reservations and active quote holds against the agreed rules. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, merge the entities into the ERD and compare room IDs, filters and date-based availability with the Customer Portal search contract. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T30] Data model - Reservation (Primary Resource) & escrow payments</b> · M1 → review M3 · due Thu 26 Nov · 4 h</summary>

```markdown
**ID:** T30  |  **Workstream:** E3 Data Model  |  **Sprint:** Sprint 1
**Owner:** M1  |  **Reviewer:** M3
**Start:** 2026-11-24  |  **Due:** 2026-11-26 18:00  |  **Effort:** 4 h  |  **Priority:** P0
**Requirements / rubric refs:** PP-BOOK-*, PP-MONEY-U01, PP-ROOM-M02

### Description
Entities: Reservation, ReservationItem/quantity, BookingStatusHistory, EscrowTransaction (authorize/capture/release/refund refs, failure cause), WorkflowArchive, ReviewEligibility view, OutboxEvent.

### Acceptance criteria
- Reservation shard key justified
- State machine (PENDING -> APPROVED/CANCELLED, REFUND_PENDING/FAILED/DONE)
- Payment references preserved after cancellation
- Supports redundant booking-service instances (shared store, idempotency key)

### Definition of Done
- [ ] **Completion** Model the reservation, status history and escrow as the Primary Resource flow. Show shard routing, stable payment references and idempotency for both booking instances.
- [ ] **Review** Walk through approval, cancellation, refund failure and replay against the booking state model. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, compare reservation IDs, states and payment references with Customer Portal and the shared contract before merging the model. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T31] Data model - Discount packages & room policy</b> · M4 → review M1 · due Thu 26 Nov · 2 h</summary>

```markdown
**ID:** T31  |  **Workstream:** E3 Data Model  |  **Sprint:** Sprint 1
**Owner:** M4  |  **Reviewer:** M1
**Start:** 2026-11-24  |  **Due:** 2026-11-26 18:00  |  **Effort:** 2 h  |  **Priority:** P1
**Requirements / rubric refs:** PP-DISCOUNT-S01..S02

### Description
Entities: DiscountPackage, RoomDiscountPolicy (one active per room), AppliedDiscountSnapshot on reservation.

### Acceptance criteria
- Cancellation of a programme vs existing bookings modelled
- Premium-only eligibility rule referenced

### Definition of Done
- [ ] **Completion** Model Premium discount packages, the policy per room and the applied discount snapshot. Show how canceling a package affects new quotes and existing bookings.
- [ ] **Review** Check one eligible quote and one policy cancellation against the pricing and membership rules. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, merge the model into the room and booking ERD, matching eligibility and price fields to the Customer Portal contract. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T32] Data model - PMS subscription, events, rating-request log</b> · M5 → review M4 · due Thu 26 Nov · 3 h</summary>

```markdown
**ID:** T32  |  **Workstream:** E3 Data Model  |  **Sprint:** Sprint 1
**Owner:** M5  |  **Reviewer:** M4
**Start:** 2026-11-24  |  **Due:** 2026-11-26 18:00  |  **Effort:** 3 h  |  **Priority:** P1
**Requirements / rubric refs:** PP-PMS-*, PP-EVENT-*, PP-RATING-U*

### Description
Entities: PmsSubscription (period, status, payment ref), SharedListing mapping, EventNotificationSchedule (eventId, city, startDate, notifyAt, status), KafkaRequestLog (correlationId, retries), RatingStatsCache.

### Acceptance criteria
- 2-month notify-at rule representable
- Correlation & retry state stored
- Entitlement check data available

### Definition of Done
- [ ] **Completion** Model PMS subscription periods, event notification jobs and rating requests. Include the entitlement, notification date and request correlation and retry fields.
- [ ] **Review** Walk through expired entitlement, delayed notification and a rating timeout against the entities. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, merge the model into the Provider ERD and verify identifiers and outcomes with the Customer Portal and PMS contracts. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T33] Integrated ERD, per-service DB ownership & sharding table</b> · M3 → review M5 · due Sat 28 Nov · 3 h</summary>

```markdown
**ID:** T33  |  **Workstream:** E3 Data Model  |  **Sprint:** Sprint 1
**Owner:** M3  |  **Reviewer:** M5
**Start:** 2026-11-26  |  **Due:** 2026-11-28 18:00  |  **Effort:** 3 h  |  **Priority:** P0
**Requirements / rubric refs:** M1-D01, M1-P01, BE-U03, BE-M07

### Description
Merge T28-T32 into one ERD (dbdiagram.io / draw.io source committed). Group entities by owning microservice database; table of shard keys, shard count and routing per resource.

### Acceptance criteria
- No entity owned by two services
- Cross-service references use IDs only
- Exported PNG/SVG + source in `docs/data-model/`
- Every member's entities reviewed by another member

### Definition of Done
- [ ] **Completion** Merge the entities into one Provider ERD and export its editable source and diagram. Document the database owner, connection boundary, shard key and routing for each service.
- [ ] **Review** Check that ownership is unique, cross-service references use IDs and each member's entities have been reviewed. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, reconcile shared IDs and relationships against the squad ERD and API contract. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T34] Squad data model alignment with CP (shared IDs & references)</b> · M5 → review M3 · due Mon 30 Nov · 2 h</summary>

```markdown
**ID:** T34  |  **Workstream:** E3 Data Model  |  **Sprint:** Sprint 2
**Owner:** M5  |  **Reviewer:** M3
**Start:** 2026-11-28  |  **Due:** 2026-11-30 18:00  |  **Effort:** 2 h  |  **Priority:** P0
**Requirements / rubric refs:** Submission: squad data model

### Description
Combine CP + PP models at squad level: customerId, providerId, reservationId, reviewId, eventId and PMS identifiers; ownership boundaries.

### Acceptance criteria
- Squad-level ERD agreed with CP
- Included in both teams' submissions

### Definition of Done
- [ ] **Completion** Document shared customer, provider, reservation, review, event and PMS identifiers in the squad ERD. Show which subsystem owns each one.
- [ ] **Review** Review the identifier types, relationships and ownership with the Customer Portal reviewer and record disagreements and fixes. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, link the agreed squad ERD revision from both teams' submissions and compare its identifiers with the API contract.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

### E4 UX/UI

<details><summary><b>[T35] Design system & headless component inventory</b> · M4 → review M2 · due Wed 25 Nov · 3 h</summary>

```markdown
**ID:** T35  |  **Workstream:** E4 UX/UI  |  **Sprint:** Sprint 1
**Owner:** M4  |  **Reviewer:** M2
**Start:** 2026-11-23  |  **Due:** 2026-11-25 18:00  |  **Effort:** 3 h  |  **Priority:** P0
**Requirements / rubric refs:** FE-M01, FE-U01

### Description
Colours, typography, spacing; list of reusable common components (Button, Input, Select, Modal, Tabs, DataTable, ImageUploader, StarRating, Toast). Mark which are headless (min. 2 common + 2 business components).

### Acceptance criteria
- Figma library page
- Headless candidates & their behaviour hooks listed

### Definition of Done
- [ ] **Completion** Link the design library and list two common headless UI elements and two business components. For each, show the shared behavior and what each page can render differently.
- [ ] **Review** Check that the proposed hook, UI and service packages keep their responsibilities separate. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, match the inventory to the Booking and Room Catalogue wireframes and frontend diagrams. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T36] Wireframes - Registration, SSO prompt, login, lockout, profile & logo</b> · M2 → review M4 · due Fri 27 Nov · 3 h</summary>

```markdown
**ID:** T36  |  **Workstream:** E4 UX/UI  |  **Sprint:** Sprint 1
**Owner:** M2  |  **Reviewer:** M4
**Start:** 2026-11-24  |  **Due:** 2026-11-27 18:00  |  **Effort:** 3 h  |  **Priority:** P1
**Requirements / rubric refs:** PP-REG-*, PP-LOGIN-*, PP-PROFILE-*

### Description
Screens incl. validation error states, activation pending, lockout message, service-unavailable message, SSO missing-fields form, logo upload preview.

### Acceptance criteria
- Error/edge states drawn
- Mobile + desktop frames

### Definition of Done
- [ ] **Completion** Draw desktop and mobile registration, SSO missing fields, login, lockout, profile and logo screens. Include validation, unavailable-service and upload states.
- [ ] **Review** Walk through an incomplete SSO registration and distinguish invalid credentials, lockout and an outage. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, connect the screens in the Provider prototype and compare identity fields and error states with the authentication design. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T37] Wireframes - Branch & room management, images, amenities, archive</b> · M3 → review M4 · due Fri 27 Nov · 3 h</summary>

```markdown
**ID:** T37  |  **Workstream:** E4 UX/UI  |  **Sprint:** Sprint 1
**Owner:** M3  |  **Reviewer:** M4
**Start:** 2026-11-24  |  **Due:** 2026-11-27 18:00  |  **Effort:** 3 h  |  **Priority:** P1
**Requirements / rubric refs:** PP-ROOM-*

### Description
Branch list/create (sub-region validation), room list/create/edit, multi-image upload, amenity toggles, delete-to-archive confirmation and blocked-delete message.

### Acceptance criteria
- Edge states drawn
- Mobile + desktop frames

### Definition of Done
- [ ] **Completion** Draw desktop and mobile branch and room flows with images, amenities, edit and archive states.
- [ ] **Review** Walk through room creation with multiple images and a blocked archive with an active booking. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, connect the frames in the Provider prototype and check that room fields and archive behavior agree with the model and Customer Portal search. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T38] Wireframes - Booking workflow, approval, cancellation, escrow status</b> · M1 → review M4 · due Fri 27 Nov · 3 h</summary>

```markdown
**ID:** T38  |  **Workstream:** E4 UX/UI  |  **Sprint:** Sprint 1
**Owner:** M1  |  **Reviewer:** M4
**Start:** 2026-11-24  |  **Due:** 2026-11-27 18:00  |  **Effort:** 3 h  |  **Priority:** P1
**Requirements / rubric refs:** PP-ROOM-M02, PP-BOOK-*, PP-MONEY-U01

### Description
Workflow tabs (Pending newest first / Approved / Cancelled / Archived), booking detail with payment state (held/released/refund pending/failed), approve & cancel dialogs.

### Acceptance criteria
- Edge states drawn
- Mobile + desktop frames

### Definition of Done
- [ ] **Completion** Draw desktop and mobile booking screens, including workflow tabs, details, approval, cancellation and escrow status.
- [ ] **Review** Walk through pending, approved, cancelled and failed-payment outcomes against the agreed state model. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, match the wireframes to booking and payment statuses in the contract and include the reviewed flow in the prototype. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T39] Wireframes - Discount packages & room policy</b> · M4 → review M1 · due Fri 27 Nov · 2 h</summary>

```markdown
**ID:** T39  |  **Workstream:** E4 UX/UI  |  **Sprint:** Sprint 1
**Owner:** M4  |  **Reviewer:** M1
**Start:** 2026-11-25  |  **Due:** 2026-11-27 18:00  |  **Effort:** 2 h  |  **Priority:** P2
**Requirements / rubric refs:** PP-DISCOUNT-*

### Description
Package list/create/cancel, assign policy to room listing.

### Acceptance criteria
- Edge states drawn

### Definition of Done
- [ ] **Completion** Draw the discount package and room policy screens. Include assignment, cancellation and the relevant empty, validation and error states.
- [ ] **Review** Check that the UI communicates Premium eligibility and the effect of changes on new quotes. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, connect the screens in the prototype and verify policy and price fields against the room model and pricing contract. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T40] Wireframes - Rating statistics dashboard & PMS subscription</b> · M5 → review M4 · due Fri 27 Nov · 3 h</summary>

```markdown
**ID:** T40  |  **Workstream:** E4 UX/UI  |  **Sprint:** Sprint 1
**Owner:** M5  |  **Reviewer:** M4
**Start:** 2026-11-25  |  **Due:** 2026-11-27 18:00  |  **Effort:** 3 h  |  **Priority:** P1
**Requirements / rubric refs:** PP-RATING-*, PP-PMS-*

### Description
Stats view (Overall, Service, Friendliness, Room, counts, preset-option %), 'request failed - retrying' state; PMS checkout & active-period badge on profile.

### Acceptance criteria
- Loading/retry/empty states
- Mobile + desktop frames

### Definition of Done
- [ ] **Completion** Draw desktop and mobile rating dashboard and PMS checkout frames with loading, empty, retry and subscription-status states.
- [ ] **Review** Check zero reviews versus a rating timeout and verify active and expired PMS states. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, add the frames to the prototype and match status, counts and entitlement fields to the shared API responses. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T41] Clickable prototype & responsive review</b> · M4 → review M3 · due Sun 29 Nov · 2 h</summary>

```markdown
**ID:** T41  |  **Workstream:** E4 UX/UI  |  **Sprint:** Sprint 2
**Owner:** M4  |  **Reviewer:** M3
**Start:** 2026-11-27  |  **Due:** 2026-11-29 18:00  |  **Effort:** 2 h  |  **Priority:** P2
**Requirements / rubric refs:** M1-P04

### Description
Link all wireframes into one Figma prototype for the interview; check consistency with design system.

### Acceptance criteria
- All flows clickable
- Link + screenshots added to report appendix

### Definition of Done
- [ ] **Completion** Link the clickable prototype and add screenshots to the report appendix. Walk each required Provider flow on desktop and mobile.
- [ ] **Review** Have the reviewer follow representative flows and record broken links, missing states or layout issues. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, check the prototype against the final wireframes and agreed API outcomes for any shared flows. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

### E5 Architecture

<details><summary><b>[T42] Backend C4 Container diagram (PP microservices)</b> · M1 → review M5 · due Sat 28 Nov · 5 h</summary>

```markdown
**ID:** T42  |  **Workstream:** E5 Architecture  |  **Sprint:** Sprint 1
**Owner:** M1  |  **Reviewer:** M5
**Start:** 2026-11-25  |  **Due:** 2026-11-28 18:00  |  **Effort:** 5 h  |  **Priority:** P0
**Requirements / rubric refs:** ARCH-D01, ARCH-D05, ARCH-D06, M1-P02, BE-U01..U09

### Description
Containers: API Gateway (rate limit), Service Discovery (Eureka + credentials), Identity & Profile Svc, Room Catalogue & Search Svc, Booking Svc (primary + redundant), Discount Svc, Rating Insights Svc, Event Publisher Svc, PMS Subscription Svc, Notification/Email Svc; Kafka; Redis (auth, cache); per-service PostgreSQL shards. External: Google SSO, Stripe sandbox, email provider, image storage, CP subsystem, shared PMS.

### Acceptance criteria
- Every container: name, technology, responsibility
- Every arrow labelled with protocol (REST/Socket/Kafka) and purpose
- Subsystem boundary clear; CP, PMS & externals shown as abstract boxes
- Representative feature traces possible (search, booking, rating, event)
- Source (Structurizr DSL / draw.io) committed

### Definition of Done
- [ ] **Completion** Link one backend C4 container diagram. Label responsibilities, technologies and protocols for the gateway, service discovery, Kafka, service databases and partner and external boundaries.
- [ ] **Review** Trace search, booking, ratings and events. Check that REST gateway routing and Kafka service calls are distinct and that the containers use the agreed boundaries. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, match Customer Portal and PMS paths to the squad diagram and contract, and match service ownership to the ERD. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T43] Frontend C4 Container diagram</b> · M4 → review M2 · due Sat 28 Nov · 4 h</summary>

```markdown
**ID:** T43  |  **Workstream:** E5 Architecture  |  **Sprint:** Sprint 1
**Owner:** M4  |  **Reviewer:** M2
**Start:** 2026-11-25  |  **Due:** 2026-11-28 18:00  |  **Effort:** 4 h  |  **Priority:** P0
**Requirements / rubric refs:** ARCH-D01, ARCH-D05, FE-L01..L05

### Description
PP web app (React SPA) with UI / hook / service / state layers, headless component library, shared REST helper, WebSocket/notification client; connections to API Gateway, Google SSO redirect, image CDN.

### Acceptance criteria
- Layers and global-state layer shown
- Protocols labelled
- Consistent naming with backend container diagram

### Definition of Done
- [ ] **Completion** Link one frontend C4 container diagram. Show the UI, hook, service and separate state layers, headless library and labelled gateway, SSO, CDN and notification paths.
- [ ] **Review** Trace a user action through its hook and service to the gateway. Check which component receives each call and where shared state lives. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, match gateway, auth and notification names and protocols to the backend container diagram and check any shared response the frontend displays. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T44] Backend component diagram #1 - Booking & Payment Service</b> · M1 → review M3 · due Tue 01 Dec · 4 h</summary>

```markdown
**ID:** T44  |  **Workstream:** E5 Architecture  |  **Sprint:** Sprint 2
**Owner:** M1  |  **Reviewer:** M3
**Start:** 2026-11-29  |  **Due:** 2026-12-01 18:00  |  **Effort:** 4 h  |  **Priority:** P0
**Requirements / rubric refs:** ARCH-D02, ARCH-D04, PP-BOOK-*, PP-MONEY-U01, PP-BOOK-U01

### Description
Internals: BookingController, BookingKafkaListener (CP requests), BookingService interface/impl, ApprovalService, EscrowPaymentAdapter (Stripe), ReservationRepository (shard router), OutboxPublisher, IdempotencyGuard. Shows interaction with CP (Kafka) and Stripe (external) and redundant instance behind discovery.

### Acceptance criteria
- Internal components communicate with each other
- Interaction with partner (CP) AND external system (Stripe) shown
- Other containers shown abstractly (no internals)
- Responsibilities + tech on every component

### Definition of Done
- [ ] **Completion** Draw the Booking & Payment component diagram with named responsibilities, technology and internal calls. Label the Customer Portal Kafka and Stripe paths and keep surrounding containers at container level.
- [ ] **Review** Trace approval, release and cancellation. Check the receiving components, the redundant instance and owned data stores. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, match booking messages and payment ownership across the Customer Portal contract and Stripe flow. Link the same scenario in the report.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T45] Backend component diagram #2 - Room Catalogue & Search Service</b> · M3 → review M5 · due Tue 01 Dec · 4 h</summary>

```markdown
**ID:** T45  |  **Workstream:** E5 Architecture  |  **Sprint:** Sprint 2
**Owner:** M3  |  **Reviewer:** M5
**Start:** 2026-11-29  |  **Due:** 2026-12-01 18:00  |  **Effort:** 4 h  |  **Priority:** P0
**Requirements / rubric refs:** ARCH-D02, ARCH-D04, PP-ROOM-*, PP-SEARCH-*

### Description
Internals: RoomController, SearchKafkaListener (CP request -> correlated response), SearchService (FTS + OR filters + cursor), ShardRouter, RoomRepository/ArchiveRepository, ImageStorageAdapter (external), SearchCache (Redis), PmsSyncPublisher.

### Acceptance criteria
- Internal comms + partner (CP) + external (image storage / PMS) shown
- Shard-aware path visible
- Abstraction level consistent

### Definition of Done
- [ ] **Completion** Draw the Room Catalogue & Search component diagram with internal calls, the relevant shard path, the Customer Portal Kafka exchange and the image storage or PMS connection.
- [ ] **Review** Trace a search and a room archive. Check that receiving components and external boundaries are clear. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, match topic names, shared IDs and room data with the Customer Portal contract and the catalogue ERD. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T46] Frontend component diagram #1 - Booking Management business component</b> · M4 → review M5 · due Tue 01 Dec · 4 h</summary>

```markdown
**ID:** T46  |  **Workstream:** E5 Architecture  |  **Sprint:** Sprint 2
**Owner:** M4  |  **Reviewer:** M5
**Start:** 2026-11-29  |  **Due:** 2026-12-01 18:00  |  **Effort:** 4 h  |  **Priority:** P0
**Requirements / rubric refs:** ARCH-D03, FE-U01..U02, FE-L02..L05

### Description
BookingWorkflowPage UI, useBookingWorkflow hook, bookingService (REST helper), bookingStore (state), rendering via headless DataTable & Tabs.

### Acceptance criteria
- UI/hook/service/state boundaries visible
- Communication paths + receiving elements shown

### Definition of Done
- [ ] **Completion** Draw the Booking Management component's rendering, hook, service and state responsibilities. Label receiving elements and show how the business hook is reused in different presentations.
- [ ] **Review** Trace approval and a failed request from the screen through the hook and service. Check the headless DataTable and Tabs boundaries. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, align component names with the frontend C4 diagram and displayed booking outcomes with the booking contract. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T47] Frontend component diagram #2 - Headless DataTable/List component</b> · M2 → review M4 · due Tue 01 Dec · 3 h</summary>

```markdown
**ID:** T47  |  **Workstream:** E5 Architecture  |  **Sprint:** Sprint 2
**Owner:** M2  |  **Reviewer:** M4
**Start:** 2026-11-29  |  **Due:** 2026-12-01 18:00  |  **Effort:** 3 h  |  **Priority:** P0
**Requirements / rubric refs:** ARCH-D03, FE-U01..U02

### Description
useDataTable headless hook (sorting, paging/lazy load, selection, archive action), render-prop/slot customisation points used by booking list and room list pages.

### Acceptance criteria
- Behaviour separated from page-specific rendering
- Shows the two business components that reuse it

### Definition of Done
- [ ] **Completion** Show how the headless DataTable handles sorting, cursor pagination and selection. Label how Booking supplies columns and actions and Room Catalogue supplies its card template.
- [ ] **Review** Walk both list views and check that changing the sort resets pagination and that selection uses stable row IDs. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, compare the sort and cursor inputs with the relevant list APIs. Use the same component names as the Booking Management diagram. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T48] Infrastructure & resilience design (gateway, discovery, rate limit, circuit breaker, failover)</b> · M2 → review M5 · due Sun 29 Nov · 4 h</summary>

```markdown
**ID:** T48  |  **Workstream:** E5 Architecture  |  **Sprint:** Sprint 1
**Owner:** M2  |  **Reviewer:** M5
**Start:** 2026-11-26  |  **Due:** 2026-11-29 18:00  |  **Effort:** 4 h  |  **Priority:** P0
**Requirements / rubric refs:** BE-U04..U08, PP-LOGIN-U06, PP-BOOK-U01

### Description
Gateway route table; rate limit (scope per IP/user, e.g. 100 req/min, 429 + Retry-After); Eureka basic-auth; Resilience4j circuit breaker states for Login; booking failover through discovery; controlled 503.

### Acceptance criteria
- Values recorded in BR register
- Reflected consistently in container diagram T42

### Definition of Done
- [ ] **Completion** Document gateway routes, rate-limit scope and response, authenticated discovery, no-instance behavior, booking failover and the login circuit breaker's recovery.
- [ ] **Review** Walk through a rate-limit response, an unavailable login service and a booking instance failure. Check the documented thresholds and routes. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, match the failure and recovery paths to the backend container diagram and the statuses seen by Provider Portal and Customer Portal. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T49] Kafka topic catalogue & integration sequences</b> · M5 → review M3 · due Sun 29 Nov · 4 h</summary>

```markdown
**ID:** T49  |  **Workstream:** E5 Architecture  |  **Sprint:** Sprint 1
**Owner:** M5  |  **Reviewer:** M3
**Start:** 2026-11-26  |  **Due:** 2026-11-29 18:00  |  **Effort:** 4 h  |  **Priority:** P0
**Requirements / rubric refs:** BE-U02, BE-U09, INT-U01..U03

### Description
Topic list (name, producer, consumer, key, payload schema, retention), send/receive pairing, correlation, retry/DLQ. Sequence diagrams: CP search, booking+escrow, rating request with resend, event notification timing, PMS operation.

### Acceptance criteria
- Every partner interaction has request + response topic
- 5 sequence diagrams committed
- Matches API contract names

### Definition of Done
- [ ] **Completion** Link the Kafka catalogue and five sequence diagrams for search, booking, ratings, events and PMS. Include producers, consumers, schemas, correlation and resend rules.
- [ ] **Review** Walk the sequences against the topic catalogue. Check which operations use a correlated reply and which publish an event. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, compare both teams' topic names, payloads and error paths with the agreed contract revision. Check the PMS path with the partner squad where applicable. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T50] Sharding & caching design</b> · M3 → review M2 · due Mon 30 Nov · 3 h</summary>

```markdown
**ID:** T50  |  **Workstream:** E5 Architecture  |  **Sprint:** Sprint 2
**Owner:** M3  |  **Reviewer:** M2
**Start:** 2026-11-27  |  **Due:** 2026-11-30 18:00  |  **Effort:** 3 h  |  **Priority:** P1
**Requirements / rubric refs:** BE-M07, BE-M08, PP-LOGIN-U03..U04, PP-SEARCH-U01

### Description
Shard layout per resource, router logic, Redis caches (what is cached, key, TTL, invalidation on update), cache-miss path for login routing.

### Acceptance criteria
- Cache table: data, access path, TTL, invalidation
- No broadcast queries in any path

### Definition of Done
- [ ] **Completion** List shard keys and routing decisions for account, search and booking. Document each Redis cache's data, access path, TTL and invalidation trigger.
- [ ] **Review** Walk through a cache miss and stale-cache case. Confirm each query targets only the relevant shards. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, match the cache and shard assumptions to the ERD and backend design, including Customer Portal search behavior as applicable. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T51] Squad system design (ecosystem context + CP/PP/PMS)</b> · M5 → review M1 · due Wed 02 Dec · 3 h</summary>

```markdown
**ID:** T51  |  **Workstream:** E5 Architecture  |  **Sprint:** Sprint 2
**Owner:** M5  |  **Reviewer:** M1
**Start:** 2026-11-30  |  **Due:** 2026-12-02 18:00  |  **Effort:** 3 h  |  **Priority:** P0
**Requirements / rubric refs:** Submission: squad system design

### Description
C4 context/ecosystem view showing CP, PP, shared Kafka/Gateway/Discovery, shared PMS, partner squad and external systems; agreed with CP team.

### Acceptance criteria
- Same names as both teams' container diagrams
- Approved by CP representative

### Definition of Done
- [ ] **Completion** Link the squad system diagram showing Provider Portal, Customer Portal, Kafka and PMS, with clear owners and labelled boundaries.
- [ ] **Review** Have a Customer Portal representative review the connections and record any mismatches with either portal's container diagram. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, check that both teams use the same diagram revision and can trace the shared booking and PMS paths against the agreed contract. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

### E6 Technical Report

<details><summary><b>[T52] Report skeleton, template & glossary</b> · M1 → review M2 · due Sun 29 Nov · 1 h</summary>

```markdown
**ID:** T52  |  **Workstream:** E6 Technical Report  |  **Sprint:** Sprint 2
**Owner:** M1  |  **Reviewer:** M2
**Start:** 2026-11-28  |  **Due:** 2026-11-29 18:00  |  **Effort:** 1 h  |  **Priority:** P0
**Requirements / rubric refs:** M1-D01, M1-P04

### Description
Sections: 1 Intro & scope, 2 Architecture decisions, 3 Data model, 4 Backend architecture & traces, 5 Frontend architecture, 6 Integration & API contract, 7 Quality attributes (6x2 adv + 2 lim), 8 Feature coverage matrix, Appendices.

### Acceptance criteria
- Template committed
- Glossary of service/component names fixed

### Definition of Done
- [ ] **Completion** Commit the report template and glossary. Include places for the six diagrams, feature traces, ERD and all six quality attributes.
- [ ] **Review** Check with section owners that the outline covers the rubric and that service and component names match the diagrams. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, use the glossary in the report sections and compare names for shared topics and systems against the squad contract. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T53] Report - Booking/escrow section, trace & Resilience justification</b> · M1 → review M3 · due Wed 02 Dec · 4 h</summary>

```markdown
**ID:** T53  |  **Workstream:** E6 Technical Report  |  **Sprint:** Sprint 2
**Owner:** M1  |  **Reviewer:** M3
**Start:** 2026-11-30  |  **Due:** 2026-12-02 18:00  |  **Effort:** 4 h  |  **Priority:** P0
**Requirements / rubric refs:** M1-P02, M1-P03 (Resilience)

### Description
Trace: CP booking request -> Booking Svc -> Stripe hold -> receptionist approval -> release; cancellation -> refund; primary failure -> redundant instance.

### Acceptance criteria
- Trace references diagram element names
- Resilience: 2 advantages + 2 limitations with concrete PP examples

### Definition of Done
- [ ] **Completion** Write the booking and escrow feature trace with diagram references. Give two resilience advantages and two limitations, each tied to a Provider design decision.
- [ ] **Review** Check the failover and payment examples against the architecture and verify the two-by-two coverage. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, match booking states, message names and payment ownership to the diagrams and Customer Portal contract. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T54] Report - Identity/security section, trace & Security justification</b> · M2 → review M5 · due Wed 02 Dec · 4 h</summary>

```markdown
**ID:** T54  |  **Workstream:** E6 Technical Report  |  **Sprint:** Sprint 2
**Owner:** M2  |  **Reviewer:** M5
**Start:** 2026-11-30  |  **Due:** 2026-12-02 18:00  |  **Effort:** 4 h  |  **Priority:** P0
**Requirements / rubric refs:** M1-P02, M1-P03 (Security)

### Description
Trace: phone/email login -> shard routing -> JWE + refresh -> Redis revocation; lockout; circuit breaker; partner authentication.

### Acceptance criteria
- Security: 2 advantages + 2 limitations with concrete examples

### Definition of Done
- [ ] **Completion** Write the identity and login trace and give two security advantages and two limitations grounded in the design.
- [ ] **Review** Check the JWE, lockout, shard routing and revocation examples for accuracy and justify the security trade-offs. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, use the same session, shard and error names as the identity ERD, frontend diagram and backend container diagram. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T55] Report - Data model & search section, trace & Scalability justification</b> · M3 → review M2 · due Wed 02 Dec · 4 h</summary>

```markdown
**ID:** T55  |  **Workstream:** E6 Technical Report  |  **Sprint:** Sprint 2
**Owner:** M3  |  **Reviewer:** M2
**Start:** 2026-11-30  |  **Due:** 2026-12-02 18:00  |  **Effort:** 4 h  |  **Priority:** P0
**Requirements / rubric refs:** M1-D01, M1-P01, M1-P03 (Scalability)

### Description
Explain entities, relationships, shard keys, DB choice; trace CP search via Kafka -> shard-aware FTS -> lazy-loaded response.

### Acceptance criteria
- Entities & relationships explained
- Scalability: 2 advantages + 2 limitations

### Definition of Done
- [ ] **Completion** Explain the key entities and relationships and trace a shard-aware search. Give two scalability advantages and two limitations grounded in the design.
- [ ] **Review** Check that the search example identifies the relevant shard and that each trade-off follows from an actual design choice. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, compare search filters, availability and results with the Customer Portal contract and the reviewed Provider ERD. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T56] Report - Frontend section & Maintainability + Extensibility justification</b> · M4 → review M2 · due Wed 02 Dec · 4 h</summary>

```markdown
**ID:** T56  |  **Workstream:** E6 Technical Report  |  **Sprint:** Sprint 2
**Owner:** M4  |  **Reviewer:** M2
**Start:** 2026-11-30  |  **Due:** 2026-12-02 18:00  |  **Effort:** 4 h  |  **Priority:** P0
**Requirements / rubric refs:** M1-P03 (Maintainability, Extensibility)

### Description
Explain layers, headless components, REST helper; trace receptionist approving a booking through UI -> hook -> service -> gateway.

### Acceptance criteria
- Maintainability: 2 adv + 2 lim
- Extensibility: 2 adv + 2 lim

### Definition of Done
- [ ] **Completion** Describe the frontend layers and trace a booking approval through them. Give two advantages and two limitations each for maintainability and extensibility.
- [ ] **Review** Check the headless examples against FE-U01 and verify that each trade-off cites a specific component or dependency. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, match the report labels, state boundaries and booking outcomes to the three frontend diagrams and backend interface. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T57] Report - Integration section (ratings, events, PMS, discount) & Performance justification</b> · M5 → review M4 · due Wed 02 Dec · 4 h</summary>

```markdown
**ID:** T57  |  **Workstream:** E6 Technical Report  |  **Sprint:** Sprint 2
**Owner:** M5  |  **Reviewer:** M4
**Start:** 2026-11-30  |  **Due:** 2026-12-02 18:00  |  **Effort:** 4 h  |  **Priority:** P0
**Requirements / rubric refs:** M1-P02, M1-P03 (Performance)

### Description
Traces: rating stats Kafka request with resend; event favourite -> top-2 providers -> publish with 2-month rule; PMS entitlement check.

### Acceptance criteria
- Performance: 2 adv + 2 lim (e.g. Redis cache, shard pruning vs Kafka latency)

### Definition of Done
- [ ] **Completion** Trace ratings, events, PMS and discounts through the responsible systems. Give two performance advantages and two limitations grounded in the design.
- [ ] **Review** Check figures and claims against the diagrams, including cache behavior, shard pruning and messaging costs where used. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, match the traces to the latest contract, topic catalogue and squad architecture. Flag assumptions still pending with the PMS partner. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T58] Report integration, consistency pass & export</b> · M2 → review M3 · due Thu 03 Dec · 3 h</summary>

```markdown
**ID:** T58  |  **Workstream:** E6 Technical Report  |  **Sprint:** Sprint 2
**Owner:** M2  |  **Reviewer:** M3
**Start:** 2026-12-02  |  **Due:** 2026-12-03 18:00  |  **Effort:** 3 h  |  **Priority:** P0
**Requirements / rubric refs:** ARCH-D06, M1-P04

### Description
Merge sections, check every name/protocol matches diagrams, data model and contract; attach traceability matrix; export PDF.

### Acceptance criteria
- All 6 qualities x (2 adv + 2 lim) present
- All 6 diagrams embedded with captions
- PDF exported to submission folder

### Definition of Done
- [ ] **Completion** Assemble the report PDF with all six diagrams, the ERD, traceability matrix and two advantages and two limitations for each quality attribute. Open the export and verify legibility.
- [ ] **Review** Review the final PDF against M1-P03 and M1-P04, with particular attention to diagram captions, references and consistency. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, compare service, topic and entity names with the submitted diagrams, current API contract and squad evidence. Link the verified PDF to the package.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

### E7 Presentation

<details><summary><b>[T59] Interview slide deck</b> · M4 → review M1 · due Thu 03 Dec · 4 h</summary>

```markdown
**ID:** T59  |  **Workstream:** E7 Presentation  |  **Sprint:** Sprint 2
**Owner:** M4  |  **Reviewer:** M1
**Start:** 2026-12-01  |  **Due:** 2026-12-03 18:00  |  **Effort:** 4 h  |  **Priority:** P0
**Requirements / rubric refs:** M1-P04, Presentation rubric

### Description
Short deck: architecture rationale, feature traces, data model rationale, quality trade-offs; one slide per diagram.

### Acceptance criteria
- Each member's slides authored by that member
- Consistent terminology with report

### Definition of Done
- [ ] **Completion** Link the slide deck, with an authored section from each member and clear paths to the relevant diagrams and tables.
- [ ] **Review** Run through the slides for readability, timing and consistent terminology with the report. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, verify that the deck opens the final report, diagrams and data model and locates shared artifacts quickly. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T60] Interview Q&A bank & cross-training</b> · M3 → review M5 · due Thu 03 Dec · 2 h</summary>

```markdown
**ID:** T60  |  **Workstream:** E7 Presentation  |  **Sprint:** Sprint 2
**Owner:** M3  |  **Reviewer:** M5
**Start:** 2026-12-01  |  **Due:** 2026-12-03 18:00  |  **Effort:** 2 h  |  **Priority:** P0
**Requirements / rubric refs:** Presentation rubric note on technical questions

### Description
Likely lecturer questions per diagram/entity/quality with model answers; each member must be able to explain ALL diagrams, not only their own.

### Acceptance criteria
- 30+ questions with answers
- Each member answered 5 questions outside their area in rehearsal

### Definition of Done
- [ ] **Completion** Write at least 30 interview questions with answers and record five questions answered by each member outside their own area.
- [ ] **Review** Check the sample answers against the actual diagrams and requirements and resolve inaccurate answers. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, use the final report and design files during cross-training, including the Customer Portal and PMS paths where relevant. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

<details><summary><b>[T61] Mock interview rehearsal & file-navigation check</b> · M5 → review M1 · due Thu 03 Dec · 2 h</summary>

```markdown
**ID:** T61  |  **Workstream:** E7 Presentation  |  **Sprint:** Sprint 2
**Owner:** M5  |  **Reviewer:** M1
**Start:** 2026-12-03  |  **Due:** 2026-12-03 18:00  |  **Effort:** 2 h  |  **Priority:** P0
**Requirements / rubric refs:** M1-P04

### Description
Timed rehearsal; practise opening every file (diagrams, ERD, report, board) quickly.

### Acceptance criteria
- Every member presented their part
- Gaps logged as issues and fixed before submission

### Definition of Done
- [ ] **Completion** Run the timed mock interview with every member presenting. Check that each diagram, ERD, report and board view can be opened quickly.
- [ ] **Review** Record feedback on unclear answers and missing files, and check that the owners resolved the gaps before submission. Record the assigned reviewer's approval and how the owner addressed feedback.
- [ ] **Integration** In Staging, rehearse opening the final Provider and shared squad materials from the same submission references. Record the result.

### Review log (TW-M02)
| # | Reviewer feedback | How the owner addressed it | Commit / PR link |
|---|---|---|---|
| 1 |  |  |  |
```
</details>

## 7. Templates

**Bug / defect found in review** (keeps the backlog honest — log issues found by reviewers as `bug`):

```markdown
**Found in:** #<task>  **Severity:** low/med/high
**Problem:** (e.g. Booking Svc uses REST to CP in component diagram but contract says Kafka)
**Fix:**
- [ ] Corrected in source
- [ ] Reviewer re-checked
- [ ] Merged to main (Staging)
```

**Stand-up minutes:**

```markdown
### Minutes
- **Date / time / place:**
- **Attendees:** M1 M2 M3 M4 M5   **Absent (reason):**
- **Scribe:**

| Member | Did (completed) | Doing (ongoing) | Blocks (tasks/conditions) |
|---|---|---|---|
| M1 |  |  |  |
| M2 |  |  |  |
| M3 |  |  |  |
| M4 |  |  |  |
| M5 |  |  |  |

**Squad / CP integration blockers:**

**Decisions & action items (link issues):**
```

## 8. Final rubric self-check (run on Thu 3 Dec)

- [ ] Exactly 1 BE container, 1 FE container, 2 BE component, 2 FE component diagrams (ARCH-D01–D03)
- [ ] Both BE component diagrams show internal comms + CP + an external system
- [ ] Every arrow has protocol (REST/Socket/Kafka); every box has tech + responsibility
- [ ] Ultimo features visible: gateway, discovery w/ credentials, rate limit, circuit breaker, Kafka req/resp + correlation + resend, DB per service, shards, Redis, booking redundancy, escrow, PMS via Kafka, headless components
- [ ] Complete data model incl. archive tables, shard keys, per-service ownership + squad data model
- [ ] 6 qualities × (2 advantages + 2 limitations) with concrete PP examples
- [ ] API contract in squad org repo: endpoint, protocol, description, typed JSON, example JSON
- [ ] ≥2 stand-ups per week with Did/Doing/Blocks, uploaded within 24 h
- [ ] Sprint Review & Retro records for both sprints + squad session
- [ ] <10% invalid Done tasks; every task has assignee, reviewer, dates, effort, DoD ticked, review log
- [ ] Charter submitted; contribution declaration with GitHub evidence and full names
- [ ] Every member can explain every diagram (rehearsed)
