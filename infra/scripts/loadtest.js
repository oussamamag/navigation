// Ramps 0->30 VUs through the real auth flow (login + /auth/me + /flights) using the seeded
// demo accounts from DataInitializer. Usage and measured results: docs/DEPLOYMENT.md #7ter.
import http from "k6/http";
import { check, sleep } from "k6";
import { Rate, Trend } from "k6/metrics";

const BASE = __ENV.BASE_URL || "http://localhost:8085";

const loginFailRate = new Rate("login_failures");
const flightsDuration = new Trend("flights_duration");

export const options = {
  scenarios: {
    ramping_users: {
      executor: "ramping-vus",
      startVUs: 0,
      stages: [
        { duration: "15s", target: 10 },
        { duration: "15s", target: 30 },
        { duration: "30s", target: 30 },
        { duration: "10s", target: 0 },
      ],
      gracefulRampDown: "5s",
    },
  },
  thresholds: {
    http_req_duration: ["p(95)<800"],
    http_req_failed: ["rate<0.01"],
  },
};

const USERS = [
  ["admin", "Admin@123"],
  ["superviseur", "Super@1234"],
  ["atc", "Atc@12345"],
  ["piste", "Piste@1234"],
  ["ais", "Ais@12345"],
  ["rh", "Rh@12345"],
  ["qualite", "Qualite@1"],
  ["consultation", "Consult@1"],
];

export default function () {
  const [username, password] = USERS[__VU % USERS.length];

  // Login
  const loginRes = http.post(
    `${BASE}/api/v1/auth/login`,
    JSON.stringify({ username, password }),
    { headers: { "Content-Type": "application/json" } }
  );
  // SPEC §9.1 MFA: /auth/login now returns { status, token, mfaChallenge } rather than a flat
  // token, so a login can require a second TOTP step. None of these load-test demo accounts have
  // MFA enabled, so status is always AUTHENTICATED and token.accessToken is populated directly.
  const loginOk = check(loginRes, {
    "login status 200": (r) => r.status === 200,
    "login returns token": (r) => !!r.json("token.accessToken"),
  });
  loginFailRate.add(!loginOk);
  if (!loginOk) {
    sleep(1);
    return;
  }
  const token = loginRes.json("token.accessToken");
  const authHeaders = { headers: { Authorization: `Bearer ${token}` } };

  // Authenticated read: current user
  const meRes = http.get(`${BASE}/api/v1/auth/me`, authHeaders);
  check(meRes, { "me status 200": (r) => r.status === 200 });

  // Authenticated read: flights list (core business data)
  const flightsRes = http.get(`${BASE}/api/v1/flights`, authHeaders);
  flightsDuration.add(flightsRes.timings.duration);
  check(flightsRes, {
    "flights status 200 or 403": (r) => r.status === 200 || r.status === 403,
  });

  sleep(1);
}
