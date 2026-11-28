import { useState, type ReactNode } from 'react';
import { describeError } from '../api/client';
import type { Query } from '../api/oversight';
import { productEmoji, productLabel } from '../lib/catalog';
import { PRESETS, presetRange, type PresetKey } from '../lib/dates';
import { saveBlob } from '../lib/download';
import type { LiveState } from '../lib/live';
import { Link } from '../router';
import { useApi, useAsync } from './common';

export function PageHeader({ title, subtitle, actions }: { title: string; subtitle?: ReactNode; actions?: ReactNode }) {
  return (
    <header className="page-header">
      <div>
        <h1>{title}</h1>
        {subtitle && <p className="muted">{subtitle}</p>}
      </div>
      {actions && <div className="page-actions">{actions}</div>}
    </header>
  );
}

/** Indicador KPI: número principal, etiqueta y nota; si tiene destino, es un enlace al detalle. */
export function Kpi({ label, value, note, to, icon, tone }: { label: string; value: ReactNode; note?: ReactNode; to?: string; icon?: string; tone?: 'warn' }) {
  const body = (
    <>
      <span className="kpi-label">
        {icon && <span aria-hidden="true">{icon} </span>}
        {label}
      </span>
      <span className="kpi-value">{value}</span>
      {note && <span className="kpi-note">{note}</span>}
    </>
  );
  const cls = `kpi${tone ? ` kpi-${tone}` : ''}`;
  return to ? (
    <Link to={to} className={`${cls} kpi-link`}>
      {body}
    </Link>
  ) : (
    <div className={cls}>{body}</div>
  );
}

/** Insignia de estado: siempre texto + punto (nunca solo color). tone: active | completed | warn | danger | muted. */
export function Badge({ tone = 'muted', children }: { tone?: string; children: ReactNode }) {
  return <span className={`pill pill-${tone}`}>{children}</span>;
}

export function ProductName({ code }: { code: string | null | undefined }) {
  return (
    <span className="product-name">
      <span aria-hidden="true">{productEmoji(code)}</span> {productLabel(code)}
    </span>
  );
}

export function LiveIndicator({ state }: { state: LiveState }) {
  const text = state === 'live' ? 'En vivo' : state === 'connecting' ? 'Conectando…' : 'Sin tiempo real';
  return (
    <span className={`live live-${state}`} title="Avisos del servidor por WebSocket; los datos siempre se leen por REST">
      <span className="live-dot" aria-hidden="true" /> {text}
    </span>
  );
}

/** Rango de fechas con preajustes (Hoy, 7 días, 30 días, 3/6 meses, 1 año) y personalizado. */
export function DateRange({
  value,
  onChange,
  presets = true,
  allowEmpty = false,
}: {
  value: { from: string; to: string; preset?: PresetKey | 'all' };
  onChange: (v: { from: string; to: string; preset?: PresetKey | 'all' }) => void;
  presets?: boolean;
  allowEmpty?: boolean;
}) {
  const invalid = value.from && value.to && value.from > value.to;
  return (
    <div className="date-range">
      {presets && (
        <div className="segmented" role="group" aria-label="Periodo">
          {allowEmpty && (
            <button type="button" className={value.preset === 'all' ? 'on' : undefined} onClick={() => onChange({ from: '', to: '', preset: 'all' })}>
              Todo
            </button>
          )}
          {PRESETS.map(([k, label]) => (
            <button
              key={k}
              type="button"
              className={value.preset === k ? 'on' : undefined}
              onClick={() => (k === 'custom' ? onChange({ ...value, preset: 'custom' }) : onChange({ ...presetRange(k), preset: k }))}
            >
              {label}
            </button>
          ))}
        </div>
      )}
      {(!presets || value.preset === 'custom') && (
        <span className="date-inputs">
          <label>
            Desde <input type="date" value={value.from} max={value.to || undefined} onChange={(e) => onChange({ ...value, from: e.target.value, preset: 'custom' })} />
          </label>
          <label>
            Hasta <input type="date" value={value.to} min={value.from || undefined} onChange={(e) => onChange({ ...value, to: e.target.value, preset: 'custom' })} />
          </label>
          {invalid && <span className="error-inline">La fecha inicial es posterior a la final</span>}
        </span>
      )}
    </div>
  );
}

