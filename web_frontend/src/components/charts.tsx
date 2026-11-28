import { useId, useRef, useState, type ReactNode } from 'react';

/**
 * Gráficos SVG sin dependencias (guía dataviz):
 * - forma elegida por la tarea (barras ordenadas para comparar magnitudes, columnas por mes para series);
 * - color por función: una sola serie = un tono (--series-1); dos series = slots 1 y 2 de la paleta
 *   categórica validada (validate_palette.js: CVD ΔE 24.7, visión normal 33.6, contraste ≥ 3:1);
 * - marcas finas, extremos redondeados de 4 px anclados a la base y separación de 2 px;
 * - tooltip por marca (área de detección mayor que la marca), leyenda con ≥ 2 series, tabla alternativa;
 * - el texto usa los tokens de texto, nunca el color de la serie.
 */

export interface Datum {
  label: string;
  value: number;
}

interface TooltipState {
  x: number;
  y: number;
  content: ReactNode;
}

function useTooltip() {
  const ref = useRef<HTMLDivElement>(null);
  const [tip, setTip] = useState<TooltipState | null>(null);
  const show = (e: React.MouseEvent | React.FocusEvent, content: ReactNode) => {
    const box = ref.current?.getBoundingClientRect();
    if (!box) return;
    const target = (e.currentTarget as Element).getBoundingClientRect();
    const x = 'clientX' in e ? e.clientX - box.left : target.left - box.left + target.width / 2;
    const y = 'clientY' in e ? e.clientY - box.top : target.top - box.top;
    setTip({ x, y, content });
  };
  const hide = () => setTip(null);
  const layer = tip ? (
    <div className="viz-tooltip" role="status" style={{ left: tip.x + 12, top: Math.max(0, tip.y - 8) }}>
      {tip.content}
    </div>
  ) : null;
  return { ref, show, hide, layer };
}

function fmt(n: number) {
  return n.toLocaleString('es-PE', { maximumFractionDigits: 1 });
}

