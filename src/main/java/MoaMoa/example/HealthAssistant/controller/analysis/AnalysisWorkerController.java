package MoaMoa.example.HealthAssistant.controller.analysis;

import MoaMoa.example.HealthAssistant.dto.analysis.AnalysisResponseDto;
import MoaMoa.example.HealthAssistant.service.analysis.AnalysisWorkerService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/internal/analysis/jobs")
@RequiredArgsConstructor
public class AnalysisWorkerController {
    private final AnalysisWorkerService worker;
    public record Completion(UUID leaseToken, AnalysisResponseDto result) {}
    @PostMapping("/{id}/claim")
    public AnalysisWorkerService.Claim claim(@PathVariable UUID id) { return worker.claim(id); }
    @PostMapping("/{id}/complete")
    public Map<String, String> complete(@PathVariable UUID id, @RequestBody Completion body) {
        if (body.leaseToken() == null || body.result() == null) throw new IllegalArgumentException("Completion fields required");
        return Map.of("outcome", worker.complete(id, body.leaseToken(), body.result()));
    }
}
