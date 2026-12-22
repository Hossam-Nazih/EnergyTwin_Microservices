package ma.emsi.energytwin.threshold.controller;

import jakarta.validation.Valid;
import ma.emsi.energytwin.threshold.dto.Dtos.ThresholdDto;
import ma.emsi.energytwin.threshold.dto.Dtos.ThresholdRequest;
import ma.emsi.energytwin.threshold.service.ThresholdService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/thresholds")
public class ThresholdController {

    private final ThresholdService service;

    public ThresholdController(ThresholdService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ThresholdDto create(@Valid @RequestBody ThresholdRequest req, Authentication auth) {
        return service.create(req, auth.getName());
    }

    @GetMapping
    public List<ThresholdDto> list(@RequestParam(required = false) String buildingId,
                                   @RequestParam(required = false) Boolean active,
                                   Authentication auth) {
        return service.list(buildingId, active, auth.getName(), isAdmin(auth));
    }

    @GetMapping("/{id}")
    public ThresholdDto get(@PathVariable Long id, Authentication auth) {
        return service.get(id, auth.getName(), isAdmin(auth));
    }

    private static boolean isAdmin(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    }

    @PutMapping("/{id}")
    public ThresholdDto update(@PathVariable Long id,
                               @Valid @RequestBody ThresholdRequest req,
                               Authentication auth) {
        return service.update(id, req, auth.getName());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, Authentication auth) {
        service.delete(id, auth.getName());
    }
}

