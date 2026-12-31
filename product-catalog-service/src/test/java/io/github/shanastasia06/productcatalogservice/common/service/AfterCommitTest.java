package io.github.shanastasia06.productcatalogservice.common.service;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

class AfterCommitTest {

    @Test
    void runsImmediatelyWithoutTransaction() {
        var ran = new AtomicBoolean();

        AfterCommit.run(() -> ran.set(true));

        assertThat(ran).isTrue();
    }

    @Test
    void waitsForCommit() {
        var ran = new AtomicBoolean();
        TransactionSynchronizationManager.initSynchronization();
        try {
            AfterCommit.run(() -> ran.set(true));
            assertThat(ran).isFalse();

            TransactionSynchronizationUtils.triggerAfterCommit();
            assertThat(ran).isTrue();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }
}