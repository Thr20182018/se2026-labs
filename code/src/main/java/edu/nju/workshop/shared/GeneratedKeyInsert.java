package edu.nju.workshop.shared;

import java.sql.Statement;
import org.springframework.dao.DataRetrievalFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCreator;

/** 插入一行业务记录并读取数据库生成的主键. */
public final class GeneratedKeyInsert {
  private GeneratedKeyInsert() {}

  /** 先将语句交给 JdbcTemplate 管理，再绑定参数和执行插入. */
  public static long insert(JdbcTemplate jdbc, String sql, Object... values) {
    PreparedStatementCreator creator =
        connection -> connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
    Long key = jdbc.execute(creator, statement -> {
      for (int i = 0; i < values.length; i++) {
        statement.setObject(i + 1, values[i]);
      }
      statement.executeUpdate();
      try (var keys = statement.getGeneratedKeys()) {
        return keys.next() ? keys.getLong(1) : null;
      }
    });
    if (key == null) {
      throw new DataRetrievalFailureException("插入记录后未返回主键");
    }
    return key;
  }
}
