package site.clikplus.App_AgroRuta.realtime.config;

import java.util.List;
import java.util.UUID;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

import site.clikplus.App_AgroRuta.common.config.CorsProperties;
import site.clikplus.App_AgroRuta.realtime.RealtimePublisher;
import site.clikplus.App_AgroRuta.security.config.SecurityProperties;
import site.clikplus.App_AgroRuta.security.domain.UserAccount;
import site.clikplus.App_AgroRuta.security.repository.UserAccountRepository;
import site.clikplus.App_AgroRuta.security.service.CurrentActor;

/**
 * STOMP sobre WebSocket en {@code /ws} con broker simple en memoria (ADR-046). Sin Kafka, Redis ni RabbitMQ.
 * <ul>
 * <li>CONNECT exige {@code Authorization: Bearer <JWT>} (el mismo token de la API REST); cuenta activa, rol
 * cualquiera.</li>
 * <li>SUBSCRIBE: OPERATOR y ADMIN a {@code /user/queue/events} (eventos propios) y {@code /topic/market/**}
 * (mercado publico); ADMIN y REGULATOR a {@code /topic/oversight/activity} (avisos sin payload para los paneles
 * web, ADR-048). El regulador no recibe eventos operativos.</li>
 * <li>SEND del cliente esta prohibido: las operaciones se hacen por REST.</li>
 * </ul>
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    public static final String ENDPOINT = "/ws";

    private final JwtDecoder jwtDecoder;
    private final UserAccountRepository users;
    private final SecurityProperties security;
    private final CorsProperties cors;

    public WebSocketConfig(JwtDecoder jwtDecoder, UserAccountRepository users, SecurityProperties security,
            CorsProperties cors) {
        this.jwtDecoder = jwtDecoder;
        this.users = users;
        this.security = security;
        this.cors = cors;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        // Las apps moviles no envian cabecera Origin; los navegadores solo desde los origenes CORS configurados.
        registry.addEndpoint(ENDPOINT).setAllowedOriginPatterns(cors.allowedOrigins().toArray(String[]::new));
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic", "/queue").setHeartbeatValue(new long[] { 20000, 20000 })
                .setTaskScheduler(heartbeatScheduler());
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }

    private static org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler heartbeatScheduler() {
        var s = new org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler();
        s.setPoolSize(1);
        s.setThreadNamePrefix("ws-heartbeat-");
        s.initialize();
        return s;
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new StompSecurityInterceptor());
    }

    /** Autenticacion en CONNECT y autorizacion de SUBSCRIBE/SEND. */
    final class StompSecurityInterceptor implements ChannelInterceptor {

        @Override
        public Message<?> preSend(Message<?> message, MessageChannel channel) {
            StompHeaderAccessor acc = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
            if (acc == null || acc.getCommand() == null) {
                return message;
            }
            switch (acc.getCommand()) {
                case CONNECT, STOMP -> authenticate(acc);
                case SUBSCRIBE -> authorizeSubscribe(acc);
                case SEND -> throw new MessageDeliveryException("SEND no permitido: use la API REST");
                default -> {
                }
            }
            return message;
        }

        private void authenticate(StompHeaderAccessor acc) {
            if (!security.isEnabled()) {
                return; // pruebas de Sprints 1-4 sin seguridad
            }
            String header = acc.getFirstNativeHeader("Authorization");
            if (header == null || !header.startsWith("Bearer ")) {
                throw new MessageDeliveryException("UNAUTHENTICATED: falta Authorization: Bearer");
            }
            Jwt jwt;
            try {
                jwt = jwtDecoder.decode(header.substring(7).trim());
            } catch (JwtException e) {
                throw new MessageDeliveryException("UNAUTHENTICATED: token invalido o vencido");
            }
            UserAccount user;
            try {
                user = users.findById(UUID.fromString(jwt.getSubject())).filter(UserAccount::isActive)
                        .orElseThrow(() -> new MessageDeliveryException("UNAUTHENTICATED: cuenta inexistente o deshabilitada"));
            } catch (IllegalArgumentException e) {
                throw new MessageDeliveryException("UNAUTHENTICATED: token sin usuario valido");
            }
            String role = jwt.getClaimAsString(CurrentActor.CLAIM_ROLE);
            if (role == null || !role.equals(user.getRole().name())) {
                throw new MessageDeliveryException("UNAUTHENTICATED: el rol del token no coincide");
            }
            acc.setUser(new UsernamePasswordAuthenticationToken(user.getUsername(), null,
                    List.of(new SimpleGrantedAuthority("ROLE_" + role))));
        }

        /** Rol de la sesion STOMP (null sin seguridad: pruebas de dominio). */
        private String roleOf(StompHeaderAccessor acc) {
            if (!security.isEnabled() || !(acc.getUser() instanceof UsernamePasswordAuthenticationToken t)) {
                return null;
            }
            return t.getAuthorities().stream().map(a -> a.getAuthority().replace("ROLE_", "")).findFirst().orElse(null);
        }

        private void authorizeSubscribe(StompHeaderAccessor acc) {
            String dest = acc.getDestination();
            if (security.isEnabled() && acc.getUser() == null) {
                throw new MessageDeliveryException("UNAUTHENTICATED");
            }
            String role = roleOf(acc);
            boolean supervisor = role == null || role.equals("ADMIN") || role.equals("REGULATOR");
            boolean operational = role == null || !role.equals("REGULATOR");
            boolean allowed = dest != null && !dest.contains("..")
                    && ((operational && (dest.equals("/user" + RealtimePublisher.USER_QUEUE)
                            || dest.startsWith(RealtimePublisher.MARKET_TOPIC)))
                            || (supervisor && dest.equals(RealtimePublisher.OVERSIGHT_TOPIC)));
            if (!allowed) {
                throw new MessageDeliveryException("FORBIDDEN_DESTINATION: " + dest);
            }
        }
    }
}
