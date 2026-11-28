import { defineConfig } from 'vitest/config';

// Pruebas contra el backend real. Requiere AGRORUTA_BACKEND_URL (p. ej. http://localhost:8081).
export default defineConfig({
  test: {
    environment: 'node',
    globals: true,
    include: ['src/**/*.integration.test.ts'],
    testTimeout: 60000,
  },
});
