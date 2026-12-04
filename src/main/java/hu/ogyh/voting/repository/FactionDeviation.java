package hu.ogyh.voting.repository;

import hu.ogyh.voting.domain.enums.VoteType;
import java.time.Instant;

/** Egy szavazás, amelyen a képviselő a frakciója vektorától eltérően szavazott. */
public record FactionDeviation(
        Instant votedTime,
        String publicId,
        String subject,
        String groupName,
        VoteType groupVector,
        VoteType memberChoice) {}
