package hu.ogyh.voting.service;

import hu.ogyh.voting.dto.response.DeviationResponse;
import hu.ogyh.voting.dto.response.FactionDiagnosticsResponse;
import hu.ogyh.voting.dto.response.FactionStatsResponse;
import hu.ogyh.voting.dto.response.MemberDeviationsResponse;
import hu.ogyh.voting.dto.response.MemberFactionStatsResponse;
import hu.ogyh.voting.exception.InvalidRequestException;
import hu.ogyh.voting.exception.NotFoundException;
import hu.ogyh.voting.repository.FactionDeviationRepository;
import hu.ogyh.voting.repository.MemberDeviations;
import hu.ogyh.voting.repository.MemberFactionStats;
import hu.ogyh.voting.repository.MemberRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Képviselők és frakciójuk szavazat-egyezése: ellenőrzi a kérést, a számítás az adatbázisban fut. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FactionDeviationService {

    private static final int RATIO_SCALE = 4;

    private final FactionDeviationRepository repository;
    private final MemberRepository memberRepository;

    /** Egy képviselő eltérései: mikor, melyik frakciónál, milyen vektorral, és hány szavazást hasonlítottunk össze. */
    public MemberDeviationsResponse getMemberDeviations(String memberId, LocalDate firstDay, LocalDate lastDay) {
        checkPeriod(firstDay, lastDay);
        checkMemberExists(memberId);
        MemberDeviations result = repository.findDeviations(memberId, firstDay, lastDay);
        List<DeviationResponse> deviations = result.deviations().stream()
                .map(deviation -> new DeviationResponse(
                        deviation.votedTime(),
                        deviation.publicId(),
                        deviation.subject(),
                        deviation.groupName(),
                        deviation.groupVector(),
                        deviation.memberChoice()))
                .toList();
        return new MemberDeviationsResponse(memberId, result.comparedVotes(), result.deviationCount(), deviations);
    }

    /** Képviselőnkénti összesítő; képviselő megadása nélkül az összes képviselőre. */
    public FactionStatsResponse getFactionStats(LocalDate firstDay, LocalDate lastDay, String memberId) {
        checkPeriod(firstDay, lastDay);
        if (memberId == null) {
            return new FactionStatsResponse(toResponse(repository.findAll(firstDay, lastDay)));
        }
        checkMemberExists(memberId);
        return new FactionStatsResponse(toResponse(repository.findOne(memberId, firstDay, lastDay)));
    }

    /**
     * Mérési célra: ugyanaz az eredmény a megadott változattal (v0 eredeti, v1 közbenső, v2 új egy képviselőre, v3 új,
     * megadott képviselőre vagy mindenkire), a lekérdezés idejével. A v0 és a v1 csak egy képviselőre számol.
     */
    public FactionDiagnosticsResponse runVariant(
            String variant, String memberId, LocalDate firstDay, LocalDate lastDay) {
        checkPeriod(firstDay, lastDay);
        String name = variant.toLowerCase(Locale.ROOT);
        boolean singleMemberOnly = name.equals("v0") || name.equals("v1") || name.equals("v2");
        if (!singleMemberOnly && !name.equals("v3")) {
            throw InvalidRequestException.unknownVariant(variant);
        }
        if (singleMemberOnly && memberId == null) {
            throw InvalidRequestException.memberRequired(name);
        }
        if (memberId != null) {
            checkMemberExists(memberId);
        }

        long start = System.nanoTime();
        List<MemberFactionStats> result =
                switch (name) {
                    case "v0" -> repository.findByOriginalQuery(memberId, firstDay, lastDay);
                    case "v1" -> repository.findByIntermediateQuery(memberId, firstDay, lastDay);
                    case "v2" -> repository.findOne(memberId, firstDay, lastDay);
                    default ->
                        memberId == null
                                ? repository.findAll(firstDay, lastDay)
                                : repository.findOne(memberId, firstDay, lastDay);
                };
        long elapsedMillis = (System.nanoTime() - start) / 1_000_000;
        return new FactionDiagnosticsResponse(name, elapsedMillis, toResponse(result));
    }

    private void checkMemberExists(String memberId) {
        if (!memberRepository.existsById(memberId)) {
            throw NotFoundException.member(memberId);
        }
    }

    /** Az időszak mindkét napja beleszámít; fordított időszak hibás kérés. */
    private static void checkPeriod(LocalDate firstDay, LocalDate lastDay) {
        if (lastDay.isBefore(firstDay)) {
            throw InvalidRequestException.reversedPeriod(firstDay, lastDay);
        }
    }

    private static List<MemberFactionStatsResponse> toResponse(List<MemberFactionStats> stats) {
        return stats.stream()
                .map(item -> new MemberFactionStatsResponse(
                        item.memberId(),
                        item.comparedVotes(),
                        item.deviations(),
                        BigDecimal.valueOf(item.deviations())
                                .divide(BigDecimal.valueOf(item.comparedVotes()), RATIO_SCALE, RoundingMode.HALF_UP)))
                .toList();
    }
}
