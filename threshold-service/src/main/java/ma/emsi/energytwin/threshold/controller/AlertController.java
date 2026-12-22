package ma.emsi.energytwin.threshold.controller;

import ma.emsi.energytwin.threshold.dto.Dtos.AlertDto;
import ma.emsi.energytwin.threshold.entity.AlertStatus;
import ma.emsi.energytwin.threshold.service.AlertService;
import org.springframework.data.domain.Page;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/alerts")
public class AlertController {

    private final AlertService service;

    public AlertController(AlertService service) {
        this.service = service;
    }

    @GetMapping
    public Page<AlertDto> list(@RequestParam(required = false) String buildingId,
                               @RequestParam(required = false) AlertStatus status,
                               @RequestParam(defaultValue = "0") int page,
                               @RequestParam(defaultValue = "50") int size,
                               Authentication auth) {
        boolean admin = auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        return service.list(buildingId, status, page, size, auth.getName(), admin);
    }

    @PatchMapping("/{id}/ack")
    public AlertDto acknowledge(@PathVariable Long id, Authentication auth) {
        boolean admin = auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        return service.acknowledge(id, auth.getName(), admin);
    }
}

