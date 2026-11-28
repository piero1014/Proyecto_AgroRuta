import { useState } from 'react';
import { useAuth } from '../auth';
import { DateRange, ExportButton, PageHeader, ProductFilter, q } from '../components/ui';
import { AGE_BUCKETS, ROLE_PLURAL, STAGE_LABEL } from '../lib/catalog';
import type { PresetKey } from '../lib/dates';

/**
 * Exportar datos (prompt §28–§29, §49). Cada conjunto aplica en el servidor exactamente los filtros elegidos.
 * Las vistas de listado también tienen su propio botón "Exportar CSV" con los filtros en pantalla.
 */
export function ExportPage() {
  const { session } = useAuth();
  const regulator = session?.user.role === 'REGULATOR';
  const [range, setRange] = useState<{ from: string; to: string; preset?: PresetKey | 'all' }>({ from: '', to: '', preset: 'all' });
  const [products, setProducts] = useState<string[]>([]);
  const [listingType, setListingType] = useState('OFFER');
  const [status, setStatus] = useState('');
  const [age, setAge] = useState('');
  const [stage, setStage] = useState('');
  const [role, setRole] = useState('PRODUCER');
  const [category, setCategory] = useState('');
  const common = { from: range.from, to: range.to, productType: products };
  return (
    <section>
      <PageHeader
        title="Exportar datos"
        subtitle={`CSV en UTF-8 (compatible con Excel), separado por comas. Cada descarga queda registrada en la auditoría.${regulator ? ' Como fiscalizador, los archivos no incluyen precios ni documentos.' : ''}`}
      />
      <div className="filter-panel card">
        <h2>Filtros comunes</h2>
        <DateRange value={range} allowEmpty onChange={setRange} />
        <ProductFilter value={products} onChange={setProducts} />
      </div>
      <div className="export-grid">
        <section className="card">
          <h2>🧺 Productos y necesidades</h2>
          <div className="form-grid">
            <label className="field">
              Tipo
              <select value={listingType} onChange={(e) => setListingType(e.target.value)}>
                <option value="OFFER">Productos (ofertas)</option>
                <option value="PURCHASE_REQUEST">Necesidades</option>
                <option value="">Ambos</option>
              </select>
            </label>
            <label className="field">
              Estado
              <select value={status} onChange={(e) => setStatus(e.target.value)}>
                <option value="">Todos</option>
                <option value="ACTIVE">Activo</option>
                <option value="FULLY_COMMITTED">Vendido / comprometido</option>
                <option value="CLOSED">Cerrado</option>
              </select>
            </label>
            <label className="field">
              Antigüedad
              <select value={age} onChange={(e) => setAge(e.target.value)}>
                <option value="">Cualquiera</option>
                {AGE_BUCKETS.map(([k, l]) => (
                  <option key={k} value={k}>
                    {l}
                  </option>
                ))}
              </select>
            </label>
          </div>
          <ExportButton dataset="listings" query={q({ ...common, listingType, status, age })} />
        </section>
        <section className="card">
          <h2>📦 Lotes</h2>
          <label className="field">
            Estado
            <select value={stage} onChange={(e) => setStage(e.target.value)}>
              <option value="">Todos</option>
              {Object.entries(STAGE_LABEL).map(([k, v]) => (
                <option key={k} value={k}>
                  {v}
                </option>
              ))}
            </select>
          </label>
          <ExportButton dataset="lots" query={q({ ...common, stage })} />
        </section>
        <section className="card">
          <h2>🧾 Historial de eventos</h2>
          <label className="field">
            Tipo de evento
            <select value={category} onChange={(e) => setCategory(e.target.value)}>
              <option value="">Todos</option>
              <option value="LOT">Lotes y trazabilidad</option>
              <option value="MARKET">Mercado</option>
              <option value="NEGOTIATION">Negociaciones</option>
              <option value="COMMERCE">Acuerdos</option>
              <option value="TRANSPORT">Transportes</option>
              <option value="USERS">Usuarios</option>
            </select>
          </label>
          <ExportButton dataset="activity" query={q({ ...common, category })} />
        </section>
        <section className="card">
          <h2>👥 Usuarios</h2>
          <label className="field">
            Rol
            <select value={role} onChange={(e) => setRole(e.target.value)}>
              {Object.entries(ROLE_PLURAL).map(([k, v]) => (
                <option key={k} value={k}>
                  {v}
                </option>
              ))}
            </select>
          </label>
          <p className="muted small">Sin teléfono ni correo. {regulator ? '' : 'El documento se exporta enmascarado.'}</p>
          <ExportButton dataset="participants" query={q({ role })} />
        </section>
      </div>
      <p className="muted small">
        Negociaciones y transportes se incluyen en el historial de eventos (tipos Negociaciones, Acuerdos y Transportes). La trazabilidad completa de un lote se
        exporta desde su pantalla de trazabilidad.
      </p>
    </section>
  );
}
