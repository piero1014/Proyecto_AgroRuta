import L from 'leaflet';
import 'leaflet/dist/leaflet.css';
import { useEffect, useRef } from 'react';

/**
 * Mapa georreferenciado con Leaflet y teselas de OpenStreetMap (ADR-047/048). Solo dibuja coordenadas
 * registradas: nunca interpola ni inventa posiciones. Las teselas públicas de OSM sirven para desarrollo y
 * demostración; producción requiere un proveedor con acuerdo de uso (pendiente documentado).
 */
export interface MapMarker {
  id: string;
  lat: number;
  lng: number;
  /** Texto del popup (se inserta como texto, nunca como HTML). */
  title: string;
  detail?: string;
  /** Emoji del marcador. */
  icon?: string;
  tone?: 'origin' | 'transport' | 'destination' | 'point' | 'offer' | 'need';
  onClick?: () => void;
}

export interface MapLine {
  id: string;
  points: [number, number][];
  dashed?: boolean;
  tone?: 'route' | 'link';
  title?: string;
}

const TILE_URL = 'https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png';

function popup(m: MapMarker): HTMLElement {
  const el = document.createElement('div');
  const t = document.createElement('strong');
  t.textContent = m.title;
  el.appendChild(t);
  if (m.detail) {
    const d = document.createElement('div');
    d.textContent = m.detail;
    el.appendChild(d);
  }
  return el;
}

export function GeoMap({ markers, lines = [], height = 420, emptyText }: { markers: MapMarker[]; lines?: MapLine[]; height?: number; emptyText?: string }) {
  const host = useRef<HTMLDivElement>(null);
  const map = useRef<L.Map | null>(null);
  const layer = useRef<L.LayerGroup | null>(null);

  useEffect(() => {
    if (!host.current || map.current) return;
    try {
      const m = L.map(host.current, { scrollWheelZoom: false, attributionControl: true }).setView([-12.05, -77.04], 9);
      L.tileLayer(TILE_URL, {
        maxZoom: 18,
        attribution: '&copy; colaboradores de <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
      }).addTo(m);
      layer.current = L.layerGroup().addTo(m);
      map.current = m;
    } catch {
      map.current = null; // entorno sin soporte de mapas (p. ej. pruebas)
    }
    return () => {
      map.current?.remove();
      map.current = null;
    };
  }, []);

  useEffect(() => {
    const m = map.current;
    const g = layer.current;
    if (!m || !g) return;
    try {
      draw(m, g);
    } catch {
      // sin tamaño de pantalla (pruebas) o datos inválidos: el resto de la página sigue funcionando
    }
  }, [markers, lines]);

  function draw(m: L.Map, g: L.LayerGroup) {
    g.clearLayers();
    const bounds: L.LatLngExpression[] = [];
    for (const line of lines) {
      if (line.points.length < 2) continue;
      const pl = L.polyline(line.points, {
        className: `map-line map-line-${line.tone ?? 'route'}`,
        dashArray: line.dashed ? '6 6' : undefined,
        weight: line.tone === 'link' ? 2 : 4,
      });
      if (line.title) pl.bindTooltip(line.title, { sticky: true });
      pl.addTo(g);
      bounds.push(...line.points);
    }
    for (const mk of markers) {
      const icon = L.divIcon({
        className: `map-pin map-pin-${mk.tone ?? 'point'}`,
        html: `<span>${mk.icon ?? '•'}</span>`,
        iconSize: mk.tone === 'point' ? [14, 14] : [30, 30],
        iconAnchor: mk.tone === 'point' ? [7, 7] : [15, 15],
      });
      const marker = L.marker([mk.lat, mk.lng], { icon, title: mk.title, keyboard: true }).bindPopup(popup(mk));
      if (mk.onClick) marker.on('click', mk.onClick);
      marker.addTo(g);
      bounds.push([mk.lat, mk.lng]);
    }
    if (bounds.length === 1) m.setView(bounds[0], 13);
    else if (bounds.length > 1) m.fitBounds(L.latLngBounds(bounds), { padding: [30, 30], maxZoom: 15 });
  }

  return (
    <div className="geo-map-wrap">
      <div ref={host} className="geo-map" style={{ height }} role="region" aria-label="Mapa" />
      {markers.length === 0 && lines.length === 0 && emptyText && <p className="geo-map-empty">{emptyText}</p>}
    </div>
  );
}