/** Selección múltiple de productos con los tipos que realmente existen en el sistema (GET /oversight/product-types). */
export function ProductFilter({ value, onChange }: { value: string[]; onChange: (v: string[]) => void }) {
  const api = useApi();
  const types = useAsync(() => api.productTypes(), [api]);
  if (types.loading) return <span className="muted small">Cargando productos…</span>;
  if (!types.data || types.data.length === 0) return <span className="muted small">Sin productos registrados</span>;
  const toggle = (c: string) => onChange(value.includes(c) ? value.filter((x) => x !== c) : [...value, c]);
  return (
    <div className="chips" role="group" aria-label="Tipo de producto">
      {types.data.map((c) => (
        <button key={c} type="button" className={`chip${value.includes(c) ? ' on' : ''}`} aria-pressed={value.includes(c)} onClick={() => toggle(c)}>
          {productEmoji(c)} {productLabel(c)}
        </button>
      ))}
      {value.length > 0 && (
        <button type="button" className="link-button" onClick={() => onChange([])}>
          Todos
        </button>
      )}
    </div>
  );
}

export function SearchBox({ value, onChange, placeholder }: { value: string; onChange: (v: string) => void; placeholder: string }) {
  return (
    <input className="search" type="search" aria-label={placeholder} placeholder={placeholder} value={value} onChange={(e) => onChange(e.target.value)} />
  );
}

/** Descarga CSV de la vista actual: el servidor aplica exactamente los mismos filtros y registra la exportación. */
export function ExportButton({ dataset, query, lotId, label = 'Exportar CSV' }: { dataset?: string; query?: Query; lotId?: string; label?: string }) {
  const api = useApi();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  return (
    <span className="export">
      <button
        type="button"
        className="secondary"
        disabled={busy}
        onClick={async () => {
          setBusy(true);
          setError(null);
          try {
            const { blob, filename } = lotId ? await api.exportTraceability(lotId) : await api.exportCsv(dataset ?? '', query);
            saveBlob(blob, filename);
          } catch (e) {
            setError(describeError(e));
          } finally {
            setBusy(false);
          }
        }}
      >
        ⬇ {busy ? 'Generando…' : label}
      </button>
      {error && (
        <span className="error-inline" role="alert">
          {error}
        </span>
      )}
    </span>
  );
}

export function Empty({ children }: { children: ReactNode }) {
  return <p className="empty">{children}</p>;
}

/** Cabecera de columna ordenable (el orden lo aplica el servidor). */
export function SortTh({ field, label, sort, onSort, defaultDir = 'desc' }: { field: string; label: string; sort: string; onSort: (s: string) => void; defaultDir?: 'asc' | 'desc' }) {
  const [f, d] = sort.split(',');
  const active = f === field;
  const next = active ? (d === 'asc' ? 'desc' : 'asc') : defaultDir;
  return (
    <th aria-sort={active ? (d === 'asc' ? 'ascending' : 'descending') : 'none'}>
      <button type="button" className="th-sort" onClick={() => onSort(`${field},${next}`)}>
        {label} {active ? (d === 'asc' ? '▲' : '▼') : ''}
      </button>
    </th>
  );
}

/** Convierte filtros de la vista en query (omite vacíos). */
export function q(params: Record<string, string | number | boolean | string[] | null | undefined>): Query {
  const out: Query = {};
  for (const [k, v] of Object.entries(params)) {
    if (Array.isArray(v)) {
      if (v.length) out[k] = v.join(',');
    } else if (v !== undefined && v !== null && v !== '') out[k] = v;
  }
  return out;
}
