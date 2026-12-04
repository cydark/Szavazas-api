package hu.ogyh.voting.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.Objects;

/** Egy képviselő „frakciója ellen szavazott” összesítője. */
public record MemberFactionStatsResponse(
        @JsonProperty("kepviselo") String memberId,
        @JsonProperty("osszehasonlitottSzavazasok") long comparedVotes,
        @JsonProperty("frakciojaEllenSzavazott") long deviations,
        @JsonProperty("arany") BigDecimal ratio) {

    public MemberFactionStatsResponse {
        Objects.requireNonNull(memberId, "memberId");
        Objects.requireNonNull(ratio, "ratio");
    }
}
