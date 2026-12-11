# NotifyHub Dashboard

Web dashboard for monitoring and managing NotifyHub notifications, templates, and webhook endpoints.

## Prerequisites

- Node.js 20+
- Running NotifyHub backend (default `http://localhost:8080`)

## Setup

```bash
cd dashboard
npm install
npm run dev
```

Open [http://localhost:3000](http://localhost:3000) and sign in with your tenant API key.

## Environment variables

| Variable | Default | Description |
|---|---|---|
| `NOTIFYHUB_API_URL` | `http://localhost:8080` | Base URL of the NotifyHub backend (server-side only) |

## Scripts

- `npm run dev` — Start development server on port 3000
- `npm run lint` — Run ESLint
- `npm test` — Run Vitest + Testing Library unit tests
- `npm run build` — Build production bundle
