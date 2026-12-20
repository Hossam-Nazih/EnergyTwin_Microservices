package ma.emsi.energytwin.auth.controller;

import jakarta.validation.Valid;
import ma.emsi.energytwin.auth.dto.Dtos.*;
import ma.emsi.energytwin.auth.service.AuthService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/users")
@PreAuthorize("hasRole('ADMIN')")
public class UserController {

    private final AuthService service;

    public UserController(AuthService service) {
        this.service = service;
    }

    @GetMapping
    public Page<UserDto> list(@RequestParam(defaultValue = "0") int page,
                              @RequestParam(defaultValue = "20") int size) {
        return service.list(PageRequest.of(page, Math.min(size, 100)));
    }

    @PutMapping("/{id}/roles")
    public UserDto setRoles(@PathVariable UUID id, @Valid @RequestBody RolesRequest req) {
        return service.setRoles(id, req.roles());
    }
}
