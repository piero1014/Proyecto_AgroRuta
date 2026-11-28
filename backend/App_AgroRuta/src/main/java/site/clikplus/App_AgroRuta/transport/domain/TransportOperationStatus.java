package site.clikplus.App_AgroRuta.transport.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * Ciclo de vida de la ejecucion de un transporte acordado.
 *
 * <pre>
 * PENDING   --asignar vehiculo-->    ASSIGNED
 * ASSIGNED  --preparar (lotes)-->    READY        (reasignar vehiculo es posible en ASSIGNED y READY)
 * READY     --iniciar-->             IN_TRANSIT   (evento DISPATCHED en cada lote)
 * IN_TRANSIT --llegada-->            ARRIVED      (evento MOVED origen->destino en cada lote)
 * ARRIVED   --confirmar entrega-->   DELIVERED    (eventos DELIVERED / DELIVERY_REJECTED)
 * DELIVERED --finalizar-->           COMPLETED
 * PENDING | ASSIGNED | READY --cancelar--> CANCELLED (no hubo movimiento fisico: no genera eventos)
 * </pre>
 *
 * COMPLETED y CANCELLED son terminales. Una vez iniciado, el transporte no se cancela en V1 (las
 * incidencias en ruta quedan para un sprint posterior).
 */
public enum TransportOperationStatus {
    PENDING,
    ASSIGNED,
    READY,
    IN_TRANSIT,
    ARRIVED,
    DELIVERED,
    COMPLETED,
    CANCELLED;

    /** Estados en los que los lotes de la operacion estan comprometidos fisicamente con este transporte. */
    public static final Set<TransportOperationStatus> HOLDING_CARGO = EnumSet.of(PENDING, ASSIGNED, READY, IN_TRANSIT,
            ARRIVED);

    /** Estados en los que se aceptan (tambien sincronizados tarde) puntos GPS y observaciones. */
    public static final Set<TransportOperationStatus> STARTED = EnumSet.of(IN_TRANSIT, ARRIVED, DELIVERED, COMPLETED);

    public static final Set<TransportOperationStatus> CANCELLABLE = EnumSet.of(PENDING, ASSIGNED, READY);
}
