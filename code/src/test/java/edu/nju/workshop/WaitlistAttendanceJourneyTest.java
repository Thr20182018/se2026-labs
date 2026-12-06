package edu.nju.workshop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import edu.nju.workshop.audit.OperationLogEntry;
import edu.nju.workshop.audit.OperationLogQueryService;
import edu.nju.workshop.registration.RegistrationStatus;
import edu.nju.workshop.statistics.StatisticsPage;
import edu.nju.workshop.statistics.StatisticsSummary;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestReporter;

class WaitlistAttendanceJourneyTest extends LifecycleTestBase {

  @Test
  void promotedParticipantChecksInAndAppearsInStatisticsAndAudit(TestReporter report)
      throws Exception {
    var first = apply(1, 1, "register", 200);
    var waiting = apply(4, 1, "waitlist", 200);
    final long waitingId = waiting.required("registrationId").longValue();
    assertEquals("REGISTERED", first.required("status").asText());
    assertEquals("WAITLIST", waiting.required("status").asText());
    assertEquals(1, occupied(1));
    report.publishEntry("admission", first.get("status") + " / " + waiting.get("status")
        + ", occupied=" + occupied(1));

    var resize = submit(write(2, SCENE + "/capacity").param("capacity", "2"), 200);
    assertEquals("容量已更新，已递补 1 人。", resize.required("message").asText());
    assertEquals("REGISTERED", state(waitingId));
    assertEquals(2, occupied(1));
    report.publishEntry("promotion", state(waitingId) + ", occupied=" + occupied(1));

    clock.setBeijing(END.minusHours(2));
    var checkIn = submit(write(2, checkInPath(1, waitingId)), 200);
    assertEquals("签到成功", checkIn.required("message").asText());
    assertEquals("CHECKED_IN", state(waitingId));
    report.publishEntry("attendance", state(waitingId));

    StatisticsPage statistics = pageData("/admin/statistics", StatisticsPage.class);
    assertEquals(2, statistics.total());
    assertEquals(new StatisticsSummary(2, 1, 0, 0), statistics.summary());
    var promoted = statistics.rows().stream().filter(row -> row.id() == waitingId)
        .findFirst().orElseThrow();
    assertEquals("chen_an", promoted.account());
    assertEquals(RegistrationStatus.CHECKED_IN, promoted.status());
    assertEquals(END.minusHours(2), promoted.checkedInAt());
    report.publishEntry("statistics", statistics.summary() + ", checkedInAt="
        + promoted.checkedInAt());

    var audit = pageData("/admin/logs", OperationLogQueryService.Page.class);
    List<OperationLogEntry> rows = audit.rows();
    var actions = rows.stream().map(OperationLogEntry::action).toList();
    assertEquals(List.of("CHECK_IN", "UPDATE_CAPACITY", "PROMOTE_WAITLIST",
        "JOIN_WAITLIST", "REGISTER"), actions);
    assertTrue(rows.stream().allMatch(OperationLogEntry::success));
    assertEquals(List.of("苏清和", "苏清和", "系统", "陈安然", "林知远"),
        rows.stream().map(OperationLogEntry::actorLabel).toList());
    for (int index : List.of(0, 2, 3)) {
      assertEquals(waitingId, rows.get(index).registrationId());
    }
    report.publishEntry("audit", actions.toString());
  }

  private <T> T pageData(String path, Class<T> type) throws Exception {
    var result = mvc.perform(get(path).param("sessionId", "1").session(actor(3)))
        .andExpect(status().isOk()).andReturn();
    return type.cast(Objects.requireNonNull(result.getModelAndView()).getModel().get("pageData"));
  }
}
