# ADR-0002: Local Ollama is the only model

## Status

Accepted for the MVP demo. This is a fintech constraint, not a temporary convenience.

## Context

ADR text, UI descriptions, and work items can describe payment and compliance flows. Sending that text to an external model provider is out of bounds for this demo, even with synthetic samples.

## Decision

All generation goes through `OllamaAiGateway`, which uses Spring AI's Ollama client. The default model is `llama3.1:8b`, set with `ARCHFACTORY_AI_MODEL` and `OLLAMA_BASE_URL`. Tests use `FakeAiGateway` and do not start Ollama. No other provider SDK is on the classpath.

## Alternatives

A hosted model with a private endpoint. Rejected for the MVP because the demo must run without an external AI account and without a path that could be pointed at one by changing a URL.

## Consequences

Quality and latency depend on the local machine. Structured output is validated and retried because small local models return malformed JSON. A future embedding feature must also use a local model. See the `TODO(real-integration)` on `AdrEmbedding`.
