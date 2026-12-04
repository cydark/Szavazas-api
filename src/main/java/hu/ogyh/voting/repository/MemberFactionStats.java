package hu.ogyh.voting.repository;

/**
 * Egy képviselő eltérés-összesítője egy időszakra.
 *
 * @param comparedVotes azok a szavazatok (igen/nem), amelyeknél volt frakcióvektor, és a képviselő akkor frakciótag volt
 * @param deviations ezek közül a frakcióvektortól eltérő szavazatok
 */
public record MemberFactionStats(String memberId, long comparedVotes, long deviations) {}
