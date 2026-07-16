package cn.bugstack.middleware.db.router;


/**
 * 分表 DAO 的基础类。
 *
 * <p>业务 DAO 或 Mapper 辅助类可以继承它，通过 {@link #getTbIdx()} 获取当前线程的分表后缀。
 * 这个值由 {@code DBRouterJoinPoint} 在目标方法执行前写入 {@link DBContextHolder}。</p>
 */
public class DBRouterBase {

    /**
     * 当前类里没有直接使用这个字段，真正返回的是 ThreadLocal 中的表索引。
     * 保留字段通常是为了让子类或模板表达式有一个语义明确的属性名。
     */
    private String tbIdx;

    /**
     * 获取当前线程命中的分表编号。
     *
     * <p>例如返回 "03" 时，业务 SQL 可以拼出 table_03 这样的分表名。
     * 它不从成员变量 {@code tbIdx} 读取，是因为同一个 DAO Bean 会被多个请求线程共享；
     * 分表编号必须按线程隔离，不能放在普通成员变量里。</p>
     */
    public String getTbIdx() {
        return DBContextHolder.getTBKey();
    }

}
