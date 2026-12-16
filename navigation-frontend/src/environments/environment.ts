/**
 * API is same-origin: dev uses the Angular proxy (proxy.conf.json -> localhost:8085),
 * prod is served behind nginx which proxies /api to the backend. So apiUrl stays relative.
 */
export const environment = {
  production: false,
  apiUrl: '',
};
