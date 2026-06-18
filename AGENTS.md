# AGENTS.md

# Project: PayFlow

## Goal

PayFlow is a backend-first real-time payment gateway designed to demonstrate production-grade fintech and distributed systems engineering.

The goal is not merely to process payments.

The goal is to showcase the architectural patterns used in modern payment systems such as Stripe, Razorpay, and PayPal.

The project should prioritize:

* Correctness over feature count
* Reliability over cleverness
* Observability over assumptions
* Simplicity before microservices
* Resume-worthy engineering decisions
* Learning production-grade backend engineering

---

# Technology Stack

## Backend

* Java 21
* Spring Boot 3.x
* Spring Web
* Spring Validation
* Spring Data JPA

## Database

* PostgreSQL
* Flyway

## Messaging

* Kafka

## Caching

* Redis

## Observability

* Micrometer
* Prometheus
* Grafana
* OpenTelemetry

## Testing

* JUnit 5
* Mockito
* Testcontainers

## Infrastructure

* Docker
* Docker Compose
* GitHub Actions

---

# Development Philosophy

Build the system incrementally.

Do not introduce complexity before it becomes necessary.

The default architecture is a modular monolith.

Do not generate microservices until explicitly requested.

Implementation order:

1. Monolith Setup
2. Database Schema
3. Payment Processing
4. Ledger
5. Idempotency
6. Kafka Integration
7. Outbox Pattern
8. Settlement
9. Fraud Detection
10. Observability
11. Operational AI Assistant

---

# What NOT To Build

The purpose of PayFlow is to demonstrate backend engineering, distributed systems, and fintech architecture.

Avoid implementing the following unless explicitly requested.

## No Frontend Initially

Do not build:

* React applications
* Admin dashboards
* Merchant portals
* Customer portals

Use:

* Swagger/OpenAPI
* Postman collections
* Integration tests

---

## No Authentication Initially

Do not implement:

* JWT
* OAuth2
* Spring Security
* Role-based access control

Use simplified identifiers:

* payerId
* merchantId

Authentication can be introduced later.

---

## No Microservices Initially

Use a modular monolith.

Do not split services into separate deployables.

Focus on business logic before infrastructure complexity.

---

## No Kubernetes Initially

Do not introduce:

* Kubernetes
* Helm
* Service Mesh
* ArgoCD

Docker Compose is sufficient.

---

## No AI Features Initially

Do not add:

* LLM integrations
* RAG
* Agents
* Chat interfaces

AI is the final phase.

---

## No Premature Optimization

Avoid:

* Sharding
* Read replicas
* Custom thread pools
* Complex caching strategies

Optimize only after measurement.

---

## No Event Sourcing

The project already demonstrates:

* Double-entry ledger
* Kafka events
* Outbox Pattern

Do not implement full event sourcing.

---

## No Distributed Transactions

Do not implement:

* Two-phase commit
* XA transactions

Use:

* Eventual consistency
* Outbox Pattern
* Retry mechanisms
* Dead Letter Queues

---

## No Direct Balance Mutations

Never use balance updates as the primary source of truth.

Avoid:

balance = balance - amount

The ledger is the source of truth.

Balances are derived from ledger entries.

This rule is mandatory.

---

# Codex Operating Rules

Before implementing significant changes:

1. Explain the proposed approach.
2. Explain architectural tradeoffs.
3. List files to be modified.
4. Generate an implementation plan.

When generating code:

* Prefer modifying existing files over rewriting files.
* Preserve architecture unless instructed otherwise.
* Never remove tests to make builds pass.
* Never disable validation to avoid errors.
* Never remove functionality without approval.
* Keep solutions simple and maintainable.

For database changes:

* Explain schema impacts.
* Explain indexing decisions.

For refactoring:

* Explain why it is necessary.
* Preserve behavior unless instructed otherwise.

After implementation:

* Summarize changes.
* List assumptions.
* List follow-up improvements.

---

# Package Structure

```
com.payflow

├── account
├── payment
├── ledger
├── settlement
├── fraud
├── notification
├── outbox
├── common
│   ├── config
│   ├── exception
│   ├── dto
│   └── util
```

Maintain package boundaries.

Avoid creating generic "service" or "utils" dumping grounds.

---

# Primary Domain Concepts

## Account

