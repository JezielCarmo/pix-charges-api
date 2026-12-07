package com.jezielcarmo.pixcharges.charge;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

class ChargeStatusTest {

    @Test
    void pendingCanMoveToEveryFinalState() {
        assertThat(ChargeStatus.PENDING.canTransitionTo(ChargeStatus.PAID)).isTrue();
        assertThat(ChargeStatus.PENDING.canTransitionTo(ChargeStatus.EXPIRED)).isTrue();
        assertThat(ChargeStatus.PENDING.canTransitionTo(ChargeStatus.CANCELLED)).isTrue();
        assertThat(ChargeStatus.PENDING.isFinal()).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = ChargeStatus.class, names = {"PAID", "EXPIRED", "CANCELLED"})
    void finalStatesNeverChange(ChargeStatus finalState) {
        assertThat(finalState.isFinal()).isTrue();
        for (ChargeStatus next : ChargeStatus.values()) {
            assertThat(finalState.canTransitionTo(next)).isFalse();
        }
    }
}
