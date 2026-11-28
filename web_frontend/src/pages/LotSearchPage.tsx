import { useState } from 'react';
import { extractPublicToken } from '../api/endpoints';
import { ErrorBox, Loading, Pager, useApi, useAsync } from '../components/common';
import { Badge, DateRange, Empty, ExportButton, PageHeader, ProductFilter, ProductName, SearchBox, SortTh, q } from '../components/ui';
import { STAGE_LABEL, STAGE_TONE } from '../lib/catalog';
import { longDate, type PresetKey } from '../lib/dates';
import { formatQuantity } from '../lib/format';
import { Link, useRouter } from '../router';

function param(name: string): string {
  try {
    return new URLSearchParams(window.location.search).get(name) ?? '';
  } catch {
    return '';
  }
}

/**
 * Búsqueda de lotes (prompt §17, §25): por código, producto, productor, fecha, ubicación y estado. Si el texto es
 * exactamente un código existente, se muestra destacado con acceso directo a su trazabilidad.
 */
export function LotSearchPage() {
  const api = useApi();
  const [text, setText] = useState(param('q'));
  const [products, setProducts] = useState<string[]>([]);
  const [stage, setStage] = useState(param('stage'));
  const [original, setOriginal] = useState('');
  const [range, setRange] = useState<{ from: string; to: string; preset?: PresetKey | 'all' }>({ from: '', to: '', preset: 'all' });
  const [sort, setSort] = useState('createdAt,desc');
  const [page, setPage] = useState(0);
  const filters = q({ q: text, productType: products, stage, original, from: range.from, to: range.to, sort });
  const key = JSON.stringify(filters);
  const data = useAsync(() => api.oversightLots({ ...filters, page, size: 20 }), [api, key, page]);
  const looksLikeCode = /^[A-Za-z]{2,10}-\d{4}-\d{3,}$/.test(text.trim());
  const exact = useAsync(() => (looksLikeCode ? api.lotByCode(text) : Promise.resolve(null)), [api, looksLikeCode ? text.trim().toUpperCase() : '']);
  const set = <T,>(f: (v: T) => void) => (v: T) => {
    f(v);
    setPage(0);
  };
  return (
    <section>
      <PageHeader title="Lotes y trazabilidad" subtitle="Localice un lote para reconstruir su origen, movimientos, transportistas y destino." actions={<ExportButton dataset="lots" query={filters} />} />
      <div className="filter-panel card">
        <div className="hero-row">
          <SearchBox value={text} onChange={set(setText)} placeholder="🔎 Código de lote (LOT-2026-000001), producto, productor u origen…" />
        </div>
        <ProductFilter value={products} onChange={set(setProducts)} />
        <div className="filter-row">
          <label className="inline-field">
            Estado{' '}
            <select value={stage} onChange={(e) => set(setStage)(e.target.value)}>
              <option value="">Todos</option>
              {Object.entries(STAGE_LABEL).map(([k, v]) => (
                <option key={k} value={k}>
                  {v}
                </option>
              ))}
            </select>
          </label>
          <label className="inline-field">
            Tipo{' '}
            <select value={original} onChange={(e) => set(setOriginal)(e.target.value)}>
              <option value="">Lotes y sublotes</option>
              <option value="true">Solo lotes originales</option>
              <option value="false">Solo sublotes</option>
            </select>
          </label>
          <span className="muted small">Fecha de registro:</span>
          <DateRange value={range} allowEmpty onChange={set(setRange)} />
        </div>
      </div>

      {exact.data && (
        <section className="card found">
          <p className="muted small">Lote encontrado</p>
          <h2 className="mono">{exact.data.code}</h2>
          <div className="found-grid">
            <span>
              <ProductName code={exact.data.productType} /> · {formatQuantity(exact.data.quantity, exact.data.unit)}
            </span>
            <span>Productor: {exact.data.producerName}</span>
            <span>Origen: {exact.data.locationDescription}</span>
            <span>
              Estado: <Badge tone={STAGE_TONE[exact.data.stage]}>{STAGE_LABEL[exact.data.stage]}</Badge>
            </span>
          </div>
          <Link to={`/trazabilidad/lotes/${exact.data.id}`} className="button primary">
            Ver trazabilidad →
          </Link>
        </section>
      )}

      <section className="card">
        {data.loading && <Loading />}
        {!!data.error && <ErrorBox error={data.error} onRetry={data.reload} />}
        {data.data && data.data.content.length === 0 && <Empty>No se encontraron lotes con estos criterios.</Empty>}
        {data.data && data.data.content.length > 0 && (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <SortTh field="code" label="Lote" sort={sort} onSort={set(setSort)} defaultDir="asc" />
                  <SortTh field="productType" label="Producto" sort={sort} onSort={set(setSort)} defaultDir="asc" />
                  <th className="num">Cantidad</th>
                  <SortTh field="producerName" label="Productor" sort={sort} onSort={set(setSort)} defaultDir="asc" />
                  <th>Origen</th>
                  <SortTh field="createdAt" label="Registro" sort={sort} onSort={set(setSort)} />
                  <th>Estado</th>
                  <th className="num">Transportes</th>
                </tr>
              </thead>
              <tbody>
                {data.data.content.map((l) => (
                  <tr key={l.id}>
                    <td className="mono">
                      <Link to={`/trazabilidad/lotes/${l.id}`}>{l.code}</Link>
                      {!l.original && <div className="muted small">sublote de {l.rootLotCode}</div>}
                    </td>
                    <td>
                      <ProductName code={l.productType} />
                      {l.variety && <div className="muted small">{l.variety}</div>}
                    </td>
                    <td className="num">{formatQuantity(l.quantity, l.unit)}</td>
                    <td>
                      {l.producerName}
                      {l.registrantName && l.registrantName !== l.producerName && <div className="muted small">registró: {l.registrantName}</div>}
                    </td>
                    <td>{l.locationDescription}</td>
                    <td className="nowrap">{longDate(l.createdAt)}</td>
                    <td>
                      <Badge tone={STAGE_TONE[l.stage]}>{STAGE_LABEL[l.stage]}</Badge>
                    </td>
                    <td className="num">{l.transportCount}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        {data.data && <Pager page={data.data.page} totalPages={data.data.totalPages} totalElements={data.data.totalElements} onPage={setPage} />}
      </section>
      <QrLookup />
    </section>
  );
}

/** Abrir la ficha pública a partir de la URL leída del QR (la misma que ve el consumidor). */
function QrLookup() {
  const { navigate } = useRouter();
  const [value, setValue] = useState('');
  const [invalid, setInvalid] = useState(false);
  return (
    <form
      className="card lookup"
      onSubmit={(e) => {
        e.preventDefault();
        const token = extractPublicToken(value);
        setInvalid(!token);
        if (token) navigate(`/lote/${token}`);
      }}
    >
      <label htmlFor="qr-url">
        <strong>¿Tiene la URL de un QR?</strong> <span className="muted small">Abra la ficha pública que ve el consumidor.</span>
      </label>
      <div className="hero-row">
        <input id="qr-url" aria-label="URL o token del QR" placeholder="https://…/lote/…" value={value} onChange={(e) => setValue(e.target.value)} />
        <button type="submit" className="secondary">
          Abrir ficha pública
        </button>
      </div>
      {invalid && <span className="error-inline">URL/token no válido</span>}
    </form>
  );
}
