package hu.ogyh.voting.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Objects;

/** Mérési (diagnosztikai) válasz: a futtatott változat, a lekérdezés ideje és az eredmény. */
public record FactionDiagnosticsResponse(
        @JsonProperty("valtozat") String variant,
        @JsonProperty("idoMs") long elapsedMillis,
        @JsonProperty("kepviselok") List<MemberFactionStatsResponse> members) {

    public FactionDiagnosticsResponse {
        Objects.requireNonNull(variant, "variant");
        members = List.copyOf(members);
    }
}
