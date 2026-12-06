package edu.nju.workshop.shared;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.function.Consumer;
import javax.sql.DataSource;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.SQLStateSQLExceptionTranslator;

/** 通过正常的 JdbcTemplate 路径验证插入语句的异常关闭行为. */
public final class JdbcInsertAssertions {
  private JdbcInsertAssertions() {}

  /** 模拟第三个参数绑定失败，并检查原始异常和语句的关闭次数. */
  public static void assertClosesAfterBindFailure(Consumer<JdbcTemplate> insert)
      throws SQLException {
    var connection = mock(Connection.class);
    var statement = mock(PreparedStatement.class);
    var source = mock(DataSource.class);
    when(source.getConnection()).thenReturn(connection);
    when(connection.prepareStatement(anyString(), eq(Statement.RETURN_GENERATED_KEYS)))
        .thenReturn(statement);
    var failure = new SQLException("test parameter binding", "22000");
    doThrow(failure).when(statement).setObject(eq(3), any());
    var jdbc = new JdbcTemplate(source);
    jdbc.setExceptionTranslator(new SQLStateSQLExceptionTranslator());

    assertSame(failure, assertThrows(DataAccessException.class, () -> insert.accept(jdbc))
        .getCause());
    verify(statement).close();
  }
}
