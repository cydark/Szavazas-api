package hu.ogyh.voting.controller;

import hu.ogyh.voting.dto.response.FactionStatsResponse;
import hu.ogyh.voting.dto.response.MemberDeviationsResponse;
import hu.ogyh.voting.service.FactionDeviationService;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Képviselők és frakciójuk szavazat-egyezése: csak HTTP-fordítás. */
@RestController
@RequestMapping("/szavazasok")
@RequiredArgsConstructor
public class FactionDeviationController {

    private final FactionDeviationService service;

    /** Egy képviselő mikor szavazott másként, mint a frakciója többsége. */
    @GetMapping("/kepviselo-frakcio-elteresek")
    public MemberDeviationsResponse getMemberDeviations(
            @RequestParam("kepviselo") String memberId,
            @RequestParam("tol") LocalDate firstDay,
            @RequestParam("ig") LocalDate lastDay) {
        return service.getMemberDeviations(memberId, firstDay, lastDay);
    }

    /** Képviselőnként hányszor szavazott a frakciója ellen; képviselő nélkül az összes képviselőre. */
    @GetMapping("/kepviselok-szavazasai")
    public FactionStatsResponse getFactionStats(
            @RequestParam("tol") LocalDate firstDay,
            @RequestParam("ig") LocalDate lastDay,
            @RequestParam(name = "kepviselo", required = false) String memberId) {
        return service.getFactionStats(firstDay, lastDay, memberId);
    }
}
