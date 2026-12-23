# SupportFlow – Task Tracker

> Bài tập 11 (Nâng cao) – Môn Lập trình Web  
> Deadline: 12:37 PM ngày 24/12/2026 (GMT+7)

## Phase 1: Research & Environment
- [x] Inspect local environment (Java 21.0.8, Maven 3.8.7, Docker 29.1.3, Git 2.54.0, Node 22.17.0)
- [x] Research official specs: RFC 6455, STOMP 1.2, Spring Framework WebSocket/STOMP, MDN WebSocket vs SSE, OWASP WebSocket Security
- [x] Write `docs/01-websocket-research.md`
- [x] Write `docs/02-technology-comparison.md`
- [x] Write `docs/references.md`

## Phase 2: Architecture & Project Scaffold
- [x] Create Spring Boot 3.5.16 Maven project + Maven Wrapper (`mvnw` / `mvnw.cmd`)
- [x] Configure Flyway migrations (H2 default + PostgreSQL 16 profile)
- [x] Bundle `@stomp/stompjs@7.0.0` locally for offline reliability
- [x] Write `docs/03-system-architecture.md` with Mermaid diagrams
- [x] Write `docs/04-database-design.md`

## Phase 3: Backend Core [P0]
- [x] Entities & Repositories (Role, User, Conversation, Message, QuickReply, Rating, Attachment)
- [x] Spring Security (Form login, BCrypt, CSRF, RBAC: CUSTOMER, AGENT, ADMIN)
- [x] DataInitializer (idempotent seed data for demo accounts & quick replies)
- [x] WebSocket + STOMP Config & ChannelInterceptor (strict CONNECT/SEND/SUBSCRIBE auth)
- [x] Conversation lifecycle (`WAITING -> ACTIVE -> CLOSED`) with atomic accept (concurrency safe)
- [x] Private messaging via `SimpMessagingTemplate.convertAndSendToUser`
- [x] Idempotent message persistence (`clientMessageId` unique constraint)

## Phase 4: Frontend UI [P0]
- [x] Login & Register pages (modern Indigo SaaS UI, Dark/Light mode)
- [x] E-commerce Storefront + Floating Live Chat Widget (Customer)
- [x] 3-Column Agent Dashboard (Sidebar, Chat Workspace, Customer Info Panel)
- [x] Admin Dashboard (real DB stats, agent management, conversation overview)

## Phase 5: Advanced Features [P1 & P2]
- [x] Real-time Typing Indicator (auto-expire)
- [x] Multi-tab Online/Offline Presence
- [x] Unread Message Count & Read Receipts
- [x] Auto-reconnect, heartbeat & missed message sync
- [x] Canned Responses (Quick Replies)
- [x] Search, filter, pagination, sorting by last activity
- [x] WebSocket rate limiting
- [x] Customer ratings after conversation close
- [x] Image attachment upload with validation & size limit
- [x] Export conversation history (`.txt` UTF-8)
- [x] Toast notifications & confirmation prompts

## Phase 6: Testing & QA
- [x] Unit tests & Concurrency test (dual agent accept) – 12/12 PASS
- [x] Security & isolation tests (Customer A vs B, unauthenticated, unauthorized subscribe)
- [x] Maven clean build & package (`target/supportflow-livechat-1.0.0.jar`)
- [x] Live HTTP, RBAC, and WebSocket Upgrade (`101 Switching Protocols`) verification via `curl`
- [ ] Browser E2E visual verification & screenshots (blocked: Chrome remote debugging not enabled on host)
- [x] Write `docs/06-testing-report.md`

## Phase 7: Documentation, Report & GitHub Prep
- [x] `docs/05-security.md`
- [x] `docs/07-api-documentation.md`
- [x] `docs/08-installation-guide.md`
- [x] `docs/09-demo-guide.md`
- [x] `docs/10-oral-exam-questions.md` (32 Q&A)
- [x] `docs/report/BAO_CAO_WEBSOCKET.md` (GitHub clean) & `BAO_CAO_WEBSOCKET_LOCAL.md` (gitignored)
- [x] `Dockerfile`, `docker-compose.yml`, `.github/workflows/ci.yml`, `README.md`
- [x] Two-round `FINAL_AUDIT.md`