/** Marco común: título, subtítulo, botón de tabla y la tabla alternativa. */
export function ChartCard({
  title,
  subtitle,
  table,
  children,
}: {
  title: string;
  subtitle?: string;
  table: { headers: string[]; rows: (string | number)[][] };
  children: ReactNode;
}) {
  const [showTable, setShowTable] = useState(false);
  return (
    <section className="card viz-card">
      <div className="viz-head">
        <div>
          <h2>{title}</h2>
          {subtitle && <p className="muted small">{subtitle}</p>}
        </div>
        <button type="button" className="link-button" onClick={() => setShowTable((v) => !v)} aria-pressed={showTable}>
          {showTable ? 'Ver gráfico' : 'Ver tabla'}
        </button>
      </div>
      {showTable ? (
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                {table.headers.map((h) => (
                  <th key={h}>{h}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {table.rows.map((r, i) => (
                <tr key={i}>
                  {r.map((c, j) => (
                    <td key={j} className={typeof c === 'number' ? 'num' : undefined}>
                      {typeof c === 'number' ? fmt(c) : c}
                    </td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : (
        children
      )}
    </section>
  );
}

/** Tarjeta KPI: valor principal y una nota. */
export function StatTile({ value, label, note }: { value: string; label: string; note?: string }) {
  return (
    <div className="stat">
      <span className="stat-value">{value}</span>
      <span className="stat-label">{label}</span>
      {note && <span className="stat-note">{note}</span>}
    </div>
  );
}

/** Barras horizontales ordenadas de mayor a menor, un solo tono (comparar magnitudes entre categorías). */
export function RankedBars({ data, unitLabel = '', emptyText = 'Sin datos en el periodo.' }: { data: Datum[]; unitLabel?: string; emptyText?: string }) {
  const { ref, show, hide, layer } = useTooltip();
  const rows = [...data].filter((d) => d.value > 0).sort((a, b) => b.value - a.value);
  if (rows.length === 0) return <p className="muted">{emptyText}</p>;
  const max = Math.max(...rows.map((d) => d.value));
  const rowH = 28;
  const labelW = 180;
  const width = 560;
  const plotW = width - labelW - 56;
  const height = rows.length * rowH;
  return (
    <div className="viz" ref={ref} onMouseLeave={hide}>
      <svg viewBox={`0 0 ${width} ${height}`} role="img" aria-label={rows.map((d) => `${d.label}: ${fmt(d.value)}`).join('; ')}>
        {rows.map((d, i) => {
          const w = Math.max(2, (d.value / max) * plotW);
          const y = i * rowH;
          const tip = (
            <>
              <strong>{d.label}</strong>
              <br />
              {fmt(d.value)} {unitLabel}
            </>
          );
          return (
            <g key={d.label}>
              <text x={labelW - 8} y={y + rowH / 2} className="viz-label" textAnchor="end" dominantBaseline="middle">
                {d.label}
              </text>
              <path d={barRight(labelW, y + 5, w, rowH - 10)} className="viz-mark-1" />
              <text x={labelW + w + 6} y={y + rowH / 2} className="viz-value" dominantBaseline="middle">
                {fmt(d.value)}
              </text>
              {/* área de detección más grande que la marca */}
              <rect
                x={0}
                y={y}
                width={width}
                height={rowH}
                className="viz-hit"
                tabIndex={0}
                onMouseMove={(e) => show(e, tip)}
                onFocus={(e) => show(e, tip)}
                onBlur={hide}
              />
            </g>
          );
        })}
      </svg>
      {layer}
    </div>
  );
}

/** Barra horizontal con el extremo derecho redondeado (4 px) y la base recta. */
function barRight(x: number, y: number, w: number, h: number) {
  const r = Math.min(4, w / 2, h / 2);
  return `M${x},${y} H${x + w - r} Q${x + w},${y} ${x + w},${y + r} V${y + h - r} Q${x + w},${y + h} ${x + w - r},${y + h} H${x} Z`;
}

/** Columna con el extremo superior redondeado (4 px) y la base recta. */
function columnUp(x: number, y: number, w: number, h: number) {
  const r = Math.min(4, w / 2, h / 2);
  return `M${x},${y + h} V${y + r} Q${x},${y} ${x + r},${y} H${x + w - r} Q${x + w},${y} ${x + w},${y + r} V${y + h} Z`;
}

export interface Series {
  name: string;
  values: number[];
}

/** Columnas por periodo; 1 o 2 series agrupadas (eje Y único, sin doble eje). */
export function ColumnChart({ categories, series, emptyText = 'Sin datos en el periodo.' }: { categories: string[]; series: Series[]; emptyText?: string }) {
  const { ref, show, hide, layer } = useTooltip();
  const titleId = useId();
  const all = series.flatMap((s) => s.values);
  if (categories.length === 0 || all.every((v) => v === 0)) return <p className="muted">{emptyText}</p>;
  const max = Math.max(1, ...all);
  const ticks = niceTicks(max);
  const top = ticks[ticks.length - 1];
  const width = 640;
  const height = 240;
  const padL = 36, padB = 28, padT = 12;
  const plotW = width - padL - 8;
  const plotH = height - padB - padT;
  const groupW = plotW / categories.length;
  const gap = 2;
  const barW = Math.min(36, (groupW * 0.7 - gap * (series.length - 1)) / series.length);
  return (
    <div className="viz" ref={ref} onMouseLeave={hide}>
      {series.length > 1 && (
        <div className="viz-legend" id={titleId}>
          {series.map((s, i) => (
            <span key={s.name}>
              <i className={`viz-swatch viz-mark-${i + 1}`} aria-hidden="true" /> {s.name}
            </span>
          ))}
        </div>
      )}
      <svg viewBox={`0 0 ${width} ${height}`} role="img" aria-label={series.map((s) => `${s.name}: ${categories.map((c, i) => `${c} ${s.values[i]}`).join(', ')}`).join('. ')}>
        {ticks.map((t) => {
          const y = padT + plotH - (t / top) * plotH;
          return (
            <g key={t}>
              <line x1={padL} x2={width - 8} y1={y} y2={y} className="viz-grid" />
              <text x={padL - 6} y={y} className="viz-axis" textAnchor="end" dominantBaseline="middle">
                {t}
              </text>
            </g>
          );
        })}
        {categories.map((c, ci) => {
          const gx = padL + ci * groupW + (groupW - (barW * series.length + gap * (series.length - 1))) / 2;
          const tip = (
            <>
              <strong>{c}</strong>
              {series.map((s) => (
                <div key={s.name}>
                  {series.length > 1 ? `${s.name}: ` : ''}
                  {fmt(s.values[ci])}
                </div>
              ))}
            </>
          );
          return (
            <g key={c}>
              {series.map((s, si) => {
                const h = (s.values[ci] / top) * plotH;
                return h > 0 ? (
                  <path key={s.name} d={columnUp(gx + si * (barW + gap), padT + plotH - h, barW, h)} className={`viz-mark-${si + 1}`} />
                ) : null;
              })}
              <text x={padL + ci * groupW + groupW / 2} y={height - 8} className="viz-axis" textAnchor="middle">
                {c}
              </text>
              <rect
                x={padL + ci * groupW}
                y={padT}
                width={groupW}
                height={plotH}
                className="viz-hit"
                tabIndex={0}
                onMouseMove={(e) => show(e, tip)}
                onFocus={(e) => show(e, tip)}
                onBlur={hide}
              />
            </g>
          );
        })}
        <line x1={padL} x2={width - 8} y1={padT + plotH} y2={padT + plotH} className="viz-baseline" />
      </svg>
      {layer}
    </div>
  );
}

/** Marcas "redondas" del eje: 0, y 3–4 pasos enteros hasta cubrir el máximo. */
export function niceTicks(max: number): number[] {
  const rough = max / 4;
  const pow = 10 ** Math.floor(Math.log10(Math.max(1, rough)));
  const step = Math.max(1, [1, 2, 5, 10].map((m) => m * pow).find((s) => s >= rough) ?? pow * 10);
  const out: number[] = [];
  for (let t = 0; t <= max + step - 1e-9; t += step) out.push(t);
  if (out[out.length - 1] < max) out.push(out[out.length - 1] + step);
  return out;
}

/**
 * Serie temporal (1–4 series) con un único eje Y. Líneas de 2 px, marcadores solo en el punto activo,
 * cursor vertical con tooltip de todas las series, leyenda con ≥ 2 series y etiqueta directa al final de
 * cada línea (≤ 4). Colores en orden fijo de la paleta validada (slots 1–4); el texto usa tokens de texto.
 */
export function LineChart({
  categories,
  series,
  emptyText = 'Sin registros en el periodo.',
  area = false,
  height = 220,
}: {
  categories: string[];
  series: Series[];
  emptyText?: string;
  area?: boolean;
  height?: number;
}) {
  const [active, setActive] = useState<number | null>(null);
  const all = series.flatMap((s) => s.values);
  if (categories.length === 0 || all.every((v) => v === 0)) return <p className="muted">{emptyText}</p>;
  const max = Math.max(1, ...all);
  const ticks = niceTicks(max);
  const top = ticks[ticks.length - 1];
  const width = 560;
  const padL = 30, padR = series.length > 1 ? 84 : 12, padB = 24, padT = 10;
  const plotW = width - padL - padR;
  const plotH = height - padB - padT;
  const n = categories.length;
  const x = (i: number) => padL + (n === 1 ? plotW / 2 : (i / (n - 1)) * plotW);
  const y = (v: number) => padT + plotH - (v / top) * plotH;
  const labelEvery = Math.max(1, Math.ceil(n / 8));
  const ends = series.map((s, si) => ({ si, y: y(s.values[n - 1] ?? 0) })).sort((a, b) => a.y - b.y);
  for (let i = 1; i < ends.length; i++) if (ends[i].y - ends[i - 1].y < 14) ends[i].y = ends[i - 1].y + 14;
  // Las etiquetas finales no bajan hasta el eje X (evita choques con las fechas).
  const floor = padT + plotH - 6;
  for (let i = ends.length - 1; i >= 0; i--) {
    const limit = i === ends.length - 1 ? floor : ends[i + 1].y - 14;
    if (ends[i].y > limit) ends[i].y = limit;
  }
  const endY = Object.fromEntries(ends.map((e) => [e.si, e.y]));
  const step = n > 1 ? plotW / (n - 1) : plotW;
  return (
    <div className="viz" onMouseLeave={() => setActive(null)}>
      {series.length > 1 && (
        <div className="viz-legend">
          {series.map((s, i) => (
            <span key={s.name}>
              <i className={`viz-swatch viz-mark-${i + 1}`} aria-hidden="true" /> {s.name}
            </span>
          ))}
        </div>
      )}
      <svg
        viewBox={`0 0 ${width} ${height}`}
        role="img"
        aria-label={series.map((s) => `${s.name}: total ${fmt(s.values.reduce((a, b) => a + b, 0))}`).join('. ')}
      >
        {ticks.map((t) => (
          <g key={t}>
            <line x1={padL} x2={padL + plotW} y1={y(t)} y2={y(t)} className="viz-grid" />
            <text x={padL - 6} y={y(t)} className="viz-axis" textAnchor="end" dominantBaseline="middle">
              {t}
            </text>
          </g>
        ))}
        {categories.map((c, i) =>
          (i % labelEvery === 0 && n - 1 - i >= labelEvery / 2) || i === n - 1 ? (
            <text key={c} x={x(i)} y={height - 6} className="viz-axis" textAnchor={i === n - 1 && n > 1 ? 'end' : i === 0 && n > 1 ? 'start' : 'middle'}>
              {c}
            </text>
          ) : null,
        )}
        <line x1={padL} x2={padL + plotW} y1={padT + plotH} y2={padT + plotH} className="viz-baseline" />
        {series.map((s, si) => {
          const d = s.values.map((v, i) => `${i === 0 ? 'M' : 'L'}${x(i).toFixed(1)},${y(v).toFixed(1)}`).join(' ');
          return (
            <g key={s.name}>
              {area && si === 0 && (
                <path d={`${d} L${x(n - 1).toFixed(1)},${padT + plotH} L${x(0).toFixed(1)},${padT + plotH} Z`} className="viz-area-1" />
              )}
              <path d={d} className={`viz-line viz-stroke-${si + 1}`} />
              {series.length > 1 && (
                <text x={padL + plotW + 8} y={endY[si]} className="viz-label" dominantBaseline="middle">
                  {s.name}
                </text>
              )}
            </g>
          );
        })}
        {active !== null && (
          <g>
            <line x1={x(active)} x2={x(active)} y1={padT} y2={padT + plotH} className="viz-cursor" />
            {series.map((s, si) => (
              <circle key={s.name} cx={x(active)} cy={y(s.values[active])} r={4.5} className={`viz-dot viz-fill-${si + 1}`} />
            ))}
          </g>
        )}
        {categories.map((c, i) => (
          <rect
            key={c}
            x={x(i) - step / 2}
            y={padT}
            width={step}
            height={plotH}
            className="viz-hit"
            tabIndex={0}
            aria-label={`${c}: ${series.map((s) => `${s.name} ${s.values[i]}`).join(', ')}`}
            onMouseEnter={() => setActive(i)}
            onFocus={() => setActive(i)}
            onBlur={() => setActive(null)}
          />
        ))}
      </svg>
      {active !== null && (
        <div className="viz-tooltip" role="status" style={{ left: `${(x(active) / width) * 100}%`, top: 0, transform: x(active) > width * 0.6 ? 'translateX(calc(-100% - 12px))' : 'translateX(12px)' }}>
          <strong>{categories[active]}</strong>
          {series.map((s, si) => (
            <div key={s.name}>
              <i className={`viz-swatch viz-mark-${si + 1}`} aria-hidden="true" /> {s.name}: {fmt(s.values[active])}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}

/**
 * Parte de un todo en una sola barra segmentada (≤ 4 partes): separación de 2 px, extremos redondeados,
 * leyenda con valores y porcentajes (la identidad nunca depende solo del color).
 */
export function SegmentedBar({ data, unitLabel = '' }: { data: Datum[]; unitLabel?: string }) {
  const { ref, show, hide, layer } = useTooltip();
  const total = data.reduce((a, d) => a + d.value, 0);
  if (total === 0) return <p className="muted">Sin registros.</p>;
  const width = 600;
  const h = 22;
  const gap = 2;
  const visible = data.map((d, i) => ({ ...d, i })).filter((d) => d.value > 0);
  const usable = width - gap * (visible.length - 1);
  let cursor = 0;
  return (
    <div className="viz" ref={ref} onMouseLeave={hide}>
      <svg viewBox={`0 0 ${width} ${h}`} role="img" aria-label={data.map((d) => `${d.label}: ${d.value}`).join('; ')}>
        {visible.map((d, k) => {
          const w = Math.max(3, (d.value / total) * usable);
          const xx = cursor;
          cursor += w + gap;
          const r = 4;
          const first = k === 0;
          const last = k === visible.length - 1;
          const path = `M${xx + (first ? r : 0)},0 H${xx + w - (last ? r : 0)} ${last ? `Q${xx + w},0 ${xx + w},${r} V${h - r} Q${xx + w},${h} ${xx + w - r},${h}` : `V${h}`} H${xx + (first ? r : 0)} ${first ? `Q${xx},${h} ${xx},${h - r} V${r} Q${xx},0 ${xx + r},0` : `V0`} Z`;
          const tip = (
            <>
              <strong>{d.label}</strong>
              <br />
              {fmt(d.value)} {unitLabel} · {Math.round((d.value / total) * 100)} %
            </>
          );
          return (
            <path key={d.label} d={path} className={`viz-mark-${d.i + 1}`} tabIndex={0} onMouseMove={(e) => show(e, tip)} onFocus={(e) => show(e, tip)} onBlur={hide} />
          );
        })}
      </svg>
      <ul className="seg-legend">
        {data.map((d, i) => (
          <li key={d.label}>
            <i className={`viz-swatch viz-mark-${i + 1}`} aria-hidden="true" /> {d.label}{' '}
            <strong>{fmt(d.value)}</strong> <span className="muted">({total ? Math.round((d.value / total) * 100) : 0} %)</span>
          </li>
        ))}
      </ul>
      {layer}
    </div>
  );
}
