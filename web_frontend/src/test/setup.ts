import '@testing-library/jest-dom/vitest';
import { vi } from 'vitest';

// Sin WebSocket en las pruebas de páginas: los paneles funcionan solo con REST ("Sin tiempo real").
vi.stubGlobal('WebSocket', undefined);
// Descargas CSV: jsdom no implementa object URLs.
URL.createObjectURL = vi.fn(() => 'blob:test');
URL.revokeObjectURL = vi.fn();
