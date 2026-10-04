package com.example.realtime.operations;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class NotificationDestinationObservationTest {
    final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    final NotificationDestinationObservation observation = new NotificationDestinationObservation(jdbc);

    @ParameterizedTest @ValueSource(strings = {"OPEN", "COOLDOWN", "STOPPED"})
    void observesOneRowWithoutWritingOrLocking(String state) {
        when(jdbc.queryForList(NotificationDestinationObservation.SQL, String.class)).thenReturn(List.of(state));
        assertThat(observation.state()).isEqualTo(state);
        verify(jdbc).queryForList(NotificationDestinationObservation.SQL, String.class);
        verifyNoMoreInteractions(jdbc);
        assertThat(NotificationDestinationObservation.SQL).contains("statement_timestamp()", "WHERE destination_key = 'SLACK'")
                .doesNotContain("FOR UPDATE", "INSERT", "DELETE");
    }

    @Test void missingOrFailedOrUnexpectedResultDoesNotLeakOrInitialize() {
        when(jdbc.queryForList(NotificationDestinationObservation.SQL, String.class))
                .thenReturn(List.of()).thenReturn(List.of("secret"))
                .thenThrow(new IllegalStateException("secret connection string"));
        assertThat(observation.state()).isEqualTo("MISSING");
        assertThat(observation.state()).isEqualTo("UNKNOWN");
        assertThat(observation.state()).isEqualTo("UNKNOWN");
        verify(jdbc, times(3)).queryForList(NotificationDestinationObservation.SQL, String.class);
        verifyNoMoreInteractions(jdbc);
    }
}
