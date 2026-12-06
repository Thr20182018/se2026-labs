package edu.nju.workshop;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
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
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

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
    Runnable job = prepareDeadlineJob(action, initial);
    doThrow(new IllegalStateException("test audit failure")).doCallRealMethod().when(audit)
        .success(isNull(), eq(1L), eq(1L), eq(20L), eq(action), any(), any());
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

  @ParameterizedTest
  @CsvSource({"EXPIRE_WAITLIST,WAITLIST,WAITLIST_EXPIRED", "MARK_ABSENT,REGISTERED,ABSENT"})
  void failedAuditPreservesOriginalErrorAndNextSessionCommits(
      String action, String initial, String expected) {
    Runnable job = prepareDeadlineJob(action, initial);
    var original = new IllegalStateException("row update audit failed");
    var auditError = new IllegalStateException("failure audit unavailable");
    doThrow(original).when(audit)
        .success(isNull(), eq(1L), eq(1L), eq(20L), eq(action), any(), any());
    doThrow(auditError).when(audit)
        .failure(null, 1L, 1L, 20L, action, "操作未完成，事务已回滚");

    var batch = assertThrows(IllegalStateException.class, job::run);
    var details = batch.getSuppressed();
    assertEquals(1, details.length);
    assertEquals("场次 1 处理失败", details[0].getMessage());
    assertSame(original, details[0].getCause());
    assertArrayEquals(new Throwable[] {auditError}, original.getSuppressed());
    assertEquals(initial, state(10));
    assertEquals(initial, state(20));
    assertEquals(expected, state(30));
    assertEquals(1, logs(action, "SUCCESS"));
    assertEquals(0, logs(action, "FAILURE"));
  }

  @ParameterizedTest
  @CsvSource({"EXPIRE_WAITLIST,WAITLIST,WAITLIST_EXPIRED", "MARK_ABSENT,REGISTERED,ABSENT"})
  void commitFailureIsAuditedAgainstTheSession(String action, String initial, String expected) {
    Runnable job = prepareDeadlineJob(action, initial);
    var commitError = new IllegalStateException("commit failed");
    doAnswer(call -> {
      TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
        @Override
        public void beforeCommit(boolean readOnly) {
          throw commitError;
        }
      });
      return call.callRealMethod();
    }).when(audit).success(isNull(), eq(1L), eq(1L), eq(20L), eq(action), any(), any());

    var batch = assertThrows(IllegalStateException.class, job::run);
    assertSame(commitError, batch.getSuppressed()[0].getCause());
    assertEquals(1, count("SELECT COUNT(*) FROM operation_logs WHERE action = ?"
        + " AND result = 'FAILURE' AND activity_id = 1 AND session_id = 1"
        + " AND registration_id IS NULL", action));
    assertEquals(initial, state(10));
    assertEquals(initial, state(20));
    assertEquals(expected, state(30));
    assertEquals(1, logs(action, "SUCCESS"));
  }

  private Runnable prepareDeadlineJob(String action, String initial) {
    futureSession(2, 1, 1);
    registration(10, 1, 1, initial);
    registration(20, 4, 1, initial);
    registration(30, 5, 2, initial);
    clock.setBeijing(END);
    return "EXPIRE_WAITLIST".equals(action)
        ? registrations::closeDueWaitlists : attendance::markEndedAbsent;
  }
}
