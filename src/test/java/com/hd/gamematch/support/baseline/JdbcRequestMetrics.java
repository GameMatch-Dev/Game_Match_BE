package com.hd.gamematch.support.baseline;

import javax.sql.DataSource;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.Statement;
import java.sql.PreparedStatement;
import java.sql.CallableStatement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.jdbc.datasource.DelegatingDataSource;

// 한 요청의 실행 SQL만 수집한다. 준비와 결과 행 소비 시간은 JDBC 실행 시간에 포함하지 않는다.
public final class JdbcRequestMetrics {
    private final ThreadLocal<List<SqlExecution>> current = new ThreadLocal<>();
    private final Map<String, RequestMetrics> completed = new ConcurrentHashMap<>();

    public record SqlExecution(String template, long executeNs) { }
    public record RequestMetrics(long serverNs, List<SqlExecution> sql) {
        public long jdbcExecuteNs() { return sql.stream().mapToLong(SqlExecution::executeNs).sum(); }
    }

    // 필터가 시작한 현재 스레드의 요청만 계측 대상으로 삼는다.
    public void begin() { current.set(new ArrayList<>()); }

    public void finish(String id, long serverNs) {
        List<SqlExecution> sql = current.get();
        completed.put(id, new RequestMetrics(serverNs, List.copyOf(sql)));
    }

    public void clear() { current.remove(); }
    public RequestMetrics take(String id) { return completed.remove(id); }

    // JPA와 JdbcTemplate이 공유하는 실제 DataSource의 JDBC 실행 경계를 감싼다.
    public DataSource wrap(DataSource source) {
        return new DelegatingDataSource(source) {
            @Override public Connection getConnection() throws java.sql.SQLException {
                return connection(super.getConnection());
            }
            @Override public Connection getConnection(String user, String password) throws java.sql.SQLException {
                return connection(super.getConnection(user, password));
            }
        };
    }

    private Connection connection(Connection target) {
        return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(), new Class<?>[]{Connection.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("unwrap") && ((Class<?>) args[0]).isInstance(proxy)) return proxy;
                    if (method.getName().equals("isWrapperFor") && ((Class<?>) args[0]).isInstance(proxy)) return true;
                    Object result = invoke(target, method, args);
                    if (result instanceof Statement statement) {
                        String template = args != null && args.length > 0 && args[0] instanceof String sql ? sql : null;
                        return statement(statement, template);
                    }
                    return result;
                });
    }

    private Statement statement(Statement target, String preparedSql) {
        Class<?> type = target instanceof CallableStatement ? CallableStatement.class
                : target instanceof PreparedStatement ? PreparedStatement.class : Statement.class;
        return (Statement) Proxy.newProxyInstance(Statement.class.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> {
                    if (method.getName().equals("unwrap") && ((Class<?>) args[0]).isInstance(proxy)) return proxy;
                    if (method.getName().equals("isWrapperFor") && ((Class<?>) args[0]).isInstance(proxy)) return true;
                    List<SqlExecution> sql = current.get();
                    if (!method.getName().startsWith("execute") || sql == null) return invoke(target, method, args);
                    String template = preparedSql != null ? preparedSql
                            : args != null && args.length > 0 && args[0] instanceof String text ? text : "<statement batch>";
                    long start = System.nanoTime();
                    try {
                        return invoke(target, method, args);
                    } finally {
                        long elapsed = System.nanoTime() - start;
                        // 바인딩 값 대신 SQL 틀만 남겨 사용자 데이터가 보고서에 섞이지 않게 한다.
                        sql.add(new SqlExecution(template.replaceAll("\\s+", " ").strip(), elapsed));
                    }
                });
    }

    private static Object invoke(Object target, Method method, Object[] args) throws Throwable {
        try { return method.invoke(target, args); }
        catch (InvocationTargetException exception) { throw exception.getCause(); }
    }
}
