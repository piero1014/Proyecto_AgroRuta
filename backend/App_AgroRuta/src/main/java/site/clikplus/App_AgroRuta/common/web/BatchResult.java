package site.clikplus.App_AgroRuta.common.web;

import java.util.List;
import java.util.UUID;

/**
 * Resultado de un envio por lotes (sincronizacion offline). Cada elemento se valida por separado: los validos se
 * guardan aunque otros se rechacen. Reenviar un elemento con el mismo id de cliente se cuenta como duplicado.
 */
public record BatchResult(int received, int accepted, int duplicates, List<RejectedItem> rejected) {

    public record RejectedItem(int index, UUID clientId, String field, String message) {
    }
}
