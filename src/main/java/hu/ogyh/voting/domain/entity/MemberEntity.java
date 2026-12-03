package hu.ogyh.voting.domain.entity;

import static hu.ogyh.voting.domain.FieldLimits.MEMBER_ID_MAX_LENGTH;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Képviselő törzsadat; az azonosító az API-ban használt képviselő-azonosító. */
@Entity
@Table(name = "member")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemberEntity {

    @Id
    @Column(name = "member_id", nullable = false, length = MEMBER_ID_MAX_LENGTH)
    private String memberId;
}
