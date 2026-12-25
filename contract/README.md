# Contract

The single source of truth for everything that crosses a component boundary. Every component tests against the files here.

| File | Owns |
|---|---|
| [`envelope.md`](envelope.md) | HPKE envelope, pairing, batches, receipts, resend rules. |
| [`events.md`](events.md) | Event types and their allowed fields. |
| [`api.md`](api.md) | The page API under `/api/*`. |
| [`openapi.json`](openapi.json) | The same API and the ingest endpoints as an OpenAPI spec, generated from the backend. |
| [`native-messaging.md`](native-messaging.md) | Messages between the browser extension and the desktop agent. |
| [`fixtures/`](fixtures) | Example events: `valid.json` must be accepted as is; `forbidden.json` lists events whose disallowed fields must be dropped or which must be rejected, with the expected outcome. |
| [`vectors/`](vectors) | Envelope test vectors, one file per producer. |
| [`keys/`](keys) | The **test-only** key pair. It is public on purpose. Production refuses its kid. |

## Test vectors

Each implementation that seals envelopes writes its own vector file, `vectors/<producer>.json`, in the format produced by `tools/cmd/vectorgen`, and every implementation's test suite verifies all vector files:

- open `request` with the test private key and check `plaintext`;
- export the response key and compare it with `response_key`;
- open `response` with that key and check `response_plaintext`.

`go run ./cmd/vectorcheck` (from `tools/`) checks every file in one go.

## The OpenAPI spec

`openapi.json` comes from the backend's code, and a backend test fails when it is stale. `api.md` says what the fields mean; the spec says which ones exist. `frontend/src/contract.ts` checks the page's types against it. After changing a resource or a DTO:

```sh
cd backend && ./mvnw test -Dtest=OpenApiFileTest -Dopenapi.write=true
cd ../frontend && npm run contract && npm run typecheck
```

The login form and the encrypted ingest bodies are described by hand in `backend/src/main/resources/META-INF/openapi.yaml`.

## Changing the contract

Bump `contract_version` in `envelope.md` and `events.md` for any incompatible change. The server must accept a new version before any collector sends it.
