import type { TrackingPoint } from '../api/types';

export interface ProjectedPoint {
  x: number;
  y: number;
  point: TrackingPoint;
}

/**
 * Proyección equirectangular local de los puntos GPS a un lienzo SVG (sin mapa base ni servicios
 * externos). Conserva la proporción: la longitud se escala por cos(latitud media).
 * Los puntos se ordenan por capturedAt (no por orden de llegada: hubo sincronización offline).
 */
export function projectRoute(points: TrackingPoint[], width: number, height: number, padding = 16): ProjectedPoint[] {
  if (points.length === 0) return [];
  const sorted = [...points].sort((a, b) => Date.parse(a.capturedAt) - Date.parse(b.capturedAt));
  const meanLat = sorted.reduce((s, p) => s + p.latitude, 0) / sorted.length;
  const k = Math.cos((meanLat * Math.PI) / 180);
  const xs = sorted.map((p) => p.longitude * k);
  const ys = sorted.map((p) => p.latitude);
  const minX = Math.min(...xs), maxX = Math.max(...xs);
  const minY = Math.min(...ys), maxY = Math.max(...ys);
  const spanX = maxX - minX, spanY = maxY - minY;
  const span = Math.max(spanX, spanY);
  const innerW = width - 2 * padding, innerH = height - 2 * padding;
  const scale = span === 0 ? 0 : Math.min(innerW / (spanX || span), innerH / (spanY || span));
  const offX = padding + (innerW - spanX * scale) / 2;
  const offY = padding + (innerH - spanY * scale) / 2;
  return sorted.map((p, i) => ({
    x: span === 0 ? width / 2 : offX + (xs[i] - minX) * scale,
    y: span === 0 ? height / 2 : offY + (maxY - ys[i]) * scale, // norte arriba
    point: p,
  }));
}

/** Distancia aproximada (haversine) del recorrido en km, en orden de captura. */
export function routeDistanceKm(points: TrackingPoint[]): number {
  const sorted = [...points].sort((a, b) => Date.parse(a.capturedAt) - Date.parse(b.capturedAt));
  const R = 6371;
  let total = 0;
  for (let i = 1; i < sorted.length; i++) {
    const a = sorted[i - 1], b = sorted[i];
    const dLat = ((b.latitude - a.latitude) * Math.PI) / 180;
    const dLon = ((b.longitude - a.longitude) * Math.PI) / 180;
    const h =
      Math.sin(dLat / 2) ** 2 +
      Math.cos((a.latitude * Math.PI) / 180) * Math.cos((b.latitude * Math.PI) / 180) * Math.sin(dLon / 2) ** 2;
    total += 2 * R * Math.asin(Math.sqrt(h));
  }
  return total;
}

/** Tramos sin puntos más largos que el doble del intervalo configurado (p. ej. app cerrada o sin GPS). */
export function captureGaps(points: TrackingPoint[], intervalMinutes: number): { from: string; to: string; minutes: number }[] {
  const sorted = [...points].sort((a, b) => Date.parse(a.capturedAt) - Date.parse(b.capturedAt));
  const gaps: { from: string; to: string; minutes: number }[] = [];
  for (let i = 1; i < sorted.length; i++) {
    const minutes = (Date.parse(sorted[i].capturedAt) - Date.parse(sorted[i - 1].capturedAt)) / 60000;
    if (minutes > intervalMinutes * 2) gaps.push({ from: sorted[i - 1].capturedAt, to: sorted[i].capturedAt, minutes: Math.round(minutes) });
  }
  return gaps;
}
