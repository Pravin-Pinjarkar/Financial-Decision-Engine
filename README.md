# FINVIEW --- Financial Decision Intelligence Platform

**Official Website:** <https://www.fview.website>

------------------------------------------------------------------------

FINVIEW is an institutional financial decision intelligence platform
that brings together four financial technology capabilities in one
unified application: liquidity optimization, intent-based payment
security, customer financial digital twins, and cross-border payment
management.

------------------------------------------------------------------------

**Deployment:** FINVIEW is available through its deployed website. This
README describes the platform at a public, high level and intentionally
excludes private infrastructure details, credentials, internal service
addresses, and sensitive implementation information.

------------------------------------------------------------------------

## Overview

Financial institutions often use separate systems to manage treasury
liquidity, payment fraud, customer lending, and international payments.
FINVIEW brings these capabilities together to support more informed,
secure, and efficient financial operations.

------------------------------------------------------------------------

## Core Modules

### 1. Linear Liquidity Optimization

-   Supports monitoring and analysis of institutional liquidity.

------------------------------------------------------------------------

-   Considers cash reserves, liquidity requirements, and operational
    constraints.

------------------------------------------------------------------------

-   Uses mathematical optimization to help evaluate fund allocation
    decisions.

------------------------------------------------------------------------

-   Integrates with the HiGHS linear programming solver.

------------------------------------------------------------------------

### 2. Intent-Based Payment Security

-   Assesses payment activity using behavioural and contextual signals.

------------------------------------------------------------------------

-   Supports risk classification to help identify potentially suspicious
    payment requests.

------------------------------------------------------------------------

-   Provides contextual interventions, such as additional verification
    and cooling-off workflows.

------------------------------------------------------------------------

-   Uses machine-learning-based inference as part of the risk assessment
    process.

------------------------------------------------------------------------

### 3. Customer Financial Digital Twins

-   Builds digital representations of customer financial profiles.

------------------------------------------------------------------------

-   Models income, recurring expenses, and discretionary cash flow.

------------------------------------------------------------------------

-   Supports financial scenario analysis and loan stress simulations.

------------------------------------------------------------------------

-   Provides structured loan negotiation and repayment restructuring
    workflows.

------------------------------------------------------------------------

### 4. Cross-Border Payment Management

-   Supports international payment initiation and operational review.

------------------------------------------------------------------------

-   Provides foreign-exchange conversion information.

------------------------------------------------------------------------

-   Compares available payment routes using factors such as cost,
    settlement time, and route capacity.

------------------------------------------------------------------------

-   Supports risk review and sandbox payment simulation.

------------------------------------------------------------------------

-   Provides transaction status monitoring.

------------------------------------------------------------------------

## System Architecture

The following high-level diagram illustrates how the main parts of
FINVIEW fit together. It intentionally omits private deployment
addresses, ports, credentials, and internal infrastructure identifiers.

``` mermaid
flowchart TD
    User([Institutional User])
    Frontend[React + JavaScript Web Application]

    subgraph Backend[Spring Boot Backend]
        Auth[Authentication and Access Control]
        API[Application API Layer]

        subgraph Modules[Financial Intelligence Modules]
            Liquidity[Liquidity Optimization]
            Intent[Intent-Based Payment Security]
            Twin[Customer Financial Digital Twin]
            CrossBorder[Cross-Border Payment Management]
        end
    end

    subgraph Optimization[Optimization Service]
        FastAPI[Python FastAPI Service]
        HiGHS[HiGHS Linear Programming Solver]
        FastAPI --> HiGHS
    end

    Database[(MongoDB Atlas)]

    User --> Frontend
    Frontend -->|Secure application requests| Auth
    Auth --> API
    API --> Liquidity
    API --> Intent
    API --> Twin
    API --> CrossBorder

    Liquidity -.->|Optimization requests| FastAPI
    Modules --> Database
```

------------------------------------------------------------------------

## Architecture Components

-   **Web Application:** Provides the user interface for the four
    financial modules.

------------------------------------------------------------------------

-   **Backend:** Handles application APIs, business logic,
    authentication, and access control.

------------------------------------------------------------------------

-   **Liquidity Optimization Service:** Uses Python and HiGHS to solve
    supported linear optimization problems.

------------------------------------------------------------------------

-   **Intent Security Engine:** Performs payment risk assessment using
    behavioural and contextual signals, with machine-learning inference.

------------------------------------------------------------------------

-   **Digital Twin Services:** Manage financial profiles, scenario
    analysis, and loan restructuring workflows.

