package edu.nju.workshop.registration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RegistrationAdmissionTest {

  private static final Instant DEADLINE = Instant.parse("2026-12-06T10:00:00Z");
  private Instant now = DEADLINE.minusSeconds(1);
  private final RegistrationAdmission admission = new RegistrationAdmission(() -> now);

  @Test
  void untouchedSessionHasNoPendingRequest() {
    assertFalse(admission.hasPendingBefore(1, DEADLINE));
  }

  @ParameterizedTest(name = "received at deadline {0} ns, pending = {1}")
  @CsvSource({"-1, true", "0, false", "1, false"})
  void onlyRequestsStrictlyBeforeTheDeadlineCount(long offset, boolean expected) {
    now = DEADLINE.plusNanos(offset);
    admission.begin(1);
    assertEquals(expected, admission.hasPendingBefore(1, DEADLINE));
  }

  @Test
  void receiptIdentifiesTheSessionAndExactArrivalInstant() {
    now = DEADLINE.minusNanos(123);
    var receipt = admission.begin(17);
    assertEquals(17, receipt.sessionId());
    assertEquals(now, receipt.receivedAt());
  }

  @Test
  void timeSpentWaitingDoesNotChangeAnAcceptedRequestsArrival() {
    admission.begin(1);
    now = DEADLINE.plusSeconds(60);
    assertTrue(admission.hasPendingBefore(1, DEADLINE));
  }

  @Test
  void completingTheOnlyRequestUnblocksTheDeadlineJob() {
    var receipt = admission.begin(1);
    admission.end(receipt);
    assertFalse(admission.hasPendingBefore(1, DEADLINE));
  }

  @Test
  void laterArrivalCanFinishFirstWithoutReleasingTheEarlierRequest() {
    final var first = admission.begin(1);
    now = DEADLINE.minusNanos(1);
    var second = admission.begin(1);
    admission.end(second);
    assertTrue(admission.hasPendingBefore(1, DEADLINE));
    admission.end(first);
    assertFalse(admission.hasPendingBefore(1, DEADLINE));
  }

  @Test
  void lateRequestLeftInFlightDoesNotDelayClosing() {
    var early = admission.begin(1);
    now = DEADLINE;
    admission.begin(1);
    admission.end(early);
    assertFalse(admission.hasPendingBefore(1, DEADLINE));
  }

  @Test
  void overlappingRequestsWithIdenticalTimestampsFinishIndividually() {
    var first = admission.begin(1);
    var second = admission.begin(1);
    admission.end(first);
    assertTrue(admission.hasPendingBefore(1, DEADLINE));
    admission.end(second);
    assertFalse(admission.hasPendingBefore(1, DEADLINE));
  }

  @Test
  void finishingOneSessionPreservesAnotherSessionsRequests() {
    var first = admission.begin(1);
    admission.begin(2);
    admission.end(first);
    assertFalse(admission.hasPendingBefore(1, DEADLINE));
    assertTrue(admission.hasPendingBefore(2, DEADLINE));
  }

  @Test
  void sessionAcceptsAnotherRequestAfterItsLastReceiptWasReleased() {
    admission.end(admission.begin(1));
    now = DEADLINE.minusNanos(1);
    var next = admission.begin(1);
    assertEquals(now, next.receivedAt());
    assertTrue(admission.hasPendingBefore(1, DEADLINE));
  }

  @Test
  void repeatedCompletionCannotReleaseAnotherRequestAtTheSameInstant() {
    var first = admission.begin(1);
    final var second = admission.begin(1);
    admission.end(first);
    admission.end(first);
    assertTrue(admission.hasPendingBefore(1, DEADLINE));
    admission.end(second);
    admission.end(second);
    assertFalse(admission.hasPendingBefore(1, DEADLINE));
  }

  @Test
  void unregisteredOrMissingReceiptLeavesTheRegisteredRequestInFlight() {
    final var original = admission.begin(1);
    admission.end(null);
    admission.end(new RegistrationAdmission.Receipt(2, now));
    admission.end(new RegistrationAdmission.Receipt(1, now));
    assertTrue(admission.hasPendingBefore(1, DEADLINE));
    admission.end(original);
    assertFalse(admission.hasPendingBefore(1, DEADLINE));
  }
}
