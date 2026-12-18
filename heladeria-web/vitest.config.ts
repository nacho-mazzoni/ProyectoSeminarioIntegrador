import { fileURLToPath } from "node:url";
import { configDefaults, defineConfig } from "vitest/config";

export default defineConfig({
  resolve: {
    alias: {
      "@": fileURLToPath(new URL("./src", import.meta.url)),
    },
  },
  test: {
    environment: "node",
    // e2e/ holds the Playwright tests (npm run e2e).
    exclude: [...configDefaults.exclude, "e2e/**"],
  },
});
