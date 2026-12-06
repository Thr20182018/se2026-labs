package edu.nju.workshop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;

import edu.nju.workshop.activity.ActivityManagementService;
import edu.nju.workshop.activity.SessionDraft;
import edu.nju.workshop.attendance.AttendanceService;
import edu.nju.workshop.audit.OperationLogService;
import edu.nju.workshop.registration.RegistrationException;
import edu.nju.workshop.registration.RegistrationService;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

class SessionWriteRegressionTest extends LifecycleTestBase {
  @Autowired
  ActivityManagementService management;
  @Autowired
  RegistrationService registrations;
  @Autowired
  AttendanceService attendance;
  @MockitoSpyBean
  OperationLogService audit;

  @Test
  void missingCapacityIsRejectedWithTheBusinessErrorAndFailureAudit() {
    var ex = assertThrows(RegistrationException.class,
        () -> registrations.resize(2, 1, 1, null, clock.now()));
    assertEquals(400, ex.status());
    assertEquals("名额必须是非负整数", ex.getMessage());
    assertEquals(1, count("SELECT capacity FROM sessions WHERE id = 1"));
    assertEquals(1, logs("UPDATE_CAPACITY", "FAILURE"));
  }

  @Test
  void independentActivitiesAddTheirFirstSessionsWithReadCommitted() throws Exception {
    activity(2, 2, "陶艺工作坊", "DRAFT", null, null);
    activity(3, 6, "绘画工作坊", "DRAFT", null, null);
    doAnswer(call -> {
      assertEquals("READ-COMMITTED", jdbc.queryForObject("SELECT @@transaction_isolation",
          String.class));
      return call.callRealMethod();
    }).when(audit).success(anyLong(), anyLong(), anyLong(), eq("CREATE_SESSION"), isNull(), any());
    var start = new CyclicBarrier(2);
    try (var executor = Executors.newFixedThreadPool(2)) {
      var first = executor.submit(() -> addFirstSession(2, 2, start));
      var second = executor.submit(() -> addFirstSession(6, 3, start));
      assertEquals(2, count("SELECT activity_id FROM sessions WHERE id = ?",
          first.get(15, TimeUnit.SECONDS)));
      assertEquals(3, count("SELECT activity_id FROM sessions WHERE id = ?",
          second.get(15, TimeUnit.SECONDS)));
    }
    assertEquals(2, logs("CREATE_SESSION", "SUCCESS"));
  }

  private long addFirstSession(long organizer, long activityId, CyclicBarrier start)
      throws Exception {
    var draft = new SessionDraft("2026-11-12T14:00", "2026-11-12T16:00", "2026-11-11T18:00",
        "仙林校区", "1");
    start.await(10, TimeUnit.SECONDS);
    return management.addSession(organizer, activityId, draft);
  }

  @ParameterizedTest
  @CsvSource({"EXPIRE_WAITLIST,WAITLIST,WAITLIST_EXPIRED", "MARK_ABSENT,REGISTERED,ABSENT"})
  void failedSessionRollsBackAndIsAuditedWhileTheNextSessionCommits(
      String action, String initial, String expected) {
    futureSession(2, 1, 1);
    registration(10, 1, 1, initial);
    registration(20, 4, 1, initial);
    registration(30, 5, 2, initial);
    clock.setBeijing(END);
    doThrow(new IllegalStateException("test audit failure")).doCallRealMethod().when(audit)
        .success(isNull(), eq(1L), eq(1L), eq(20L), eq(action), any(), any());
    Runnable job = "EXPIRE_WAITLIST".equals(action)
        ? registrations::closeDueWaitlists : attendance::markEndedAbsent;

    assertThrows(IllegalStateException.class, job::run);
    assertEquals(initial, state(10));
    assertEquals(initial, state(20));
    assertEquals(expected, state(30));
    assertEquals(1, logs(action, "SUCCESS"));
    assertEquals(1, count("SELECT COUNT(*) FROM operation_logs WHERE action = ?"
        + " AND result = 'FAILURE' AND actor_type = 'SYSTEM' AND actor_id IS NULL"
        + " AND activity_id = 1 AND session_id = 1 AND registration_id = 20"
        + " AND failure_reason = '操作未完成，事务已回滚'", action));

    job.run();
    assertEquals(expected, state(10));
    assertEquals(expected, state(20));
    assertEquals(3, logs(action, "SUCCESS"));
    assertEquals(1, logs(action, "FAILURE"));
  }
}
