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

class WaitlistAttendanceJourneyTest extends LifecycleTestBase {

  @Test
  void promotedParticipantChecksInAndAppearsInStatisticsAndAudit() throws Exception {
    var first = apply(1, 1, "register", 200);
    var waiting = apply(4, 1, "waitlist", 200);
    final long waitingId = waiting.required("registrationId").longValue();
    assertEquals("REGISTERED", first.required("status").asText());
    assertEquals("WAITLIST", waiting.required("status").asText());
    int initialOccupied = occupied(1);
    assertEquals(1, initialOccupied);
    System.out.printf("admission: first=%s, waiting=%s, waitingId=%d, occupied=%d%n",
        first.get("status").asText(), waiting.get("status").asText(), waitingId, initialOccupied);

    var resize = submit(write(2, SCENE + "/capacity").param("capacity", "2"), 200);
    assertEquals("容量已更新，已递补 1 人。", resize.required("message").asText());
    String promotedState = state(waitingId);
    int resizedOccupied = occupied(1);
    assertEquals("REGISTERED", promotedState);
    assertEquals(2, resizedOccupied);
    System.out.printf("promotion: id=%d, status=%s, occupied=%d%n",
        waitingId, promotedState, resizedOccupied);

    clock.setBeijing(END.minusHours(2));
    var checkIn = submit(write(2, checkInPath(1, waitingId)), 200);
    assertEquals("签到成功", checkIn.required("message").asText());
    String attendedState = state(waitingId);
    assertEquals("CHECKED_IN", attendedState);
    System.out.printf("attendance: id=%d, status=%s%n", waitingId, attendedState);

    StatisticsPage statistics = pageData("/admin/statistics", StatisticsPage.class);
    assertEquals(2, statistics.total());
    assertEquals(new StatisticsSummary(2, 1, 0, 0), statistics.summary());
    var promoted = statistics.rows().stream().filter(row -> row.id() == waitingId)
        .findFirst().orElseThrow();
    assertEquals("chen_an", promoted.account());
    assertEquals(RegistrationStatus.CHECKED_IN, promoted.status());
    assertEquals(END.minusHours(2), promoted.checkedInAt());
    System.out.printf("statistics: rows=%d, %s, id=%d, checkedInAt=%s%n",
        statistics.total(), statistics.summary(), promoted.id(), promoted.checkedInAt());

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
    System.out.printf("audit: actions=%s, results=%s%n", actions,
        rows.stream().map(OperationLogEntry::result).toList());
  }

  private <T> T pageData(String path, Class<T> type) throws Exception {
    var result = mvc.perform(get(path).param("sessionId", "1").session(actor(3)))
        .andExpect(status().isOk()).andReturn();
    return type.cast(Objects.requireNonNull(result.getModelAndView()).getModel().get("pageData"));
  }
}
