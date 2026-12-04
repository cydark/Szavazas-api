package hu.ogyh.voting.controller;

import hu.ogyh.voting.dto.response.FactionDiagnosticsResponse;
import hu.ogyh.voting.service.FactionDeviationService;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Mérési végpont a lekérdezés-változatok összehasonlításához. Alapból <b>ki van kapcsolva</b>
 * ({@code voting.benchmark-endpoints=true} kell hozzá), mert a lassú változatok nem valók éles forgalomra.
 */
@RestController
@RequestMapping("/szavazasok/diagnosztika")
@RequiredArgsConstructor
@ConditionalOnProperty(name = "voting.benchmark-endpoints", havingValue = "true")
public class FactionDiagnosticsController {

    private final FactionDeviationService service;

    @GetMapping("/frakcio-elteres")
    public FactionDiagnosticsResponse run(
            @RequestParam("valtozat") String variant,
            @RequestParam("tol") LocalDate firstDay,
            @RequestParam("ig") LocalDate lastDay,
            @RequestParam(name = "kepviselo", required = false) String memberId) {
        return service.runVariant(variant, memberId, firstDay, lastDay);
    }
}
