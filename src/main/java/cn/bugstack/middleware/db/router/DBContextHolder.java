package cn.bugstack.middleware.db.router;


/**
 * 当前线程的数据库路由上下文。
 *
 * <p>这个类不直接依赖 Spring，但它服务于 Spring 的动态数据源机制：
 * {@code DBRouterJoinPoint} 在进入目标方法前把库表索引写入这里，
 * {@code DynamicDataSource} 在 Spring 需要获取数据库连接时再从这里读取库索引。</p>
 *
 * <p>{@link ThreadLocal} 是 JDK 提供的线程隔离变量。一次 Web 请求通常由一个工作线程处理，
 * 因此把 dbKey、tbKey 放进 ThreadLocal 后，本次请求链路上的 DAO/MyBatis 执行 SQL 时
 * 就能拿到同一个路由结果，而不会和其他请求线程互相污染。</p>
 */
public class DBContextHolder {

    /**
     * 当前线程命中的数据库编号，例如 "01"、"02"。
     *
     * <p>DynamicDataSource 会把它拼成 "db01"、"db02"，再去 Spring 的
     * AbstractRoutingDataSource 目标数据源 Map 中找对应 DataSource。</p>
     */
    private static final ThreadLocal<String> dbKey = new ThreadLocal<String>();

    /**
     * 当前线程命中的表编号，例如 "00"、"25"。
     *
     * <p>表编号不会被 Spring 的 DataSource 使用，通常由 DAO 层或 SQL 拼接逻辑读取，
     * 用来定位 user_00、user_25 这类分表。</p>
     */
    private static final ThreadLocal<String> tbKey = new ThreadLocal<String>();

    /**
     * 设置当前线程的数据库编号。
     */
    public static void setDBKey(String dbKeyIdx){
        dbKey.set(dbKeyIdx);
    }

    /**
     * 获取当前线程的数据库编号。
     */
    public static String getDBKey(){
        return dbKey.get();
    }

    /**
     * 设置当前线程的分表编号。
     */
    public static void setTBKey(String tbKeyIdx){
        tbKey.set(tbKeyIdx);
    }

    /**
     * 获取当前线程的分表编号。
     */
    public static String getTBKey(){
        return tbKey.get();
    }

    /**
     * 清理当前线程的数据库编号。
     *
     * <p>线程池会复用线程，如果不 remove，本次请求的路由值可能残留到下一次请求。
     * 所以切面必须在 finally 中清理。</p>
     */
    public static void clearDBKey(){
        dbKey.remove();
    }

    /**
     * 清理当前线程的分表编号。
     */
    public static void clearTBKey(){
        tbKey.remove();
    }

}
