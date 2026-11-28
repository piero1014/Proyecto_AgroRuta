package site.clikplus.App_AgroRuta.security.web;

import java.net.URI;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import site.clikplus.App_AgroRuta.administration.service.AuditService;
import site.clikplus.App_AgroRuta.common.web.PageResponse;
import site.clikplus.App_AgroRuta.security.service.UserAccountService;
import site.clikplus.App_AgroRuta.security.web.dto.AuthDtos.ChangeStatusRequest;
import site.clikplus.App_AgroRuta.security.web.dto.AuthDtos.CreateUserRequest;
import site.clikplus.App_AgroRuta.security.web.dto.AuthDtos.UserResponse;

/** Gestion de cuentas. Solo ADMIN (SecurityConfig). */
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserAccountService service;
    private final AuditService audit;

    public UserController(UserAccountService service, AuditService audit) {
        this.service = service;
        this.audit = audit;
    }

    @PostMapping
    public ResponseEntity<UserResponse> create(@Valid @RequestBody CreateUserRequest request) {
        var user = service.create(request);
        UserResponse body = UserResponse.of(user, service.participantName(user.getParticipantId()));
        audit.record("USER_CREATED", "USER_ACCOUNT", body.id().toString(),
                "username=" + body.username() + "; role=" + body.role());
        return ResponseEntity.created(URI.create("/api/v1/users/" + body.id())).body(body);
    }

    @GetMapping
    public PageResponse<UserResponse> list(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.list(page, size),
                u -> UserResponse.of(u, service.participantName(u.getParticipantId())));
    }

    @PostMapping("/{id}/status")
    public UserResponse changeStatus(@PathVariable UUID id, @Valid @RequestBody ChangeStatusRequest request) {
        var user = service.changeStatus(id, request.status());
        audit.record("USER_STATUS_CHANGED", "USER_ACCOUNT", id.toString(),
                "username=" + user.getUsername() + "; status=" + request.status());
        return UserResponse.of(user, service.participantName(user.getParticipantId()));
    }
}
