package edu.nju.workshop.shared;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SessionBatchTest {
  @Test
  void reportsEachFailedSessionWithItsCauseAfterProcessingTheWholeBatch() {
    var first = new IllegalArgumentException("first failure");
    var third = new IllegalStateException("third failure");
    var visited = new ArrayList<Long>();
    var sessions = List.of(12L, 13L, 14L, 15L);
    var batch = assertThrows(IllegalStateException.class, () ->
        SessionBatch.process(sessions, sessionId -> {
          visited.add(sessionId);
          if (sessionId == 12) {
            throw first;
          }
          if (sessionId == 14) {
            throw third;
          }
        }));

    assertEquals(sessions, visited);
    var details = batch.getSuppressed();
    assertEquals(2, details.length);
    assertEquals("场次 12 处理失败", details[0].getMessage());
    assertSame(first, details[0].getCause());
    assertEquals("场次 14 处理失败", details[1].getMessage());
    assertSame(third, details[1].getCause());
  }

  @Test
  void processesSuccessfulSessionsInOrder() {
    var visited = new ArrayList<Long>();
    var sessions = List.of(8L, 3L);
    SessionBatch.process(sessions, visited::add);
    assertEquals(sessions, visited);
  }
}