------------------------------------------------------------------------

-   **Cross-Border Services:** Support FX information, route comparison,
    risk review, and sandbox payment workflows.

------------------------------------------------------------------------

-   **Database:** MongoDB Atlas provides persistent application data
    storage.

------------------------------------------------------------------------

## How the Modules Work Together

FINVIEW combines the four modules into a shared financial decision
platform:

1.  **Understand financial position:** Digital Twin capabilities provide
    financial context and customer-level insights.

------------------------------------------------------------------------

2.  **Assess payment intent:** Intent Security evaluates payment
    behaviour and identifies activity that may require additional
    review.

------------------------------------------------------------------------

3.  **Plan liquidity:** Liquidity Optimization helps assess available
    funds and evaluate allocation decisions.

------------------------------------------------------------------------

4.  **Manage payments:** Cross-Border Payment capabilities support
    international payment review, route comparison, and processing
    workflows.

------------------------------------------------------------------------

The modules provide complementary capabilities. The exact workflow and
data exchange depend on the enabled application features and user
permissions.

------------------------------------------------------------------------

## Platform Capabilities

-   Unified financial intelligence experience.

------------------------------------------------------------------------

-   Role-based access for institutional workflows.

------------------------------------------------------------------------

-   Human review and approval capabilities for applicable decisions.

------------------------------------------------------------------------

-   Mathematical optimization and financial scenario analysis.

------------------------------------------------------------------------

-   Machine-learning-assisted payment risk assessment.

------------------------------------------------------------------------

-   Cross-border foreign-exchange and route comparison.

------------------------------------------------------------------------

-   Sandbox-based payment simulation.

------------------------------------------------------------------------

-   Audit-oriented operational workflows.

------------------------------------------------------------------------

## Technology Stack

### Backend

-   Java 17

------------------------------------------------------------------------

-   Spring Boot

------------------------------------------------------------------------

-   Spring Security

------------------------------------------------------------------------

-   Spring Data MongoDB

------------------------------------------------------------------------

-   Apache Maven

------------------------------------------------------------------------

### Frontend

-   React

------------------------------------------------------------------------

-   JavaScript

------------------------------------------------------------------------

-   Vite

------------------------------------------------------------------------

-   Tailwind CSS

------------------------------------------------------------------------

-   Recharts and Chart.js

------------------------------------------------------------------------

-   TanStack Query

------------------------------------------------------------------------

### Optimization Service

-   Python

------------------------------------------------------------------------

-   FastAPI

------------------------------------------------------------------------

-   Pydantic

------------------------------------------------------------------------

-   HiGHS Linear Programming Solver

------------------------------------------------------------------------

### Data and Infrastructure

-   MongoDB Atlas

------------------------------------------------------------------------

-   Deployed web application and backend services

------------------------------------------------------------------------

-   Managed deployment and hosting environments

------------------------------------------------------------------------

Specific production infrastructure addresses, database identifiers,
credentials, tokens, and internal configuration values are intentionally
not published in this repository documentation.

------------------------------------------------------------------------

## Deployment

Production updates are delivered through the project's deployment
workflow. After a successful deployment, users can access the updated
application through the official website listed at the top of this
README.

------------------------------------------------------------------------

Deployment configuration, environment variables, credentials, private
service addresses, and operational secrets must be maintained in the
appropriate hosting-provider settings and must never be committed to a
public README or source repository.

------------------------------------------------------------------------

## Security and Privacy

FINVIEW includes authentication, authorization, and role-based access
capabilities for institutional workflows.

------------------------------------------------------------------------

For security, this public documentation does not disclose:

-   Passwords, API keys, access tokens, OAuth client secrets, or private
    credentials.

------------------------------------------------------------------------

-   Database connection strings, database names, or private database
    details.

------------------------------------------------------------------------

-   Internal service URLs, private deployment addresses, or
    infrastructure identifiers.

------------------------------------------------------------------------

-   Sensitive authentication implementation details.

------------------------------------------------------------------------

-   Private customer, transaction, or institutional records.

------------------------------------------------------------------------

Never commit `.env` files, secret keys, credentials, production tokens,
or real customer data to source control. Use the hosting platform's
secure environment-variable configuration.

------------------------------------------------------------------------

## Development Team

**Developed by FINVIEW Security Team**

-   Pravin Pinjarkar

------------------------------------------------------------------------

-   Sakshi Tupe

------------------------------------------------------------------------

-   Arnav Sowale

------------------------------------------------------------------------

-   Sayali Wagh

------------------------------------------------------------------------
