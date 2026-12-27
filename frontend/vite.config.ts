import { sentryVitePlugin } from "@sentry/bundler-plugins/vite";
import tailwindcss from "@tailwindcss/vite";
import react from "@vitejs/plugin-react";
import { loadEnv } from "vite";
import { defineConfig } from "vitest/config";

/** Set only during the Docker build. The .env in the repository root is not read here. */
const sentryToken = loadEnv("", ".", "SENTRY_AUTH_TOKEN").SENTRY_AUTH_TOKEN;

export default defineConfig({
  plugins: [
    react(),
    tailwindcss(),
    // Sends source maps to Sentry, so errors show the original code. They are not kept in the built files.
    // The Docker build provides the token, and SENTRY_ORG and SENTRY_PROJECT, which the plugin reads itself.
    sentryVitePlugin({
      disable: !sentryToken,
      telemetry: false,
      release: { create: false, inject: false },
      // The application must build even when Sentry rejects the token or is not available
      errorHandler: (error) => console.warn(`Source maps were not sent to Sentry: ${error.message}`),
    }),
  ],
  // The .env in the repository root. Only names starting with VITE_ reach the browser.
  envDir: "..",
  resolve: {
    // Monaco carries its own copy of DOMPurify with a known vulnerability, so the fixed package replaces it.
    // Remove this and the override in package.json when Monaco updates it.
    alias: [{ find: /^\.\/dompurify\/dompurify\.js$/, replacement: "dompurify" }],
  },
  server: {
    // Local access only
    host: "127.0.0.1",
    port: 5173,
    strictPort: true,
    // The browser talks to one address, so the cookies work and CORS is not needed.
    // There is no timeout here, because generating tests can take 5 minutes.
    proxy: { "/api": "http://127.0.0.1:8080" },
  },
  // The code editor alone is larger than the default limit, and it is served locally
  build: { chunkSizeWarningLimit: 4000 },
  test: {
    environment: "jsdom",
    setupFiles: "./src/test/setup.ts",
  },
});
