package com.example.realtime.fraud.notification;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class NotificationSchedulerTest {
    final NotificationCandidates candidates = mock(NotificationCandidates.class);
    final NotificationDispatchService dispatcher = mock(NotificationDispatchService.class);
    final NotificationStateService states = mock(NotificationStateService.class);
    final NotificationScheduler scheduler = new NotificationScheduler(candidates, dispatcher, NotificationStateServiceTest.policy(true), states);
    @Test void capsBatchAndProcessesSequentially() {
        when(candidates.find()).thenReturn(List.of(1L, 2L, 3L));
        scheduler.scan();
        var flow = inOrder(states, candidates);
        flow.verify(states).recoverExpired();
        flow.verify(candidates).find();
        var order = inOrder(dispatcher);
        order.verify(dispatcher).dispatch(1);
        order.verify(dispatcher).dispatch(2);
        order.verifyNoMoreInteractions();
    }
    @Test void failureHaltsThisAndFutureScansWithoutLeakingException() {
        when(candidates.find()).thenReturn(List.of(1L, 2L));
        doThrow(new IllegalStateException("secret-url")).when(dispatcher).dispatch(1);
        scheduler.scan();
        scheduler.scan();
        assertThat(scheduler.isHalted()).isTrue();
        verify(candidates, times(1)).find();
        verify(dispatcher, never()).dispatch(2);
    }
    @Test void candidateFailureAlsoHalts() {
        when(candidates.find()).thenThrow(new IllegalStateException());
        scheduler.scan();
        assertThat(scheduler.isHalted()).isTrue();
        verifyNoInteractions(dispatcher);
    }
    @Test void interruptionSkipsEverything() {
        Thread.currentThread().interrupt();
        try { scheduler.scan(); verifyNoInteractions(candidates, dispatcher); }
        finally { Thread.interrupted(); }
    }
    @Test void candidateQueryBindsBudgetAndLimitWithoutExecutingSql() {
        var jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString(), eq(Long.class), eq(3), eq(2))).thenReturn(List.of(9L));
        assertThat(new NotificationCandidates(jdbc, NotificationStateServiceTest.policy(true)).find()).containsExactly(9L);
        var sql = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForList(sql.capture(), eq(Long.class), eq(3), eq(2));
        assertThat(sql.getValue()).contains("NOT notification_manual_used", "statement_timestamp()", "ORDER BY created_at, id LIMIT ?");
    }
}
