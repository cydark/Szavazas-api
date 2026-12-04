package hu.ogyh.voting.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import hu.ogyh.voting.domain.enums.VoteType;
import java.time.Instant;
import java.util.Objects;

/** Egy szavazás, amelyen a képviselő a frakciója vektorától eltérően szavazott. */
public record DeviationResponse(
        @JsonProperty("idopont") Instant votedTime,
        @JsonProperty("szavazasId") String publicId,
        @JsonProperty("targy") String subject,
        @JsonProperty("frakcio") String groupName,
        @JsonProperty("frakcioVektor") VoteType groupVector,
        @JsonProperty("kepviseloSzavazat") VoteType memberChoice) {

    public DeviationResponse {
        Objects.requireNonNull(votedTime, "votedTime");
        Objects.requireNonNull(publicId, "publicId");
        Objects.requireNonNull(subject, "subject");
        Objects.requireNonNull(groupName, "groupName");
        Objects.requireNonNull(groupVector, "groupVector");
        Objects.requireNonNull(memberChoice, "memberChoice");
    }
}
