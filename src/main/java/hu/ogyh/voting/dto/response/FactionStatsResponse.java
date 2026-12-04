package hu.ogyh.voting.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/** Képviselők „frakciója ellen szavazott” összesítői képviselő szerint rendezve. */
public record FactionStatsResponse(@JsonProperty("kepviselok") List<MemberFactionStatsResponse> members) {

    public FactionStatsResponse {
        members = List.copyOf(members);
    }
}
