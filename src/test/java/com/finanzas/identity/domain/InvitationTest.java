package com.finanzas.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InvitationTest {

    private static final Instant NOW = Instant.parse("2026-12-07T15:00:00Z");

    private Invitation issue(Role role) {
        return Invitation.issue(new WorkspaceId(UUID.randomUUID()), new EmailAddress("Ana@Correo.com"), role, "hash",
                new UserId(UUID.randomUUID()), NOW);
    }

    @Test
    void nace_pendiente_y_vale_7_dias() {
        Invitation invitation = issue(Role.VIEWER);
        assertThat(invitation.expiresAt()).isEqualTo(NOW.plus(Duration.ofDays(7)));
        assertThat(invitation.email().value()).isEqualTo("ana@correo.com");
        assertThat(invitation.isPending(NOW)).isTrue();
        assertThat(invitation.isPending(NOW.plus(Duration.ofDays(7)).minusSeconds(1))).isTrue();
        assertThat(invitation.isPending(NOW.plus(Duration.ofDays(7)))).isFalse();
    }

    @Test
    void solo_la_de_dueno_da_el_espacio_y_vale_hasta_el_dia_que_se_diga() {
        assertThat(issue(Role.OWNER).givesOwnership()).isTrue();
        assertThat(issue(Role.EDITOR).givesOwnership()).isFalse();
        Instant until = NOW.plus(Duration.ofDays(14));
        Invitation heir = Invitation.forHeir(UUID.randomUUID(), new WorkspaceId(UUID.randomUUID()), new EmailAddress("a@b.com"), "hash",
                new UserId(UUID.randomUUID()), NOW, until);
        assertThat(heir.givesOwnership()).isTrue();
        assertThat(heir.isPending(until.minusSeconds(1))).isTrue();
        assertThat(heir.isPending(until)).isFalse();
    }

    @Test
    void aceptada_o_revocada_deja_de_estar_pendiente() {
        Invitation invitation = issue(Role.EDITOR);
        Invitation accepted = invitation.accepted(NOW);
        Invitation revoked = invitation.revoked(NOW);
        assertThat(accepted.isPending(NOW)).isFalse();
        assertThat(accepted.acceptedAt()).isEqualTo(NOW);
        assertThat(revoked.isPending(NOW)).isFalse();
        assertThat(revoked.revokedAt()).isEqualTo(NOW);
        assertThat(invitation.isPending(NOW)).isTrue();
    }

    @Test
    void no_se_puede_aceptar_dos_veces() {
        Invitation accepted = issue(Role.EDITOR).accepted(NOW);
        Expect.thrown(IllegalStateException.class, () -> accepted.accepted(NOW));
        Expect.thrown(IllegalStateException.class, () -> accepted.revoked(NOW));
    }
}
