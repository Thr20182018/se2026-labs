package edu.nju.workshop.registration;

import static edu.nju.workshop.shared.JdbcInsertAssertions.assertClosesAfterBindFailure;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;

import java.sql.SQLException;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class RegistrationRepositoryTest {
  @Test
  void nullPublicationStatusIsTreatedAsUnpublished() {
    assertFalse(new RegistrationRepository(mock(JdbcTemplate.class)).activityPublished(1));
  }

  @Test
  void registrationInsertClosesStatementOnBindingFailure() throws SQLException {
    var now = LocalDateTime.of(2026, 12, 6, 10, 0);
    var session = new RegistrationRepository.Session(1, 2, 1, now, now.plusHours(2), "PUBLISHED");
    assertClosesAfterBindFailure(jdbc -> new RegistrationRepository(jdbc)
        .insert(3, session, false, now));
  }
}
