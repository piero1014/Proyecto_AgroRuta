package site.clikplus.App_AgroRuta.common.error;

/**
 * El participante indicado no puede ejecutar la accion (p. ej. no es parte de la negociacion).
 * Se traduce a HTTP 403. Sin autenticacion, la identidad la declara el cliente con participantId.
 */
public class ForbiddenOperationException extends RuntimeException {

    private final String code;

    public ForbiddenOperationException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
