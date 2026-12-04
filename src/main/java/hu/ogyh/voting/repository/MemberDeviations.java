package hu.ogyh.voting.repository;

import java.util.List;

/** Egy képviselő eltérései és az összesítők egyetlen lekérdezés pillanatképéből. */
public record MemberDeviations(long comparedVotes, long deviationCount, List<FactionDeviation> deviations) {

    public MemberDeviations {
        deviations = List.copyOf(deviations);
    }
}
