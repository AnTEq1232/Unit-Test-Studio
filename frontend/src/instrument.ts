import * as Sentry from "@sentry/react";

/**
 * Reports errors and timings to Sentry. Without an address nothing is sent.
 * Pasted code, cookies, request contents and screen recordings must never be sent.
 */
Sentry.init({
  dsn: import.meta.env.VITE_SENTRY_DSN,
  environment: import.meta.env.MODE,
  integrations: (defaults) => [
    // Console messages could repeat the user's code
    ...defaults.filter((integration) => integration.name !== "Console"),
    // Clicks and interaction timings would include labels, which contain the names of the user's files
    Sentry.breadcrumbsIntegration({ dom: false }),
    Sentry.browserTracingIntegration({
      enableInp: false,
      // The editor consists of many small files, which would fill the report
      ignoreResourceSpans: ["resource.script", "resource.css"],
    }),
  ],
  // The application has one user, so every visit is timed
  tracesSampleRate: 1,
  dataCollection: {
    userInfo: false,
    cookies: false,
    httpHeaders: false,
    httpBodies: [],
    urlQueryParams: false,
    stackFrameVariables: false,
  },
});
