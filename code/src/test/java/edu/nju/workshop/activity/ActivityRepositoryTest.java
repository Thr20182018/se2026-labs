package edu.nju.workshop.activity;

import static edu.nju.workshop.shared.JdbcInsertAssertions.assertClosesAfterBindFailure;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentMatchers;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class ActivityRepositoryTest {
  @ParameterizedTest
  @CsvSource({"0,8,1", "8,8,1", "9,8,2", "2147483640,8,268435455",
      "2147483641,8,268435456", "2147483647,8,268435456", "2147483647,1,2147483647",
      "2147483647,2147483647,1"})
  void pageCountRoundsUpWithoutOverflow(int total, int size, int expected) {
    assertEquals(expected, new QueryPage(List.of(), total, 1, size).pages());
  }

  @Test
  void searchClampsToTheLastPageAndUsesItsOffsetAtTheIntLimit() {
    var jdbc = mock(JdbcTemplate.class);
    when(jdbc.queryForObject(anyString(), eq(Integer.class), any(Object[].class)))
        .thenReturn(Integer.MAX_VALUE);
    var query = new ActivityQuery(null, null, null, null, Integer.MAX_VALUE);
    var now = LocalDateTime.of(2026, 12, 6, 12, 0);
    var result = new ActivityQueryRepository(jdbc).search(query, now, 8, 0);
    assertEquals(268435456, result.page());
    assertEquals(result.pages(), result.page());
    verify(jdbc).query(anyString(), ArgumentMatchers.<RowMapper<SessionRow>>any(),
        eq(now), eq(now), eq(8), eq(2147483640L));
  }

  @Test
  void activityInsertClosesStatementOnBindingFailure() throws SQLException {
    assertClosesAfterBindFailure(jdbc -> new ActivityManagementRepository(jdbc)
        .create(2, new ActivityDraft("并发工作坊", "简介")));
  }
}
