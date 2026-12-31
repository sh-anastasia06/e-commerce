package io.github.shanastasia06.productcatalogservice.product.infrastructure;

import io.github.shanastasia06.productcatalogservice.TestcontainersConfiguration;
import io.github.shanastasia06.productcatalogservice.common.exception.EventSendException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.mongodb.test.autoconfigure.DataMongoTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.UpdateDefinition;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
import static org.assertj.core.api.AssertionsForInterfaceTypes.assertThat;
import static org.mockito.Mockito.*;

@DataMongoTest
@Import(TestcontainersConfiguration.class)
class OutboxRelayTest {

    private static final String TOPIC = "product-changed";
    private static final Instant NOW = Instant.parse("2026-12-30T10:00:00Z");

    @Autowired MongoTemplate mongoTemplate;

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private OutboxEventSender sender;
    private OutboxRelay relay;

    @BeforeEach
    void setUp() {
        mongoTemplate.remove(new Query(), OutboxDocument.class);
        sender = mock(OutboxEventSender.class);
        relay = new OutboxRelay(mongoTemplate, sender, clock, 100);
    }

    @Test
    void sendsRowsInIdOrderAndMarksThem() {
        insertRow("a", "first");
        insertRow("b", null);
        insertRow("c", "third");

        relay.publishPending();

        InOrder order = inOrder(sender);
        order.verify(sender).send(TOPIC, "a", "first");
        order.verify(sender).send(TOPIC, "b", null);
        order.verify(sender).send(TOPIC, "c", "third");
        verifyNoMoreInteractions(sender);
        assertThat(rows()).extracting(OutboxDocument::getPublishedAt).containsOnly(NOW);
    }

    @Test
    void secondRunSendsNothing() {
        insertRow("a", "first");
        relay.publishPending();
        clearInvocations(sender);

        relay.publishPending();

        verifyNoInteractions(sender);
    }

    @Test
    void stopsAtFailureAndResumesInOrder() {
        insertRow("a", "first");
        insertRow("b", "second");
        insertRow("c", "third");
        // 1st call succeeds, 2nd fails, later calls succeed
        doNothing()
                .doThrow(new EventSendException("boom", null))
                .doNothing()
                .when(sender).send(any(), any(), any());

        relay.publishPending();

        InOrder firstRun = inOrder(sender);
        firstRun.verify(sender).send(TOPIC, "a", "first");
        firstRun.verify(sender).send(TOPIC, "b", "second");
        verifyNoMoreInteractions(sender);
        assertThat(rows()).extracting(OutboxDocument::getPublishedAt)
                .containsExactly(NOW, null, null);

        clearInvocations(sender);
        relay.publishPending();

        InOrder secondRun = inOrder(sender);
        secondRun.verify(sender).send(TOPIC, "b", "second");
        secondRun.verify(sender).send(TOPIC, "c", "third");
        verifyNoMoreInteractions(sender);
        assertThat(rows()).extracting(OutboxDocument::getPublishedAt).containsOnly(NOW);
    }

    @Test
    void sendsAgainWhenMarkingFailed() {
        insertRow("a", "first");
        MongoTemplate spyTemplate = spy(mongoTemplate);
        doThrow(new DataAccessResourceFailureException("db down"))
                .doCallRealMethod()
                .when(spyTemplate)
                .updateFirst(any(Query.class), any(UpdateDefinition.class), eq(OutboxDocument.class));
        var failingRelay = new OutboxRelay(spyTemplate, sender, clock, 100);

        assertThatThrownBy(failingRelay::publishPending)
                .isInstanceOf(DataAccessResourceFailureException.class);
        assertThat(rows().getFirst().getPublishedAt()).isNull();

        failingRelay.publishPending();

        verify(sender, times(2)).send(TOPIC, "a", "first");   // at-least-once
        assertThat(rows().getFirst().getPublishedAt()).isEqualTo(NOW);
    }

    @Test
    void respectsBatchSize() {
        insertRow("a", "first");
        insertRow("b", "second");
        insertRow("c", "third");

        new OutboxRelay(mongoTemplate, sender, clock, 2).publishPending();

        verify(sender, times(2)).send(any(), any(), any());
        assertThat(rows()).extracting(OutboxDocument::getPublishedAt)
                .containsExactly(NOW, NOW, null);
    }

    @Test
    void hasTtlIndexOnPublishedAt() {
        var indexes = mongoTemplate.indexOps(OutboxDocument.class).getIndexInfo();

        assertThat(indexes).anySatisfy(index -> {
            assertThat(index.getIndexFields()).singleElement()
                    .satisfies(field -> assertThat(field.getKey()).isEqualTo("publishedAt"));
            assertThat(index.getExpireAfter()).contains(Duration.ofDays(7));
        });
    }

    private void insertRow(String key, String payload) {
        mongoTemplate.insert(OutboxDocument.pending(TOPIC, key, payload, NOW));
    }

    private List<OutboxDocument> rows() {
        return mongoTemplate.find(new Query().with(Sort.by("id")), OutboxDocument.class);
    }
}