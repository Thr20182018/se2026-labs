package edu.nju.workshop.shared;

import java.util.List;
import java.util.function.LongConsumer;

/** 截止任务按场次独立执行，处理完本轮所有场次后向调度器报告异常. */
public final class SessionBatch {
  private SessionBatch() {}

  /** 让后续场次继续进入各自的事务，并保留失败场次及其异常. */
  public static void process(List<Long> sessions, LongConsumer action) {
    IllegalStateException failures = null;
    for (long sessionId : sessions) {
      try {
        action.accept(sessionId);
      } catch (RuntimeException ex) {
        if (failures == null) {
          failures = new IllegalStateException("部分场次处理失败");
        }
        failures.addSuppressed(new IllegalStateException("场次 " + sessionId + " 处理失败", ex));
      }
    }
    if (failures != null) {
      throw failures;
    }
  }
}
