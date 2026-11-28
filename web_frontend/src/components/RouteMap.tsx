import type { TrackingPoint } from '../api/types';
import { formatDateTime } from '../lib/format';
import { projectRoute } from '../lib/route';

/**
 * Trazado del recorrido en SVG (sin mapa base). Muestra la forma y el orden del recorrido por hora de
 * captura; no sustituye a un mapa georreferenciado (pendiente).
 */
export function RouteMap({ points, width = 640, height = 360 }: { points: TrackingPoint[]; width?: number; height?: number }) {
  if (points.length === 0) return <p className="muted">Aún no hay puntos GPS registrados.</p>;
  const projected = projectRoute(points, width, height);
  const path = projected.map((p, i) => `${i === 0 ? 'M' : 'L'}${p.x.toFixed(1)},${p.y.toFixed(1)}`).join(' ');
  const first = projected[0];
  const last = projected[projected.length - 1];
  return (
    <figure className="route">
      <svg viewBox={`0 0 ${width} ${height}`} role="img" aria-label={`Recorrido con ${points.length} puntos GPS`}>
        <rect x={0} y={0} width={width} height={height} className="route-bg" />
        <path d={path} className="route-line" />
        {projected.map((p) => (
          <circle key={p.point.id} cx={p.x} cy={p.y} r={3} className="route-point">
            <title>
              {formatDateTime(p.point.capturedAt)} · ±{p.point.gpsAccuracyMeters ?? '?'} m
            </title>
          </circle>
        ))}
        {/* El final primero y el inicio encima (más pequeño): si coinciden, ambos quedan visibles. */}
        <circle cx={last.x} cy={last.y} r={8} className="route-end" />
        <circle cx={first.x} cy={first.y} r={4.5} className="route-start" />
      </svg>
      <figcaption className="muted">
        ● verde: primer punto ({formatDateTime(first.point.capturedAt)}) · ● rojo: último ({formatDateTime(last.point.capturedAt)}). Norte arriba;
        proyección local sin mapa base.
      </figcaption>
    </figure>
  );
}
