package site.clikplus.App_AgroRuta.common.error;

/** Recurso inexistente (o no accesible publicamente). Se traduce a HTTP 404. */
public class ResourceNotFoundException extends RuntimeException {

    private final String code;

    public ResourceNotFoundException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
