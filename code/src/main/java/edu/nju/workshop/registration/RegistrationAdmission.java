package edu.nju.workshop.registration;

import edu.nju.workshop.shared.AppClock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 在入口一起记录接收时间与在途请求，截止任务先等待这些请求结束. */
@Component
public class RegistrationAdmission {
  private final AppClock clock;
  private final Map<Long, List<Receipt>> active = new HashMap<>();

  /** 使用统一业务时钟记录场次请求的接收时间. */
  public RegistrationAdmission(AppClock clock) {
    this.clock = clock;
  }

  /** 登记请求接收时间，并保留截止处理所需的在途凭据. */
  public synchronized Receipt begin(long sessionId) {
    Receipt receipt = new Receipt(sessionId, clock.now());
    active.computeIfAbsent(sessionId, id -> new ArrayList<>()).add(receipt);
    return receipt;
  }

  /** 移除已完成请求的在途凭据. */
  public synchronized void end(Receipt receipt) {
    if (receipt == null) {
      return;
    }
    active.computeIfPresent(receipt.sessionId(), (id, receipts) -> {
      // 只注销入口发出的这个凭据，同时刻到达的其他请求仍须等待。
      receipts.removeIf(pending -> pending == receipt);
      return receipts.isEmpty() ? null : receipts;
    });
  }

  /** 判断场次是否仍有截止前收到且尚未完成的请求. */
  public synchronized boolean hasPendingBefore(long sessionId, Instant deadline) {
    return active.getOrDefault(sessionId, List.of()).stream()
        .anyMatch(receipt -> receipt.receivedAt().isBefore(deadline));
  }

  /** 场次请求的接收凭据，用于截止资格判断及在途登记. */
  public record Receipt(long sessionId, Instant receivedAt) {
  }
}
