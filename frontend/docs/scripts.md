# Scripts Documentation

This document describes each script in the `scripts` block of the `package.json` file, including its purpose, when to use it and some explanations regarding pre and post scripts.

---

## Development & Build

### start  

Runs `vite --host` and serves the application on port `3000` by default.

### build

Runs `vite build` and generates a production-ready static asset bundle that is later deployed inside an HTTP server.

#### Pre script {#prebuild}

Runs `tsc` (TypeScript compiler) that type-checks the codebase before building to catch type errors early.

### build:env

Writes environment variables to `build/env.js`.  This script is used to inject environment configuration into the build output for runtime use.

### preview

Runs `vite preview --port 4173` that serves the built app locally for preview/testing.

### generate:openapi {#generateopenapi}  

Runs the OpenAPI code generation, that generate TypeScript types from the backend OpenAPI spec. It keeps API types in sync with the backend. The actual command calls the `openapi-typescript` tool to fetch the OpenAPI spec from the backend and generate types in `src/types/OpenApiTypes.d.ts`.

### lint

Runs `eslint src` to lint the codebase in the `src` directory according to ESLint Flat Config (`eslint.config.mjs`). It generates a report of linting issues in the codebase.

### lint:fix

Runs `eslint src --fix`, which automatically fixes lint errors where possible. This is useful for quickly resolving simple issues without manual intervention.

---

## Testing & Coverage

### test:unit {#testunit}

Runs `vitest` to execute unit tests in the codebase and generate the coverage for it. It provides detailed output of the test results in a verbose way.

### test:unit:dev

Same as [test:unit](#testunit), but runs in watch mode, allowing developers to see test results in real-time as they make changes to the code.
