# ADR-0001: Modular monolith for the ArchFactory MVP

## Status

Accepted for the MVP demo.

## Context

The Architecture & R&D demo has to show three flows in three days: generative UI, a software-factory loop, and ADR review, plus a shared audit and approval gate. The team is small and the demo runs on one machine.

## Decision

Ship one Spring Boot process with packages `review`, `genui`, `factory`, `audit`, `approval`, `ai`, `integration.ado`, and `integration.gitlab`. The Angular app is a separate process. Packages talk through Spring beans, not over the network.

## Alternatives

Separate deployable services for each feature. That matches a later platform shape and was set aside because the demo does not need independent scaling, and a network hop would hide the shared approval and audit path.

## Consequences

A change to one package still builds the whole backend. The package boundaries are the seam if a module is extracted later. Cross-module calls stay in-process and are easy to trace in one log.