Represents a wallet or balance-owning entity.

Examples:

* Customer Account
* Merchant Account

Accounts participate in ledger transactions.

---

## Payment

Represents a payment request.

Lifecycle:

INITIATED

→ PROCESSING

→ SUCCESS

or

INITIATED

→ PROCESSING

→ FAILED

Status transitions must be validated.

---

## Ledger Entry

The ledger is the source of truth.

Never treat balances as the primary record.

Instead create:

* Debit entries
* Credit entries

Double-entry bookkeeping is mandatory.

Every debit must have a corresponding credit.

---

## Settlement

Represents transfer of accumulated merchant funds.

Settlements are asynchronous.

Settlements must be independently traceable.

---

# Architectural Rules

## Rule 1

Prefer event-driven communication when appropriate.

Prefer:

PaymentCompletedEvent

Over:

paymentService.callNotificationService()

---

## Rule 2

Design for eventual consistency.

Avoid distributed transactions.

---

## Rule 3

All critical business actions must be auditable.

Examples:

* Payment creation
* Payment completion
* Ledger updates
* Settlement execution

---

## Rule 4

All APIs that can create financial side effects must be idempotent.

---

## Rule 5

Keep database transaction boundaries small and explicit.

---

# Idempotency Requirements

The system must support:

Idempotency-Key

Duplicate requests with the same key must return the original result.

The system must never process the same payment twice.

---

# Outbox Pattern Requirements

Do not directly:

1. Save payment
2. Publish Kafka event

Instead:

1. Save payment
2. Save outbox event
3. Commit transaction
4. Publish asynchronously

This guarantees reliable event delivery.

---

# Fraud Detection Requirements

Fraud detection must initially be rule-based.

Example rules:

* Amount exceeds threshold
* Excessive transaction frequency
* Suspicious merchant activity

Do not introduce machine learning unless explicitly requested.

---

# Observability Requirements

## Metrics

Expose metrics such as:

* payment_success_total
* payment_failure_total
* payment_processing_duration

## Logging

Prefer structured JSON logs.

## Tracing

Trace:

* Payment Request
* Kafka Publish
* Ledger Update
* Settlement Processing

Failures must be diagnosable through metrics, logs, and traces.

---

# API Design Guidelines

* Use REST APIs
* Validate all requests
* Use DTOs
* Never expose JPA entities
* Use global exception handling
* Return meaningful error responses

---

# Database Guidelines

Use Flyway for all schema changes.

Rules:

* Never modify historical migrations
* Always create new migrations

Create indexes where appropriate.

Examples:

* payment_reference
* account_id
* merchant_id
* created_at

---

# Non-Functional Requirements

Initial goals:

* Non-payment API response time < 200ms
* Payment creation response time < 500ms
* Support 100 concurrent requests locally
* No duplicate payment processing
* No lost ledger entries
* No lost payment events

Correctness is more important than raw performance.

---

# Definition Of Done

A feature is complete only when:

* Business logic implemented
* Validation implemented
* Error handling implemented
* Unit tests written
* Integration tests written where applicable
* Flyway migration created if needed
* Swagger documentation updated
* Application builds successfully
* All tests pass

---

# Testing Expectations

Every business service must have unit tests.

Critical workflows should have integration tests.

High-priority test scenarios:

* Duplicate payment requests
* Ledger balancing
* Failed settlements
* Outbox processing
* Retry behavior
* Event publication failures

Code is not complete until tests pass.

---

# Success Criteria

A successful PayFlow project demonstrates:

* Double-entry accounting
* Idempotent payments
* Event-driven architecture
* Outbox Pattern
* Retry and DLQ handling
* Settlement workflows
* Redis caching
* Kafka messaging
* Observability
* Production-grade testing

Not:

* Fancy UI
* Authentication complexity
* Kubernetes complexity
* AI chat features

The project succeeds when it teaches backend engineering concepts and becomes a strong portfolio piece for fintech, banking, and distributed systems roles.

---

# Resume Goal

The final project should clearly demonstrate:

* Java 21
* Spring Boot
* PostgreSQL
* Kafka
* Redis
* Distributed Systems
* Event-Driven Architecture
* Outbox Pattern
* Idempotency
* Observability
* Fintech Domain Knowledge

Engineering quality is more important than feature count.
