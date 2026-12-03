package hu.ogyh.voting.repository;

import hu.ogyh.voting.domain.entity.MemberEntity;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MemberRepository extends JpaRepository<MemberEntity, String> {

    /** A megadott azonosítók közül azok, amelyek szerepelnek a képviselő-törzsadatban. */
    @Query("select m.memberId from MemberEntity m where m.memberId in :memberIds")
    List<String> findExistingIds(Collection<String> memberIds);
}
