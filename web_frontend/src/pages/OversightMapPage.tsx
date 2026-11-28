import { useMemo, useState } from 'react';
import type { MapPoint } from '../api/oversight';
import { ErrorBox, Loading, useApi, useAsync } from '../components/common';
import { GeoMap, type MapMarker } from '../components/GeoMap';
import { LiveIndicator, PageHeader, ProductFilter, q } from '../components/ui';
import { STAGE_LABEL, productEmoji, productLabel } from '../lib/catalog';
import { shortDateTime } from '../lib/dates';
import { useLiveRefresh } from '../lib/live';
import { useRouter } from '../router';

const KINDS: [MapPoint['kind'], string, string][] = [
  ['LOT_ORIGIN', 'Origen de lotes', '🌱'],
  ['TRANSPORT', 'Transportes en curso', '🚚'],
  ['OFFER', 'Productos en mercado', '🧺'],
  ['NEED', 'Necesidades', '📋'],
];

/**
 * Mapa de supervisión (prompt §20, §35): origen de lotes, última posición GPS de transportes en tránsito y
 * publicaciones activas, solo con coordenadas registradas.
 */
export function OversightMapPage() {
  const api = useApi();
  const { navigate } = useRouter();
  const [kinds, setKinds] = useState<string[]>(['LOT_ORIGIN', 'TRANSPORT']);
  const [products, setProducts] = useState<string[]>([]);
  const key = `${kinds.join()}|${products.join()}`;
  const data = useAsync(() => (kinds.length ? api.mapPoints(q({ kind: kinds, productType: products, limit: 1000 })) : Promise.resolve([])), [api, key]);
  const live = useLiveRefresh(() => data.reload());
  const markers: MapMarker[] = useMemo(
    () =>
      (data.data ?? []).map((p) => ({
        id: `${p.kind}-${p.id}`,
        lat: p.latitude,
        lng: p.longitude,
        icon: p.kind === 'LOT_ORIGIN' ? productEmoji(p.productType) : KINDS.find((k) => k[0] === p.kind)?.[2],
        tone: p.kind === 'LOT_ORIGIN' ? 'origin' : p.kind === 'TRANSPORT' ? 'transport' : p.kind === 'OFFER' ? 'offer' : 'need',
        title:
          p.kind === 'LOT_ORIGIN'
            ? `${p.label} · ${productLabel(p.productType)}`
            : p.kind === 'TRANSPORT'
              ? `🚚 ${p.label} · ${p.productType ?? ''}`
              : `${productLabel(p.productType)} · ${p.label}`,
        detail: [p.reference, p.kind === 'LOT_ORIGIN' ? STAGE_LABEL[p.status] : null, p.kind === 'TRANSPORT' ? `GPS ${shortDateTime(p.at)}` : null].filter(Boolean).join(' · '),
        onClick: p.kind === 'LOT_ORIGIN' ? () => navigate(`/trazabilidad/lotes/${p.id}`) : undefined,
      })),
    [data.data, navigate],
  );
  const counts = Object.fromEntries(KINDS.map(([k]) => [k, (data.data ?? []).filter((p) => p.kind === k).length]));
  return (
    <section>
      <PageHeader title="Mapa de trazabilidad" subtitle="Solo se dibujan coordenadas registradas. Al tocar el origen de un lote se abre su trazabilidad." actions={<LiveIndicator state={live} />} />
      <div className="filter-panel card">
        <div className="chips" role="group" aria-label="Capas">
          {KINDS.map(([k, label, icon]) => (
            <button key={k} type="button" className={`chip${kinds.includes(k) ? ' on' : ''}`} aria-pressed={kinds.includes(k)} onClick={() => setKinds((v) => (v.includes(k) ? v.filter((x) => x !== k) : [...v, k]))}>
              {icon} {label} {data.data && kinds.includes(k) ? `(${counts[k]})` : ''}
            </button>
          ))}
        </div>
        <ProductFilter value={products} onChange={setProducts} />
      </div>
      {data.loading && <Loading />}
      {!!data.error && <ErrorBox error={data.error} onRetry={data.reload} />}
      <section className="card">
        <GeoMap markers={markers} height={560} emptyText="No hay elementos con coordenadas registradas para estas capas." />
        <p className="muted small">
          Las publicaciones y lotes sin coordenadas no aparecen en el mapa (se consultan en sus listados). Teselas © OpenStreetMap, solo para desarrollo y demostración.
        </p>
      </section>
    </section>
  );
}
