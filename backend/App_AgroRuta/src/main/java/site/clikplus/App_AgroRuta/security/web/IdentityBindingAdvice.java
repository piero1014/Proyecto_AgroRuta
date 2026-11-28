package site.clikplus.App_AgroRuta.security.web;

import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.Set;
import java.util.UUID;

import org.springframework.core.MethodParameter;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;

import site.clikplus.App_AgroRuta.common.error.ForbiddenOperationException;
import site.clikplus.App_AgroRuta.security.service.CurrentActor;

/**
 * Vincula la identidad declarada con la autenticada (ADR-042): si un OPERATOR envia un cuerpo con un campo de
 * identidad (participantId, sellerParticipantId, ...), ese valor debe ser su propio participante. Asi se aplica en
 * un solo lugar a todos los comandos existentes, sin cambiar sus DTO.
 */
@ControllerAdvice
public class IdentityBindingAdvice extends RequestBodyAdviceAdapter {

    public static final String CODE = "IDENTITY_MISMATCH";

    /** Campos de los cuerpos de peticion que declaran quien actua. */
    static final Set<String> IDENTITY_FIELDS = Set.of("participantId", "sellerParticipantId", "buyerParticipantId",
            "requesterParticipantId", "carrierParticipantId", "receiverParticipantId");

    private final CurrentActor currentActor;

    public IdentityBindingAdvice(CurrentActor currentActor) {
        this.currentActor = currentActor;
    }

    @Override
    public boolean supports(MethodParameter methodParameter, Type targetType,
            Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object afterBodyRead(Object body, HttpInputMessage inputMessage, MethodParameter parameter, Type targetType,
            Class<? extends HttpMessageConverter<?>> converterType) {
        currentActor.operatorParticipant().ifPresent(self -> check(body, self));
        return body;
    }

    static void check(Object body, UUID self) {
        if (body == null || !body.getClass().isRecord()) {
            return;
        }
        for (RecordComponent c : body.getClass().getRecordComponents()) {
            if (!IDENTITY_FIELDS.contains(c.getName()) || c.getType() != UUID.class) {
                continue;
            }
            Object value;
            try {
                value = c.getAccessor().invoke(body);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("No se pudo leer " + c.getName(), e);
            }
            if (value != null && !value.equals(self)) {
                throw new ForbiddenOperationException(CODE, "El campo " + c.getName()
                        + " debe ser el participante de la cuenta autenticada");
            }
        }
    }
}
