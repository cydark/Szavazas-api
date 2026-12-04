package hu.ogyh.voting.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Objects;

/** Egy képviselő frakciójától eltérő szavazatai egy időszakban. */
public record MemberDeviationsResponse(
        @JsonProperty("kepviselo") String memberId,
        @JsonProperty("osszehasonlitottSzavazasok") long comparedVotes,
        @JsonProperty("elteresekSzama") long deviationCount,
        @JsonProperty("elteresek") List<DeviationResponse> deviations) {

    public MemberDeviationsResponse {
        Objects.requireNonNull(memberId, "memberId");
        deviations = List.copyOf(deviations);
    }
}
