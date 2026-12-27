import tailwindcss from "@tailwindcss/vite";
import react from "@vitejs/plugin-react";
import { defineConfig } from "vitest/config";

export default defineConfig({
  plugins: [react(), tailwindcss()],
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
